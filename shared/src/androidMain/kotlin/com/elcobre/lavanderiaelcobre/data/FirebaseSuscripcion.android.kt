package com.elcobre.lavanderiaelcobre.data

import com.elcobre.lavanderiaelcobre.data.offline.AccionesSinConexion
import com.elcobre.lavanderiaelcobre.data.offline.CacheLectura
import com.google.firebase.dataconnect.QueryRef
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.serialization.KSerializer

private const val REINTENTO_BASE_MS = 5_000L
private const val REINTENTO_MAX_MS = 30_000L
private const val MAX_SHIFT_BACKOFF = 3

/**
 * Suscribe una [QueryRef] de Firebase Data Connect en tiempo real (`subscribe().flow`),
 * traduciendo errores de transporte/autorización a [OperacionComandaException] y reconectando
 * con backoff exponencial si el canal cae tras haber entregado datos.
 */
internal fun <Data : Any, Vars, Out> suscribirConsulta(
    crearRef: () -> QueryRef<Data, Vars>,
    mapear: suspend (Data) -> Out,
): Flow<Out> = flow {
    var emitido = false
    var intentos = 0
    while (currentCoroutineContext().isActive) {
        try {
            solicitud {
                crearRef().subscribe().flow.collect { evento ->
                    val data = solicitud { evento.result.getOrThrow().data }
                    val mapeado = solicitud { mapear(data) }
                    intentos = 0
                    emitido = true
                    emit(mapeado)
                }
            }
            // Si el flujo remoto cerró normalmente mientras seguimos activos, reintenta tras una breve pausa.
            delay(REINTENTO_BASE_MS)
        } catch (error: OperacionComandaException) {
            if (!emitido || !CacheLectura.esErrorSinConexion(error)) throw error
            esperarReconexion(intentos++)
        }
    }
}

/**
 * Variante con respaldo sin conexión de [suscribirConsulta]: cada emisión remota actualiza
 * [CacheLectura] para la cuenta activa y, si falla la red antes del primer dato, sirve la
 * última copia local y reconecta en cuanto vuelve la conectividad.
 */
internal fun <Data : Any, Vars, Out> suscribirConCache(
    clave: String,
    serializador: KSerializer<Out>,
    crearRef: () -> QueryRef<Data, Vars>,
    mapear: suspend (Data) -> Out,
): Flow<Out> = flow {
    var emitido = false
    var intentos = 0
    while (currentCoroutineContext().isActive) {
        try {
            solicitud {
                crearRef().subscribe().flow.collect { evento ->
                    val data = solicitud { evento.result.getOrThrow().data }
                    val mapeado = solicitud { mapear(data) }
                    CacheLectura.guardar(clave, serializador, mapeado)
                    intentos = 0
                    emitido = true
                    emit(mapeado)
                }
            }
            delay(REINTENTO_BASE_MS)
        } catch (error: OperacionComandaException) {
            if (!CacheLectura.esErrorSinConexion(error)) throw error
            if (!emitido) {
                val copia = CacheLectura.leerGuardado(clave, serializador) ?: throw error
                emitido = true
                emit(copia)
            }
            esperarReconexion(intentos++)
        }
    }
}

/** Espera conectividad si el equipo está offline o aplica backoff exponencial acotado. */
private suspend fun esperarReconexion(intento: Int) {
    if (!AccionesSinConexion.conectado.value) {
        AccionesSinConexion.conectado.first { it }
    } else {
        val espera = (REINTENTO_BASE_MS shl intento.coerceAtMost(MAX_SHIFT_BACKOFF)).coerceAtMost(REINTENTO_MAX_MS)
        delay(espera)
    }
}
