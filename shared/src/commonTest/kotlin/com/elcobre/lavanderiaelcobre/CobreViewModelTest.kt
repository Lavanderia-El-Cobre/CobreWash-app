package com.elcobre.lavanderiaelcobre

import com.elcobre.lavanderiaelcobre.data.auth.PerfilResultado
import com.elcobre.lavanderiaelcobre.data.auth.DatosSesionGuardada
import com.elcobre.lavanderiaelcobre.data.auth.SesionPersistente
import com.elcobre.lavanderiaelcobre.ui.gestion.ahoraMs
import com.elcobre.lavanderiaelcobre.data.model.Administrador
import com.elcobre.lavanderiaelcobre.data.model.EtapaProceso
import com.elcobre.lavanderiaelcobre.data.model.Operario
import com.elcobre.lavanderiaelcobre.data.model.Sesion
import com.elcobre.lavanderiaelcobre.data.model.TipoAlerta
import com.elcobre.lavanderiaelcobre.ui.CobreViewModel
import com.elcobre.lavanderiaelcobre.ui.Pantalla
import com.elcobre.lavanderiaelcobre.ui.screens.login.sesionParaRol
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tests de [CobreViewModel]: sesión, pila de navegación y mutaciones de pedidos/alertas. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class CobreViewModelTest {
    @BeforeTest
    fun setUp() {
        SesionPersistente.limpiar()
    }

    @AfterTest
    fun tearDown() {
        SesionPersistente.limpiar()
    }

    private fun crearViewModel(perfil: PerfilResultado? = null): CobreViewModel {
        val vm = CobreViewModel(FakeComandasRepository(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.test.UnconfinedTestDispatcher()), restaurarPerfil = { perfil })
        vm.refrescarComandas()
        return vm
    }

    private val operario = Sesion.DeOperario(Operario("Test", "Operario"))
    private val administrador = Sesion.DeAdministrador(Administrador("Test Admin"))

    @Test
    fun iniciarSesion_operario_navegaADashboard() {
        val vm = crearViewModel()
        vm.iniciarSesion(operario)
        assertEquals(Pantalla.Dashboard, vm.pantalla)
    }

    @Test
    fun iniciarSesion_administrador_navegaAInicio() {
        val vm = crearViewModel()
        vm.iniciarSesion(administrador)
        assertEquals(Pantalla.Inicio, vm.pantalla)
    }

    @Test
    fun cerrarSesion_vuelveALogin() {
        val vm = crearViewModel()
        vm.iniciarSesion(operario)
        vm.cerrarSesion()
        assertEquals(Pantalla.Login, vm.pantalla)
        assertNull(vm.sesion)
    }

    @Test
    fun restaurarSesionSiExiste_conPreferenciaLocalSinIdentidad_noIniciaSesion() {
        SesionPersistente.guardar(
            DatosSesionGuardada(
                email = "admin@cobre.cl",
                nombre = "Admin Flota",
                rol = "admin",
            ),
            ahoraMs(),
        )
        val vm = crearViewModel()
        vm.restaurarSesionSiExiste()

        assertEquals(Pantalla.Login, vm.pantalla)
        assertNull(vm.administrador)
        assertNull(vm.sesion)
        SesionPersistente.limpiar()
    }

    @Test
    fun restauracion_usaElRolActualDelServidor() {
        SesionPersistente.guardar(DatosSesionGuardada("admin@cobre.cl", "Rol viejo", "admin"), ahoraMs())
        val vm = crearViewModel(PerfilResultado.Exito("Nombre vigente", "operario"))
        assertEquals(Pantalla.Dashboard, vm.pantalla)
        assertNull(vm.administrador)
        assertEquals("Nombre vigente", vm.operario?.nombre)
    }

    @Test
    fun restauracion_rechazaPerfilInactivoOErrorDeValidacion() {
        SesionPersistente.guardar(DatosSesionGuardada("admin@cobre.cl", "Admin", "admin"), ahoraMs())
        val vm = CobreViewModel(
            FakeComandasRepository(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.test.UnconfinedTestDispatcher()),
            restaurarPerfil = { PerfilResultado.Error("La cuenta está inactiva", definitivo = true) },
        )
        assertEquals(Pantalla.Login, vm.pantalla)
        assertNull(vm.sesion)
        assertEquals("La cuenta está inactiva", vm.errorOperacion)
    }

    @Test
    fun cerrarSesion_limpiaSesionPersistente() {
        SesionPersistente.guardar(
            DatosSesionGuardada(
                email = "operario@cobre.cl",
                nombre = "Operario Planta",
                rol = "operario",
            ),
            ahoraMs(),
        )
        val vm = crearViewModel()
        vm.iniciarSesion(operario)
        vm.cerrarSesion()

        assertNull(SesionPersistente.obtener(ahoraMs()))
    }

    @Test
    fun volver_conSesionActiva_noRegresaALogin() {
        val vm = crearViewModel()
        vm.iniciarSesion(operario)
        assertEquals(Pantalla.Dashboard, vm.pantalla)
        assertFalse(vm.puedeVolver)

        vm.volver()
        assertEquals(Pantalla.Dashboard, vm.pantalla)
    }

    @Test
    fun navegar_aDestinoDeTab_reemplazaLaPilaEnVezDeApilar() {
        val vm = crearViewModel()
        vm.iniciarSesion(operario)
        vm.navegar(Pantalla.Avisos)
        vm.navegar(Pantalla.Insumos)
        assertEquals(Pantalla.Insumos, vm.pantalla)

        // Los tabs no se apilan entre sí: cambiar de tab reemplaza la pila, así que
        // "volver" desde un tab no hace nada (ya está en la raíz).
        vm.volver()
        assertEquals(Pantalla.Insumos, vm.pantalla)
    }

    @Test
    fun navegar_aDetalle_apilaYVolverRegresaAlDestinoAnteriorReal() {
        val vm = crearViewModel()
        vm.iniciarSesion(operario)
        vm.navegar(Pantalla.Avisos)
        vm.navegar(Pantalla.Detalle("P001"))
        assertEquals(Pantalla.Detalle("P001"), vm.pantalla)

        vm.volver()

        // Antes de la pila real, "volver" desde Detalle siempre iba a Dashboard;
        // ahora regresa a Avisos, el destino real desde el que se navegó.
        assertEquals(Pantalla.Avisos, vm.pantalla)
    }

    @Test
    fun volver_enLaRaiz_noHaceNada() {
        val vm = crearViewModel()
        vm.iniciarSesion(operario)
        vm.volver()
        assertEquals(Pantalla.Dashboard, vm.pantalla)
    }

    @Test
    fun pedido_existente_seEncuentraPorId() {
        val vm = crearViewModel()
        assertNotNull(vm.pedido("P001"))
        assertNull(vm.pedido("NO-EXISTE"))
    }

    @Test
    fun avanzarEtapa_actualizaSoloElPedidoAfectado() {
        val vm = crearViewModel()
        val etapaOriginalP003 = vm.pedido("P003")!!.etapaActual

        vm.avanzarEtapa("P003", "avance de prueba")

        assertTrue(vm.pedido("P003")!!.etapaActual != etapaOriginalP003)
        // P001 no debe verse afectado por avanzar P003.
        assertEquals(EtapaProceso.LAVADO, vm.pedido("P001")!!.etapaActual)
    }

    @Test
    fun avanzarEtapa_conAlertaActiva_noAvanza() {
        val vm = crearViewModel()
        // P002 nace con una alerta INSUMO_CRITICO activa (ver pedidosFixturePrueba).
        val etapaOriginal = vm.pedido("P002")!!.etapaActual

        vm.avanzarEtapa("P002", "")

        assertEquals(etapaOriginal, vm.pedido("P002")!!.etapaActual)
    }

    @Test
    fun registrarAlerta_yResolverAlerta_desbloqueanElPedido() {
        val vm = crearViewModel()
        vm.registrarAlerta("P001", TipoAlerta.RETRASO, "demora en lavado")
        assertTrue(vm.pedido("P001")!!.estaBloqueado)

        vm.resolverAlerta("P001")
        assertFalse(vm.pedido("P001")!!.estaBloqueado)
    }


    @Test
    fun pedidoPorComanda_buscaSinDistinguirMayusculas() {
        val vm = crearViewModel()
        assertNotNull(vm.pedidoPorComanda("cmd-1042"))
        assertNull(vm.pedidoPorComanda(""))
        assertNull(vm.pedidoPorComanda("no-existe"))
    }

    @Test
    fun siguientePendiente_priorizaActivaSinBloqueo() {
        val vm = crearViewModel()
        val siguiente = vm.siguientePendiente()
        assertNotNull(siguiente)
        // No debe elegir P002 (bloqueada) ni P005 (ya finalizada) mientras haya otra opción.
        assertFalse(siguiente.esFinal)
        assertFalse(siguiente.estaBloqueado)
    }

    @Test
    fun sesionParaRol_operarioNoLlevaTurno() {
        val sesion = sesionParaRol("operario", "Ana")
        assertNotNull(sesion)
        val vm = crearViewModel()
        vm.iniciarSesion(sesion)
        assertEquals("Ana", vm.operario?.nombre)
        assertEquals("Operario de planta", vm.operario?.rol)
    }

    @Test
    fun iniciarSesion_limpiaErrorYOperacionSeqAvanzaTrasOperaciones() {
        SesionPersistente.guardar(DatosSesionGuardada("admin@cobre.cl", "Admin", "admin"), ahoraMs())
        val vm = CobreViewModel(
            FakeComandasRepository(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.test.UnconfinedTestDispatcher()),
            restaurarPerfil = { PerfilResultado.Error("La cuenta está inactiva", definitivo = true) },
        )
        assertEquals("La cuenta está inactiva", vm.errorOperacion)
        vm.limpiarError()
        assertNull(vm.errorOperacion)

        SesionPersistente.guardar(DatosSesionGuardada("admin@cobre.cl", "Admin", "admin"), ahoraMs())
        val vm2 = CobreViewModel(
            FakeComandasRepository(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.test.UnconfinedTestDispatcher()),
            restaurarPerfil = { PerfilResultado.Error("Error previo", definitivo = true) },
        )
        assertNotNull(vm2.errorOperacion)
        vm2.iniciarSesion(operario)
        assertNull(vm2.errorOperacion)
        val seqAntes = vm2.operacionSeq
        vm2.avanzarEtapa("P003", "avance")
        assertTrue(vm2.operacionSeq > seqAntes)
    }

    @Test
    fun cancelarRestauracion_descartaRespuestaTardiaEnVuelo() {
        SesionPersistente.guardar(DatosSesionGuardada("op@cobre.cl", "Ana", "operario"), ahoraMs())
        val pendiente = kotlinx.coroutines.CompletableDeferred<PerfilResultado?>()
        val vm = CobreViewModel(
            FakeComandasRepository(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.test.UnconfinedTestDispatcher()),
            restaurarPerfil = { pendiente.await() },
        )
        assertNull(vm.sesion)
        assertTrue(vm.sesionRestaurando is Sesion.DeOperario)
        vm.cancelarRestauracion()
        assertNull(vm.sesionRestaurando)
        pendiente.complete(PerfilResultado.Exito("Ana", "operario"))
        assertNull(vm.sesion)
        assertNull(vm.sesionRestaurando)
        assertEquals(Pantalla.Login, vm.pantalla)
    }

    @Test
    fun restauracionEnCurso_muestraSesionPreliminarYLuegoActivaLaValidada() {
        SesionPersistente.guardar(DatosSesionGuardada("admin@cobre.cl", "Benja", "admin"), ahoraMs())
        val pendiente = kotlinx.coroutines.CompletableDeferred<PerfilResultado?>()
        val vm = CobreViewModel(
            FakeComandasRepository(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.test.UnconfinedTestDispatcher()),
            restaurarPerfil = { pendiente.await() },
        )
        assertNull(vm.sesion)
        assertTrue(vm.sesionRestaurando is Sesion.DeAdministrador)
        assertEquals("Benja", vm.sesionRestaurando?.nombre)

        pendiente.complete(PerfilResultado.Exito("Benja Morales", "admin"))
        assertNull(vm.sesionRestaurando)
        assertTrue(vm.sesion is Sesion.DeAdministrador)
        assertEquals("Benja Morales", vm.administrador?.nombre)
        assertEquals(Pantalla.Inicio, vm.pantalla)
    }

    @Test
    fun restauracionEnCurso_limpiaPreliminarYRegresaALoginAlRechazar() {
        SesionPersistente.guardar(DatosSesionGuardada("rep@cobre.cl", "Luis", "repartidor"), ahoraMs())
        val pendiente = kotlinx.coroutines.CompletableDeferred<PerfilResultado?>()
        val vm = CobreViewModel(
            FakeComandasRepository(),
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.test.UnconfinedTestDispatcher()),
            restaurarPerfil = { pendiente.await() },
        )
        assertTrue(vm.sesionRestaurando is Sesion.DeRepartidor)

        pendiente.complete(null)
        assertNull(vm.sesionRestaurando)
        assertNull(vm.sesion)
        assertEquals(Pantalla.Login, vm.pantalla)
        assertNotNull(vm.errorOperacion)
    }
}
