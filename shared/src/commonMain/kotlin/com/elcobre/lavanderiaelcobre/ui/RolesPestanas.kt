package com.elcobre.lavanderiaelcobre.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.elcobre.lavanderiaelcobre.data.OperacionComandaException
import com.elcobre.lavanderiaelcobre.data.crearCuentaRepository
import com.elcobre.lavanderiaelcobre.data.offline.AccionesSinConexion
import com.elcobre.lavanderiaelcobre.ui.gestion.AvisosEquipoViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.ClientesViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.ComandasViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.CotizacionesViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.EtapasViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.GestionViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.IncidenciasViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.PanelViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.ProduccionViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.EntregasViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.RepartoViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.ReportesViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.StockViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.UsuariosViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.ahoraMs
import com.elcobre.lavanderiaelcobre.ui.screens.admin.EtapasScreen
import com.elcobre.lavanderiaelcobre.ui.screens.admin.InicioAdminScreen
import com.elcobre.lavanderiaelcobre.ui.screens.admin.ReportesScreen
import com.elcobre.lavanderiaelcobre.ui.screens.admin.StockScreen
import com.elcobre.lavanderiaelcobre.ui.screens.admin.UsuariosScreen
import com.elcobre.lavanderiaelcobre.ui.screens.avisos.AvisosScreen
import com.elcobre.lavanderiaelcobre.ui.screens.avisos.PublicarAvisoSheet
import com.elcobre.lavanderiaelcobre.ui.screens.clientes.ClientesScreen
import com.elcobre.lavanderiaelcobre.ui.screens.comandas.ComandasScreen
import com.elcobre.lavanderiaelcobre.ui.screens.configuracion.ConfiguracionScreen
import com.elcobre.lavanderiaelcobre.ui.screens.gestion.CotizacionesScreen
import com.elcobre.lavanderiaelcobre.ui.screens.gestion.IncidenciasScreen
import com.elcobre.lavanderiaelcobre.ui.screens.mas.MasScreen
import com.elcobre.lavanderiaelcobre.ui.screens.produccion.PermisosProduccion
import com.elcobre.lavanderiaelcobre.ui.screens.produccion.ProduccionScreen
import com.elcobre.lavanderiaelcobre.ui.screens.reparto.EntregasScreen
import com.elcobre.lavanderiaelcobre.ui.screens.reparto.RepartoScreen
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Mantiene activa la suscripción en tiempo real [accion] mientras la pantalla está visible
 * (`STARTED`) y la reinicia al cambiar [clave] (p. ej. de pestaña o sesión) o al reconectarse.
 */
@Composable
internal fun SuscripcionActiva(clave: Any?, accion: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val conectado by AccionesSinConexion.conectado.collectAsState()
    LaunchedEffect(clave, conectado, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            accion()
        }
    }
}

/** Hora actual que avanza cada minuto, para los atrasos de producción. */
@Composable
internal fun rememberAhora(): Long {
    val ahora by produceState(ahoraMs()) {
        while (true) {
            delay(60_000)
            value = ahoraMs()
        }
    }
    return ahora
}

/** Reinicia los ViewModels de gestión cuando cambia o se cierra la sesión: nada de una cuenta se ve en otra. */
@Composable
private fun ReiniciarAlCambiarSesion(vm: CobreViewModel, modelos: List<GestionViewModel>) {
    val sesion = vm.sesion
    remember(sesion) {
        if (sesion != null) modelos.forEach { it.vincularSesion(sesion) }
        else modelos.forEach { it.reiniciar() }
    }
}

/** Ajustes compartidos por todos los roles, con cambio de contraseña. */
@Composable
internal fun Ajustes(vm: CobreViewModel, nombre: String, rol: String, onCerrarSesion: () -> Unit) {
    val cuenta = remember { crearCuentaRepository() }
    val scope = rememberCoroutineScope()
    ConfiguracionScreen(
        nombre = nombre,
        rol = rol,
        modoTema = vm.modoTema,
        onCambiarTema = { vm.cambiarModoTema(it) },
        onCerrarSesion = onCerrarSesion,
        reducirTransparencia = vm.reducirTransparencia,
        onCambiarReducirTransparencia = { vm.cambiarReducirTransparencia(it) },
        onCambiarContrasena = { actual, nueva, resultado ->
            scope.launch {
                try {
                    cuenta.cambiarContrasena(actual, nueva)
                    resultado(null)
                } catch (error: OperacionComandaException) {
                    resultado(error.message ?: "No se pudo cambiar la contraseña.")
                }
            }
        },
    )
}

