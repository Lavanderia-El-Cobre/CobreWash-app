package com.elcobre.lavanderiaelcobre

import com.elcobre.lavanderiaelcobre.data.AdministracionRepository
import com.elcobre.lavanderiaelcobre.data.AvisosRepository
import com.elcobre.lavanderiaelcobre.data.ComandasRepository
import com.elcobre.lavanderiaelcobre.data.ConteoFisico
import com.elcobre.lavanderiaelcobre.data.EditarVehiculoInput
import com.elcobre.lavanderiaelcobre.data.EstadoFlotaRemota
import com.elcobre.lavanderiaelcobre.data.InsumoInventario
import com.elcobre.lavanderiaelcobre.data.InventarioRepository
import com.elcobre.lavanderiaelcobre.data.NuevoVehiculoInput
import com.elcobre.lavanderiaelcobre.data.OperacionComandaException
import com.elcobre.lavanderiaelcobre.data.PaginaAvisos
import com.elcobre.lavanderiaelcobre.data.RecepcionRepository
import com.elcobre.lavanderiaelcobre.data.RepartoRepository
import com.elcobre.lavanderiaelcobre.data.RetornoFlotaInput
import com.elcobre.lavanderiaelcobre.data.SalidaFlotaInput
import com.elcobre.lavanderiaelcobre.data.VehiculosRepository
import com.elcobre.lavanderiaelcobre.data.model.Aviso
import com.elcobre.lavanderiaelcobre.data.model.ClienteFicha
import com.elcobre.lavanderiaelcobre.data.model.ComandaEntrega
import com.elcobre.lavanderiaelcobre.data.model.ComandaGestion
import com.elcobre.lavanderiaelcobre.data.model.ConductorFlota
import com.elcobre.lavanderiaelcobre.data.model.EntregasReparto
import com.elcobre.lavanderiaelcobre.data.model.EstadoComanda
import com.elcobre.lavanderiaelcobre.data.model.EtapaProceso
import com.elcobre.lavanderiaelcobre.data.model.FiltroComandas
import com.elcobre.lavanderiaelcobre.data.model.Operario
import com.elcobre.lavanderiaelcobre.data.model.PaginaComandas
import com.elcobre.lavanderiaelcobre.data.model.PanelReparto
import com.elcobre.lavanderiaelcobre.data.model.Pedido
import com.elcobre.lavanderiaelcobre.data.model.PeriodoReporte
import com.elcobre.lavanderiaelcobre.data.model.ReporteGestion
import com.elcobre.lavanderiaelcobre.data.model.ResumenPanel
import com.elcobre.lavanderiaelcobre.data.model.Sesion
import com.elcobre.lavanderiaelcobre.data.model.TipoClienteFicha
import com.elcobre.lavanderiaelcobre.data.model.Vehiculo
import com.elcobre.lavanderiaelcobre.data.offline.AccionPendiente
import com.elcobre.lavanderiaelcobre.data.offline.AccionesSinConexion
import com.elcobre.lavanderiaelcobre.data.offline.AlmacenEnMemoria
import com.elcobre.lavanderiaelcobre.data.offline.CacheLectura
import com.elcobre.lavanderiaelcobre.data.offline.ColaAcciones
import com.elcobre.lavanderiaelcobre.data.offline.EjecutorAcciones
import com.elcobre.lavanderiaelcobre.data.offline.HoraOriginal
import com.elcobre.lavanderiaelcobre.data.offline.RelojDispositivo
import com.elcobre.lavanderiaelcobre.data.offline.ResultadoEnvio
import com.elcobre.lavanderiaelcobre.data.offline.Sincronizador
import com.elcobre.lavanderiaelcobre.ui.CobreViewModel
import com.elcobre.lavanderiaelcobre.ui.InventarioState
import com.elcobre.lavanderiaelcobre.ui.VehiculosViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.ComandasViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.EntregasViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.PanelViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.RepartoViewModel
import com.elcobre.lavanderiaelcobre.ui.gestion.ReportesViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TiempoRealTest {

    @Test
    fun operario_recibeComandasDetalleYAvisosEnTiempoRealYDescartaTrasCerrarSesion() = runTest {
        val flujoComandas = MutableSharedFlow<List<Pedido>>()
        val flujoDetalle = MutableSharedFlow<Pedido?>()
        val flujoAvisos = MutableSharedFlow<PaginaAvisos>()
        val base = pedidosFixturePrueba().first()

        val repo = object : ComandasRepository by FakeComandasRepository() {
            override suspend fun asignadas(): List<Pedido> = emptyList()
            override fun observarAsignadas(): Flow<List<Pedido>> = flujoComandas
            override fun observarDetalle(id: String): Flow<Pedido?> = flujoDetalle
        }
        val avisosRepo = object : AvisosRepository {
            override suspend fun consultar(offset: Int, limit: Int) = PaginaAvisos(emptyList(), 0)
            override fun observar(offset: Int, limit: Int): Flow<PaginaAvisos> = flujoAvisos
        }

        val vm = CobreViewModel(
            repository = repo,
            scopeOverride = backgroundScope,
            avisosRepository = avisosRepo,
            restaurarPerfil = { null },
        )
        vm.iniciarSesion(Sesion.DeOperario(Operario("Camila", "Operaria")))
        testScheduler.runCurrent()

        val jobLista = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.observarComandas() }
        val jobDetalle = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.observarDetalle(base.id) }
        val jobAvisos = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.observarAvisos() }

        flujoComandas.emit(listOf(base))
        assertEquals(listOf(base.id), vm.pedidos.map { it.id })
        assertFalse(vm.cargando)

        val avanzado = base.copy(etapaActual = EtapaProceso.PLANCHADO)
        flujoDetalle.emit(avanzado)
        assertEquals(EtapaProceso.PLANCHADO, vm.pedido(base.id)?.etapaActual)

        val aviso = Aviso("a1", "Mantención", "Caldera a las 15:00", "2026-05-01", "Operarios")
        flujoAvisos.emit(PaginaAvisos(listOf(aviso), 1))
        assertEquals(1, vm.avisos.size)
        assertEquals("Mantención", vm.avisos.first().titulo)

        vm.cerrarSesion()
        flujoComandas.emit(listOf(base))
        flujoAvisos.emit(PaginaAvisos(listOf(aviso), 1))
        assertTrue(vm.pedidos.isEmpty())
        assertTrue(vm.avisos.isEmpty())

        jobLista.cancel()
        jobDetalle.cancel()
        jobAvisos.cancel()
    }

    @Test
    fun inventario_actualizaCatalogoYConteosEnTiempoReal() = runTest {
        val flujoCatalogo = MutableSharedFlow<List<InsumoInventario>>()
        val flujoConteos = MutableSharedFlow<List<ConteoFisico>>()
        val detergente = InsumoInventario("i1", "00000000-0000-4000-8000-000000000001", "Detergente", "L", 25.0, 10.0, true)
        val inactivo = detergente.copy(id = "i2", activo = false)

        val repo = object : InventarioRepository {
            override suspend fun catalogo() = emptyList<InsumoInventario>()
            override suspend fun porQr(codigo: String) = null
            override fun observarCatalogo(): Flow<List<InsumoInventario>> = flujoCatalogo
            override fun observarMisConteos(): Flow<List<ConteoFisico>> = flujoConteos
        }

        val state = InventarioState(backgroundScope, repo)
        state.cambiarSesion(true)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { state.observar() }

        flujoCatalogo.emit(listOf(detergente, inactivo))
        assertEquals(listOf(detergente), state.insumos)
        assertFalse(state.cargando)

        flujoCatalogo.emit(listOf(detergente.copy(stockActual = 18.0)))
        assertEquals(18.0, state.insumos.single().stockActual)

        flujoConteos.emit(listOf(ConteoFisico("i1", 17.5, 18.0)))
        assertEquals(17.5, state.conteoDe("i1")?.cantidadContada)

        state.cambiarSesion(false)
        flujoCatalogo.emit(listOf(detergente))
        assertTrue(state.insumos.isEmpty())
        job.cancel()
    }

    @Test
    fun vehiculos_recibeFlotaEnTiempoRealYDescartaAlCerrarSesion() = runTest {
        val flujoFlota = MutableSharedFlow<EstadoFlotaRemota>()
        val camion = Vehiculo(
            id = "v1",
            patente = "ABCD-12",
            marca = "Hyundai",
            modelo = "Porter",
            kilometrajeActual = 45_000,
        )
        val chofer = ConductorFlota(id = "u1", nombreCompleto = "Luis Díaz", rut = "12.345.678-5", rol = "repartidor")

        val repo = object : VehiculosRepository {
            override suspend fun consultarFlota() = EstadoFlotaRemota(emptyList(), emptyList(), emptyList())
            override suspend fun registrarVehiculo(input: NuevoVehiculoInput) = "v-new"
            override suspend fun editarVehiculo(input: EditarVehiculoInput) = Unit
            override suspend fun registrarSalida(input: SalidaFlotaInput) = "s-new"
            override suspend fun registrarRetorno(input: RetornoFlotaInput) = Unit
            override fun observarFlota(): Flow<EstadoFlotaRemota> = flujoFlota
        }

        val vm = VehiculosViewModel(repository = repo, scopeOverride = backgroundScope)
        vm.cambiarSesion(true)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.observarFlota() }

        flujoFlota.emit(EstadoFlotaRemota(listOf(camion), listOf(chofer), emptyList()))
        assertEquals(1, vm.vehiculos.size)
        assertEquals(1, vm.conductores.size)
        assertFalse(vm.cargando)

        flujoFlota.emit(EstadoFlotaRemota(listOf(camion.copy(kilometrajeActual = 45_250)), listOf(chofer), emptyList()))
        assertEquals(45_250, vm.vehiculos.single().kilometrajeActual)

        vm.cambiarSesion(false)
        flujoFlota.emit(EstadoFlotaRemota(listOf(camion), listOf(chofer), emptyList()))
        assertTrue(vm.vehiculos.isEmpty())
        job.cancel()
    }

    @Test
    fun gestion_panelComandasReportesYRepartoRespondenAFlujosEnVivo() = runTest {
        val flujoPanel = MutableSharedFlow<ResumenPanel>()
        val rangosPedidos = mutableListOf<Pair<Long, Long>>()
        val adminRepo = object : AdministracionRepository {
            override fun observarResumenPanel(): Flow<ResumenPanel> = flujoPanel
            override fun observarReporte(desdeMs: Long, hastaMs: Long): Flow<ReporteGestion> {
                rangosPedidos += desdeMs to hastaMs
                return flow { emit(ReporteGestion("$desdeMs", "$hastaMs", emptyList(), emptyList(), rangosPedidos.size)) }
            }
        }
        val panelVm = PanelViewModel(adminRepo, backgroundScope)
        val jobPanel = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { panelVm.observar() }

        flujoPanel.emit(ResumenPanel(pendientes = 3, enProceso = 5, listas = 2, conIncidencias = 1, conAtraso = 0, recientes = emptyList()))
        assertEquals(5, panelVm.resumen?.enProceso)
        assertFalse(panelVm.cargando)

        flujoPanel.emit(ResumenPanel(pendientes = 2, enProceso = 6, listas = 3, conIncidencias = 0, conAtraso = 1, recientes = emptyList()))
        assertEquals(6, panelVm.resumen?.enProceso)
        assertEquals(1, panelVm.resumen?.conAtraso)

        val reportesVm = ReportesViewModel(adminRepo, backgroundScope, ahora = { 10_000_000_000L })
        val jobReportes = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { reportesVm.observar() }
        assertEquals(1, reportesVm.reporte?.cerradas)
        reportesVm.elegirPeriodo(PeriodoReporte.SEMANA)
        testScheduler.runCurrent()
        assertTrue(rangosPedidos.size >= 2)
        assertEquals(PeriodoReporte.SEMANA, reportesVm.periodo)

        val flujoComandas = MutableSharedFlow<PaginaComandas>()
        val flujoDetalle = MutableSharedFlow<ComandaGestion?>()
        val comanda = ComandaGestion("c1", "ELCOBRE-1001", EstadoComanda.PENDIENTE, ClienteFicha("cl1", "Hotel"), 12_000.0, "", "1")
        val recepcionRepo = object : RecepcionRepository {
            override suspend fun detalle(id: String) = comanda
            override fun observarComandas(filtro: FiltroComandas, offset: Int, limit: Int): Flow<PaginaComandas> = flujoComandas
            override fun observarDetalle(id: String): Flow<ComandaGestion?> = flujoDetalle
        }
        val comandasVm = ComandasViewModel(recepcionRepo, backgroundScope)
        val jobComandas = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { comandasVm.observar() }
        flujoComandas.emit(PaginaComandas(listOf(comanda), 1, mapOf(EstadoComanda.PENDIENTE to 1)))
        assertEquals(1, comandasVm.comandas.size)
        comandasVm.abrirDetalle("c1")
        testScheduler.runCurrent()
        flujoDetalle.emit(comanda.copy(estado = EstadoComanda.EN_PROCESO))
        assertEquals(EstadoComanda.EN_PROCESO, comandasVm.detalle?.estado)

        val flujoPanelReparto = MutableSharedFlow<PanelReparto>()
        val flujoEntregas = MutableSharedFlow<EntregasReparto>()
        val repartoRepo = object : RepartoRepository {
            override fun observarPanel(): Flow<PanelReparto> = flujoPanelReparto
            override fun observarEntregas(): Flow<EntregasReparto> = flujoEntregas
        }
        val repartoVm = RepartoViewModel(repartoRepo, backgroundScope)
        val entregasVm = EntregasViewModel(repartoRepo, backgroundScope)
        val jobReparto = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repartoVm.observar() }
        val jobEntregas = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { entregasVm.observar() }

        val entrega = ComandaEntrega(
            id = "e1",
            numero = "ELCOBRE-2001",
            cliente = "Spa Sur",
            tipoCliente = TipoClienteFicha.HOTEL,
            telefono = null,
            direccion = "Av. Cobre 10",
            empresa = null,
            proyecto = null,
            observaciones = null,
            fechaEntregaEstimada = null,
            prendas = "2 prendas",
            problemas = emptyList(),
        )
        flujoEntregas.emit(EntregasReparto(listOf(entrega), emptyList()))
        assertEquals(1, entregasVm.comandas.size)

        jobPanel.cancel()
        jobReportes.cancel()
        jobComandas.cancel()
        jobReparto.cancel()
        jobEntregas.cancel()
    }

    @Test
    fun gestion_observarStreamMuestraErrorYSeLimpiaAlRecuperarse() = runTest {
        var intentos = 0
        val repo = object : AdministracionRepository {
            override fun observarResumenPanel(): Flow<ResumenPanel> = flow {
                if (intentos++ == 0) throw OperacionComandaException("Sin conexión al servidor")
                emit(ResumenPanel(1, 2, 3, 0, 0, emptyList()))
            }
        }
        val vm = PanelViewModel(repo, backgroundScope)
        vm.observar()
        assertEquals("Sin conexión al servidor", vm.error)
        assertFalse(vm.cargando)

        vm.observar()
        assertNull(vm.error)
        assertNotNull(vm.resumen)
    }

    @Test
    fun cacheLectura_guardarYLeerGuardadoAislanPorSesion() = runTest {
        val archivos = mutableMapOf<String, AlmacenEnMemoria>()
        var uidActual: String? = "operario-1"
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val reloj = object : RelojDispositivo {
            override fun ahoraMs() = 1_000_000_000L
            override fun monotonicoMs() = 50_000L
            override fun arranque() = "1"
            override fun zonaHoraria() = "America/Santiago"
        }
        val cola = ColaAcciones(AlmacenEnMemoria())
        val ejecutor = object : EjecutorAcciones {
            override suspend fun horaServidorMs(): Long? = null
            override suspend fun aplicar(accion: AccionPendiente, hora: HoraOriginal) = ResultadoEnvio.SinRed
            override suspend fun subirFotos(accion: AccionPendiente) = ResultadoEnvio.SinRed
        }
        val sync = Sincronizador(cola, ejecutor, reloj, uidActual = { uidActual })
        AccionesSinConexion.configurar(cola, sync, { uidActual }) {}
        CacheLectura.configurar(
            fabrica = { clave -> archivos.getOrPut(clave) { AlmacenEnMemoria() } },
            borrarTodo = { archivos.clear() },
            dispatcher = dispatcher,
        )

        val serializador = ListSerializer(String.serializer())
        CacheLectura.guardar("comandas-test", serializador, listOf("CMD-1", "CMD-2"))
        assertFalse(CacheLectura.desdeCache.value)

        val leido = CacheLectura.leerGuardado("comandas-test", serializador)
        assertEquals(listOf("CMD-1", "CMD-2"), leido)
        assertTrue(CacheLectura.desdeCache.value)

        CacheLectura.limpiar()
        assertNull(CacheLectura.leerGuardado("comandas-test", serializador))
        assertFalse(CacheLectura.desdeCache.value)
        uidActual = null
    }
}
