package com.elcobre.lavanderiaelcobre.data

import com.elcobre.lavanderiaelcobre.data.offline.AccionesSinConexion
import com.elcobre.lavanderiaelcobre.data.offline.CacheLectura
import com.elcobre.lavanderiaelcobre.data.offline.TipoAccion

import com.elcobre.lavanderiaelcobre.data.model.ClienteFicha
import com.elcobre.lavanderiaelcobre.data.model.ComandaGestion
import com.elcobre.lavanderiaelcobre.data.model.EstadoComanda
import com.elcobre.lavanderiaelcobre.data.model.LineaComanda
import com.elcobre.lavanderiaelcobre.data.model.PaginaProduccion
import com.elcobre.lavanderiaelcobre.data.model.PersonaRef
import com.elcobre.lavanderiaelcobre.dataconnect.ComandaEstado
import com.elcobre.lavanderiaelcobre.dataconnect.ExampleConnector
import com.elcobre.lavanderiaelcobre.dataconnect.GetSeguimientoProduccionQuery
import com.elcobre.lavanderiaelcobre.dataconnect.execute
import com.elcobre.lavanderiaelcobre.dataconnect.instance
import com.elcobre.lavanderiaelcobre.dataconnect.ref
import com.google.firebase.dataconnect.QueryRef
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

/** Implementación Android de [ProduccionRepository] sobre Data Connect y cola sin conexión. */
actual fun crearProduccionRepository(): ProduccionRepository = FirebaseProduccionRepository()

private fun GetSeguimientoProduccionQuery.Data.ComandasItem.aGestion(): ComandaGestion = ComandaGestion(
    id = id.toString(),
    numero = numeroComanda,
    estado = EstadoComanda.desdeCodigo(estado.stringValue),
    cliente = ClienteFicha(id = "", nombre = cliente.nombre),
    valorTotal = 0.0,
    fechaRecepcion = fechaHora(fechaRecepcion),
    fechaRecepcionMs = fechaRecepcion.millis(),
    actualizadoEn = "",
    lineas = comandaDetalles_on_comanda.map { LineaComanda(it.tipoPrenda.nombre, it.tipoServicio.nombre, it.cantidad, 0.0) },
    etapas = normalizarEtapas(
        comandaEtapas_on_comanda.map {
            EtapaCruda(
                it.etapaId.toString(), it.nombreEtapa, it.ordenEtapa, it.tiempoEstimadoMin, it.estado.stringValue,
                it.fechaInicio, it.fechaCompletado,
                it.operario?.let { o -> nombreCompleto(o.nombre, o.apellido) },
                it.asignadoA?.let { a -> nombreCompleto(a.nombre, a.apellido) }, it.asignadoA?.id,
                it.etapa.nombre, it.etapa.orden, it.etapa.tiempoEstimadoMin,
            )
        },
    ),
)

/**
 * Seguimiento de producción de toda la planta (`GetSeguimientoProduccion`), equivalente a
 * `/intranet/seguimiento`. Completar etapas y reportar incidencias pasan por [AccionesSinConexion]
 * para tolerar cortes de red en planta; consultas y reasignaciones van directo al servidor.
 */
private class FirebaseProduccionRepository : ProduccionRepository {
    private val dc get() = ExampleConnector.instance

    override suspend fun seguimiento(buscar: String, offset: Int, limit: Int): PaginaProduccion {
        val termino = buscar.trim()
        if (termino.isEmpty() && offset == 0) {
            return CacheLectura.leer("produccion-planta", PaginaProduccion.serializer()) {
                consultarSeguimientoRemoto(termino, offset, limit)
            }
        }
        return try {
            consultarSeguimientoRemoto(termino, offset, limit)
        } catch (error: OperacionComandaException) {
            if (!CacheLectura.esErrorSinConexion(error)) throw error
            val guardada = CacheLectura.guardado("produccion-planta", PaginaProduccion.serializer())
                ?: throw error
            val filtradas = guardada.comandas.filter {
                termino.isEmpty() ||
                    it.numero.contains(termino, ignoreCase = true) ||
                    it.cliente.nombre.contains(termino, ignoreCase = true)
            }
            PaginaProduccion(
                comandas = filtradas.drop(offset).take(limit),
                total = filtradas.size,
                operarios = guardada.operarios,
            )
        }
    }