/** Recepción: comandas, producción, clientes, avisos de su equipo y "Más" (incidencias, cotizaciones, ajustes). */
@Composable
internal fun RecepcionPestanas(tab: Pantalla, vm: CobreViewModel) {
    val m = ModelosRecepcion(
        comandas = viewModel { ComandasViewModel() },
        produccion = viewModel { ProduccionViewModel() },
        clientes = viewModel { ClientesViewModel() },
        avisos = viewModel(key = "avisos-recepcion") { AvisosEquipoViewModel(rolEquipo = "recepcionista") },
        incidencias = viewModel { IncidenciasViewModel() },
        cotizaciones = viewModel { CotizacionesViewModel() },
    )
    ReiniciarAlCambiarSesion(vm, m.todos)
    val nombre = remember { vm.sesion?.nombre ?: "Recepción" }
    val rol = remember { vm.sesion?.rolVisible ?: "Recepción" }
    val ahora = rememberAhora()

    SuscripcionActiva(vm.sesion) {
        coroutineScope {
            launch { m.avisos.observar() }
            launch { m.incidencias.observar() }
        }
    }
    SuscripcionActiva(Triple(vm.sesion, tab, vm.seccionMas)) {
        m.observar(tab, vm.seccionMas)
    }
    LaunchedEffect(tab, m.avisos.avisos) { if (tab == Pantalla.Avisos) m.avisos.marcarLeidos() }

    PestanasScaffold(
        items = NavRecepcion,
        tabActual = tab,
        onSeleccionarTab = { vm.navegar(it) },
        onEscanearQR = null,
        badges = mapOf(Pantalla.Avisos to m.avisos.noLeidos, Pantalla.Mas to m.incidencias.abiertas),
    ) {
        PestanasAnimadas(tab = tab, items = NavRecepcion) { pestana ->
            when (pestana) {
                Pantalla.Comandas -> ComandasScreen(m.comandas, ahoraMs = ahora)
                Pantalla.Produccion -> ProduccionScreen(m.produccion, PermisosProduccion(asociarFlujo = true), ahora)
                Pantalla.Clientes -> ClientesScreen(m.clientes)
                Pantalla.Avisos -> AvisosEquipo(m.avisos, "Avisos", "Comunicados de administración para recepción.")
                Pantalla.Mas -> MasScreen(
                    secciones = MasRecepcion,
                    seccion = vm.seccionMas,
                    onAbrir = vm::abrirSeccion,
                    insignias = mapOf(SeccionMas.INCIDENCIAS to m.incidencias.abiertas),
                ) { seccion ->
                    when (seccion) {
                        SeccionMas.INCIDENCIAS -> IncidenciasScreen(m.incidencias)
                        SeccionMas.COTIZACIONES -> CotizacionesScreen(m.cotizaciones)
                        else -> Ajustes(vm, nombre, rol, onCerrarSesion = { vm.cerrarSesion() })
                    }
                }
                else -> Unit
            }
        }
    }
}

/** ViewModels de recepción, uno por pestaña o sección. */
private class ModelosRecepcion(
    val comandas: ComandasViewModel,
    val produccion: ProduccionViewModel,
    val clientes: ClientesViewModel,
    val avisos: AvisosEquipoViewModel,
    val incidencias: IncidenciasViewModel,
    val cotizaciones: CotizacionesViewModel,
) {
    val todos: List<GestionViewModel> get() = listOf(comandas, produccion, clientes, avisos, incidencias, cotizaciones)

    /** Suscribe el módulo visible en tiempo real (avisos e incidencias corren en paralelo para las insignias). */
    suspend fun observar(tab: Pantalla, seccion: SeccionMas?) {
        when (tab) {
            Pantalla.Comandas -> comandas.observar()
            Pantalla.Produccion -> produccion.observar()
            Pantalla.Clientes -> clientes.observar()
            Pantalla.Mas -> if (seccion == SeccionMas.COTIZACIONES) cotizaciones.observar()
            else -> Unit
        }
    }
}

/** Avisos de un equipo (o de administración, con botón de publicar). */
@Composable
private fun AvisosEquipo(avisos: AvisosEquipoViewModel, titulo: String, subtitulo: String, onNuevo: (() -> Unit)? = null) {
    AvisosScreen(
        avisos = avisos.avisos,
        cargando = avisos.cargando,
        error = avisos.error,
        hayMas = avisos.hayMas,
        onActualizar = { avisos.refrescar() },
        onMas = { avisos.refrescar(mas = true) },
        titulo = titulo,
        subtitulo = subtitulo,
        onNuevo = onNuevo,
    )
}

