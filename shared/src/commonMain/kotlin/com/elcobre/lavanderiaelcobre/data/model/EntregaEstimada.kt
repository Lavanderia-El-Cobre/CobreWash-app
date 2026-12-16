package com.elcobre.lavanderiaelcobre.data.model

import kotlin.math.floor

/**
 * Entrega estimada opcional de una comanda, portada de `lib/comandas/entrega-estimada.ts`:
 * atajos de planificación, validación de horizonte (futuro y hasta 60 días) y descripción
 * relativa ("en 3 h", "atrasada 2 d") para listas y fichas de detalle.
 */

private const val MINUTO_MS = 60_000L
private const val CUARTO_HORA_MS = 15 * MINUTO_MS
private const val HORA_MS = 3_600_000L
private const val DIA_MS = 86_400_000L
private const val UMBRAL_PROXIMA_MS = 3 * HORA_MS

/** Plazo máximo admitido: más allá suele ser un error al elegir el año. */
const val MAX_DIAS_ENTREGA = 60

/** Fecha (medianoche UTC del día elegido, compatible con Material 3 DatePicker) y hora local. */
data class PartesFechaHora(val fechaUtcInicioDiaMs: Long, val hora: Int, val minuto: Int)

/** Atajo del formulario; `horas = null` deja la comanda sin estimación. */
data class AtajoEntrega(val id: String, val etiqueta: String, val horas: Int?)

/** Atajos rápidos del formulario, iguales a `ATAJOS_ENTREGA` de la web. */
val AtajosEntrega = listOf(
    AtajoEntrega("sin", "Sin definir", null),
    AtajoEntrega("4h", "En 4 h", 4),
    AtajoEntrega("24h", "24 h", 24),
    AtajoEntrega("48h", "48 h", 48),
    AtajoEntrega("72h", "72 h", 72),
)

/** Descripción de una entrega estimada respecto del instante actual. */
data class DescripcionEntrega(
    /** "en 3 h", "atrasada 2 d". */
    val relativo: String,
    /** "lun 16 dic, 18:30" en hora de Chile. */
    val fecha: String,
    val atrasada: Boolean,
    /** Menos de 3 horas para la entrega. */
    val proxima: Boolean,
)

private fun moduloPositivo(valor: Long, divisor: Long): Long = ((valor % divisor) + divisor) % divisor

/** Redondeo igual a `Math.round` de JavaScript (las mitades suben). */
private fun redondearEntero(valor: Double): Long = floor(valor + 0.5).toLong()

/**
 * Suma [horas] a [ahoraMs] y redondea hacia arriba al cuarto de hora siguiente
 * (por ejemplo, "18:07" pasa a "18:15"), igual que `entregaEnHoras` de la web.
 */
fun entregaEnHorasMs(horas: Int, ahoraMs: Long): Long {
    val objetivo = ahoraMs + horas * HORA_MS
    val sinSegundos = objetivo - moduloPositivo(objetivo, MINUTO_MS)
    val resto = moduloPositivo(sinSegundos, CUARTO_HORA_MS)
    return if (resto == 0L) sinSegundos else sinSegundos + (CUARTO_HORA_MS - resto)
}

/** Mensaje de error para el formulario, o `null` si el valor es aceptable (`null` incluido). */
fun validarEntregaEstimada(entregaMs: Long?, ahoraMs: Long): String? = when {
    entregaMs == null -> null
    entregaMs <= ahoraMs -> "La entrega estimada debe ser posterior a este momento."
    entregaMs - ahoraMs > MAX_DIAS_ENTREGA * DIA_MS -> "La entrega estimada no puede superar $MAX_DIAS_ENTREGA días."
    else -> null
}

private fun plazo(ms: Long): String {
    val minutos = redondearEntero(ms.toDouble() / MINUTO_MS)
    val horas = redondearEntero(minutos / 60.0)
    return when {
        minutos < 60 -> "${maxOf(1L, minutos)} min"
        horas < 48 -> "$horas h"
        else -> "${redondearEntero(horas / 24.0)} d"
    }
}

/** Describe una entrega estimada respecto de [ahoraMs]; `null` si no hay fecha. */
fun describirEntrega(
    entregaMs: Long?,
    ahoraMs: Long,
    formatearFecha: (Long) -> String = ::fechaHoraCortaPlanta,
): DescripcionEntrega? {
    if (entregaMs == null) return null
    val diferencia = entregaMs - ahoraMs
    val fecha = formatearFecha(entregaMs)
    return if (diferencia < 0) {
        DescripcionEntrega(relativo = "atrasada ${plazo(-diferencia)}", fecha = fecha, atrasada = true, proxima = false)
    } else {
        DescripcionEntrega(relativo = "en ${plazo(diferencia)}", fecha = fecha, atrasada = false, proxima = diferencia < UMBRAL_PROXIMA_MS)
    }
}
