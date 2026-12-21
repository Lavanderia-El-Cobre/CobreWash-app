package com.elcobre.lavanderiaelcobre.data

import com.elcobre.lavanderiaelcobre.data.model.Aviso
import com.elcobre.lavanderiaelcobre.data.offline.CacheLectura
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable

/** Página de avisos internos devuelta por el servidor junto con el [total] disponible. */
@Serializable
data class PaginaAvisos(val avisos: List<Aviso>, val total: Int)

/** Contrato para consultar avisos internos dirigidos al personal de forma paginada. */
fun interface AvisosRepository {
    suspend fun consultar(offset: Int, limit: Int): PaginaAvisos

    /** Suscripción en tiempo real a los avisos del operario. */
    fun observar(offset: Int, limit: Int): Flow<PaginaAvisos> = flow { emit(consultar(offset, limit)) }
}

/**
 * Implementación de [AvisosRepository] que delega en Firebase y conserva la primera página
 * en [CacheLectura] para que el personal pueda consultar avisos activos aun sin conexión.
 */
class FirebaseAvisosRepository : AvisosRepository {
    override suspend fun consultar(offset: Int, limit: Int): PaginaAvisos = if (offset == 0) {
        CacheLectura.leer("avisos-operario", PaginaAvisos.serializer()) { consultarAvisosFirebase(0, limit) }
    } else {
        consultarAvisosFirebase(offset, limit)
    }

    override fun observar(offset: Int, limit: Int): Flow<PaginaAvisos> = observarAvisosFirebase(offset, limit)
}

/** Puente `expect`/`actual` para leer los avisos paginados desde Firebase Data Connect. */
internal expect suspend fun consultarAvisosFirebase(offset: Int, limit: Int): PaginaAvisos

/** Puente `expect`/`actual` para suscribirse en tiempo real a los avisos del equipo operativo. */
internal expect fun observarAvisosFirebase(offset: Int, limit: Int): Flow<PaginaAvisos>