/** ViewModels de administración agrupados para no repetir la lista en cada llamada. */
@Suppress("LongParameterList") // Un ViewModel por sección de administración.
private class ModelosAdmin(
    val panel: PanelViewModel,
    val comandas: ComandasViewModel,
    val stock: StockViewModel,
    val produccion: ProduccionViewModel,
    val incidencias: IncidenciasViewModel,
    val clientes: ClientesViewModel,
    val cotizaciones: CotizacionesViewModel,
    val avisos: AvisosEquipoViewModel,
    val usuarios: UsuariosViewModel,
    val reportes: ReportesViewModel,
    val etapas: EtapasViewModel,
) {
    val todos: List<GestionViewModel>
        get() = listOf(panel, comandas, stock, produccion, incidencias, clientes, cotizaciones, avisos, usuarios, reportes, etapas)

    /**
     * Suscribe en tiempo real la sección activa dentro de "Más". Si [seccion] es `null` (inicio del panel
     * maestro-detalle), suscribe producción por defecto; ajustes es puramente local.
     */
    suspend fun observarSeccion(seccion: SeccionMas?) {
        when (seccion) {
            SeccionMas.PRODUCCION, null -> produccion.observar()
            SeccionMas.INCIDENCIAS -> incidencias.observar()
            SeccionMas.CLIENTES -> clientes.observar()
            SeccionMas.COTIZACIONES -> cotizaciones.observar()
            SeccionMas.AVISOS -> avisos.observar()
            SeccionMas.USUARIOS -> usuarios.observar()
            SeccionMas.REPORTES -> reportes.observar()
            SeccionMas.ETAPAS -> etapas.observar()
            SeccionMas.AJUSTES -> Unit
        }
    }
}

/**
 * Obtiene los ViewModels del rol administración usando claves explícitas en los tipos
 * compartidos con otros roles para evitar colisiones en el `ViewModelStore`.
 */
@Composable
private fun rememberModelosAdmin(): ModelosAdmin = ModelosAdmin(
    panel = viewModel { PanelViewModel() },
    comandas = viewModel(key = "comandas-admin") { ComandasViewModel() },
    stock = viewModel { StockViewModel() },
    produccion = viewModel(key = "produccion-admin") { ProduccionViewModel() },
    incidencias = viewModel(key = "incidencias-admin") { IncidenciasViewModel() },
    clientes = viewModel(key = "clientes-admin") { ClientesViewModel() },
    cotizaciones = viewModel(key = "cotizaciones-admin") { CotizacionesViewModel() },
    avisos = viewModel(key = "avisos-admin") { AvisosEquipoViewModel(rolEquipo = null) },
    usuarios = viewModel { UsuariosViewModel() },
    reportes = viewModel { ReportesViewModel() },
    etapas = viewModel { EtapasViewModel() },
)

/** Administración: inicio, comandas, inventario, flota y "Más" con el resto de la intranet. */
@Composable
internal fun AdminPestanas(tab: Pantalla, vm: CobreViewModel, flota: @Composable () -> Unit, badgeFlota: Int, onCerrarSesion: () -> Unit) {
    val m = rememberModelosAdmin()
    ReiniciarAlCambiarSesion(vm, m.todos)
    val nombre = remember { vm.sesion?.nombre ?: "Administrador" }
    val rol = remember { vm.sesion?.rolVisible ?: "Administrador" }
    val ahora = rememberAhora()
    var publicando by remember { mutableStateOf(false) }

    SuscripcionActiva(vm.sesion) { m.stock.observar() }
    SuscripcionActiva(Triple(vm.sesion, tab, vm.seccionMas)) {
        when (tab) {
            Pantalla.Inicio -> m.panel.observar()
            Pantalla.Comandas -> m.comandas.observar()
            Pantalla.Mas -> m.observarSeccion(vm.seccionMas)
            else -> Unit
        }
    }
    RefrescarAlSincronizar(vm.sesion) {
        m.panel.refrescar()
        m.stock.refrescar()
        m.produccion.refrescar()
    }

    PestanasScaffold(
        items = NavAdmin,
        tabActual = tab,
        onSeleccionarTab = { vm.navegar(it) },
        onEscanearQR = null,
        badges = mapOf(Pantalla.Vehiculos to badgeFlota, Pantalla.Stock to m.stock.conteosPendientes.size),
    ) {
        PestanasAnimadas(tab = tab, items = NavAdmin) { pestana ->
            when (pestana) {
                Pantalla.Inicio -> InicioAdminScreen(m.panel, nombre, ahora, onAbrirComanda = { id ->
                    vm.navegar(Pantalla.Comandas)
                    m.comandas.abrirDetalle(id)
                })
                Pantalla.Comandas -> ComandasScreen(m.comandas, ahoraMs = ahora)
                Pantalla.Stock -> StockScreen(m.stock)
                Pantalla.Vehiculos -> flota()
                Pantalla.Mas -> MasScreen(MasAdmin, vm.seccionMas, vm::abrirSeccion) { seccion ->
                    SeccionAdmin(seccion, m, vm, nombre, rol, ahora, onPublicar = { publicando = true }, onCerrarSesion = onCerrarSesion)
                }
                else -> Unit
            }
        }
    }
    if (publicando) PublicarAvisoSheet(m.avisos, onCerrar = { publicando = false })
}

