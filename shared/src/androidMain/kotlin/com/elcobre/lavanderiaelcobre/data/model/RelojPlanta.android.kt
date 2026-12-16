package com.elcobre.lavanderiaelcobre.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val LocaleChile: Locale = Locale.forLanguageTag("es-CL")
private val ZonaChile: TimeZone = TimeZone.getTimeZone("America/Santiago")
private val ZonaUtc: TimeZone = TimeZone.getTimeZone("UTC")

/** Devuelve la hora local actual del dispositivo en formato `HH:mm` (24 horas). */
internal actual fun obtenerHoraFormateadaActual(): String {
    val calendar = Calendar.getInstance()
    val hora = calendar.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val minuto = calendar.get(Calendar.MINUTE).toString().padStart(2, '0')
    return "$hora:$minuto"
}

/** Formatea una marca de tiempo en milisegundos como `dd/MM HH:mm` en configuración `es-CL`. */
actual fun fechaHoraLocal(ms: Long): String =
    SimpleDateFormat("dd/MM HH:mm", LocaleChile).format(Date(ms))

/** Formatea una marca de tiempo como "lun 16 dic, 18:30" en hora oficial de Chile. */
actual fun fechaHoraCortaPlanta(ms: Long): String =
    SimpleDateFormat("EEE d MMM, HH:mm", LocaleChile).apply { timeZone = ZonaChile }
        .format(Date(ms))
        .replace(".", "")

/** Descompone [ms] en fecha UTC de inicio de día y hora/minuto local para los pickers de Material 3. */
actual fun partesFechaHoraLocal(ms: Long): PartesFechaHora {
    val local = Calendar.getInstance().apply { timeInMillis = ms }
    val utc = Calendar.getInstance(ZonaUtc).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }
    return PartesFechaHora(
        fechaUtcInicioDiaMs = utc.timeInMillis,
        hora = local.get(Calendar.HOUR_OF_DAY),
        minuto = local.get(Calendar.MINUTE),
    )
}

/** Combina el día elegido en `DatePicker` (UTC) con [hora] y [minuto] en la zona horaria local. */
actual fun combinarFechaHoraLocal(fechaUtcInicioDiaMs: Long, hora: Int, minuto: Int): Long {
    val utc = Calendar.getInstance(ZonaUtc).apply { timeInMillis = fechaUtcInicioDiaMs }
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, utc.get(Calendar.YEAR))
        set(Calendar.MONTH, utc.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, hora)
        set(Calendar.MINUTE, minuto)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