    private suspend fun consultarSeguimientoRemoto(buscar: String, offset: Int, limit: Int): PaginaProduccion = solicitud {
        val data = dc.getSeguimientoProduccion.ref {
            this.limit = limit
            this.offset = offset
            this.buscar = buscar
        }.execute(QueryRef.FetchPolicy.SERVER_ONLY).data
        PaginaProduccion(
            comandas = data.comandas.map { it.aGestion() },
            total = data.total.firstOrNull()?._count ?: data.comandas.size,
            operarios = data.operarios.map { PersonaRef(it.id, nombreCompleto(it.nombre, it.apellido)) },
        )
    }

    override fun observarSeguimiento(buscar: String, offset: Int, limit: Int): Flow<PaginaProduccion> {
        val termino = buscar.trim()
        val ref = {
            dc.getSeguimientoProduccion.ref {
                this.limit = limit
                this.offset = offset
                this.buscar = termino
            }
        }
        val mapear: suspend (GetSeguimientoProduccionQuery.Data) -> PaginaProduccion = { data ->
            PaginaProduccion(
                comandas = data.comandas.map { it.aGestion() },
                total = data.total.firstOrNull()?._count ?: data.comandas.size,
                operarios = data.operarios.map { PersonaRef(it.id, nombreCompleto(it.nombre, it.apellido)) },
            )
        }
        if (termino.isEmpty() && offset == 0) {
            return suscribirConCache("produccion-planta", PaginaProduccion.serializer(), ref, mapear)
        }
        return suscribirConsulta(ref, mapear).catch { error ->
            val falla = error as? OperacionComandaException ?: throw error
            if (!CacheLectura.esErrorSinConexion(falla)) throw falla
            val guardada = CacheLectura.leerGuardado("produccion-planta", PaginaProduccion.serializer()) ?: throw falla
            val filtradas = guardada.comandas.filter {
                termino.isEmpty() ||
                    it.numero.contains(termino, ignoreCase = true) ||
                    it.cliente.nombre.contains(termino, ignoreCase = true)
            }
            emit(
                PaginaProduccion(
                    comandas = filtradas.drop(offset).take(limit),
                    total = filtradas.size,
                    operarios = guardada.operarios,
                ),
            )
        }
    }

    override suspend fun completarEtapa(comanda: ComandaGestion) {
        val etapa = comanda.etapaActual ?: throw OperacionComandaException("La comanda no tiene etapas pendientes.")
        AccionesSinConexion.ejecutar(
            TipoAccion.COMPLETAR_ETAPA,
            entidad = comanda.id,
            datos = mapOf(
                "comandaId" to comanda.id, "etapaId" to etapa.id, "orden" to "${etapa.orden}",
                "estadoComanda" to estadoTrasCompletar(etapa.orden),
            ),
            descripcion = "Completar ${etapa.nombre} · ${comanda.numero}",
        )
    }

    override suspend fun reasignar(comandaId: String, etapaId: String, operarioId: String, motivo: String): Unit = solicitud {
        dc.reasignarOperarioEtapa.execute(UUID.fromString(comandaId), UUID.fromString(etapaId), operarioId) {
            this.motivo = motivo.trim().ifEmpty { null }?.take(200)
        }
    }

    override suspend fun reportarIncidencia(comandaId: String, motivo: String, descripcion: String) = AccionesSinConexion.ejecutar(
        TipoAccion.REGISTRAR_INCIDENCIA,
        entidad = comandaId,
        datos = mapOf("comandaId" to comandaId, "motivo" to motivo, "descripcion" to descripcion.trim().ifEmpty { null }?.take(300)),
        descripcion = "Incidencia: $motivo",
    )
}