/**
 * Despacha la sección elegida dentro del menú "Más" de administración. En producción
 * habilita permisos completos (`completar`, `reasignar` y `asociarFlujo`).
 */
@Composable
private fun SeccionAdmin(
    seccion: SeccionMas,
    m: ModelosAdmin,
    vm: CobreViewModel,
    nombre: String,
    rol: String,
    ahora: Long,
    onPublicar: () -> Unit,
    onCerrarSesion: () -> Unit,
) {
    when (seccion) {
        SeccionMas.PRODUCCION -> ProduccionScreen(
            m.produccion,
            PermisosProduccion(completar = true, reasignar = true, asociarFlujo = true),
            ahora,
        )
        SeccionMas.INCIDENCIAS -> IncidenciasScreen(m.incidencias)
        SeccionMas.CLIENTES -> ClientesScreen(m.clientes)
        SeccionMas.COTIZACIONES -> CotizacionesScreen(m.cotizaciones)
        SeccionMas.AVISOS -> AvisosEquipo(m.avisos, "Comunicación", "Avisos publicados para el equipo.", onNuevo = onPublicar)
        SeccionMas.USUARIOS -> UsuariosScreen(m.usuarios)
        SeccionMas.REPORTES -> ReportesScreen(m.reportes)
        SeccionMas.ETAPAS -> EtapasScreen(m.etapas)
        SeccionMas.AJUSTES -> Ajustes(vm, nombre, rol, onCerrarSesion)
    }
}

/** Repartidor (y conductor): su vehículo, las entregas, los avisos de su equipo y ajustes. */
@Composable
internal fun RepartidorPestanas(tab: Pantalla, vm: CobreViewModel) {
    val nombre = remember { vm.sesion?.nombre ?: "Repartidor" }
    val rol = remember { vm.sesion?.rolVisible ?: "Repartidor" }
    // Conductores y repartidores comparten el canal de avisos de reparto.
    val rolEquipo = "repartidor"
    val reparto: RepartoViewModel = viewModel { RepartoViewModel() }
    val entregas: EntregasViewModel = viewModel { EntregasViewModel() }
    val avisos: AvisosEquipoViewModel = viewModel(key = "avisos-$rolEquipo") { AvisosEquipoViewModel(rolEquipo = rolEquipo) }
    ReiniciarAlCambiarSesion(vm, listOf(reparto, entregas, avisos))
    SuscripcionActiva(vm.sesion) {
        coroutineScope {
            launch { avisos.observar() }
            launch { reparto.observar() }
            launch { entregas.observar() }
        }
    }
    RefrescarAlSincronizar(vm.sesion) {
        reparto.refrescar()
        entregas.refrescar()
    }
    LaunchedEffect(tab, avisos.avisos) { if (tab == Pantalla.Avisos) avisos.marcarLeidos() }
    PestanasScaffold(
        items = NavRepartidor,
        tabActual = tab,
        onSeleccionarTab = { vm.navegar(it) },
        onEscanearQR = null,
        badges = mapOf(
            Pantalla.Reparto to reparto.programadas.size,
            Pantalla.Entregas to entregas.conProblemas,
            Pantalla.Avisos to avisos.noLeidos,
        ),
    ) {
        PestanasAnimadas(tab = tab, items = NavRepartidor) { pestana ->
            when (pestana) {
                Pantalla.Reparto -> RepartoScreen(reparto, nombre)
                Pantalla.Entregas -> EntregasScreen(entregas)
                Pantalla.Avisos -> AvisosEquipo(avisos, "Avisos", "Comunicados de administración para reparto.")
                Pantalla.Configuracion -> Ajustes(vm, nombre, rol, onCerrarSesion = {
                    reparto.reiniciar()
                    entregas.reiniciar()
                    vm.cerrarSesion()
                })
                else -> Unit
            }
        }
    }
}
