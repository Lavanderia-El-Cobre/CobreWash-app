package com.elcobre.lavanderiaelcobre.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Implementación provisional de consulta de avisos en iOS.
 *
 * Firebase Data Connect aún no está integrado en la compilación de iOS, por lo que falla de forma
 * explícita con [OperacionComandaException] en lugar de devolver una lista vacía silenciosa.
 */
internal actual suspend fun consultarAvisosFirebase(offset: Int, limit: Int): PaginaAvisos =
    throw OperacionComandaException("Los avisos de Firebase aún no están disponibles en iOS.")

internal actual fun observarAvisosFirebase(offset: Int, limit: Int): Flow<PaginaAvisos> =
    flow { emit(consultarAvisosFirebase(offset, limit)) }
