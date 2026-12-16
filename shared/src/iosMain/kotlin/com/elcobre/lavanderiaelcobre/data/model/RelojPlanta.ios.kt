package com.elcobre.lavanderiaelcobre.data.model

import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.localTimeZone
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.timeZoneWithName

private const val EPOCA_IOS_SEGUNDOS = 978_307_200.0

private fun nsDateDeMs(ms: Long): NSDate = NSDate(timeIntervalSinceReferenceDate = ms / 1000.0 - EPOCA_IOS_SEGUNDOS)

/**
 * Obtiene la hora actual del dispositivo en formato `HH:mm` usando [NSCalendar.currentCalendar]
 * y la zona horaria local de iOS.
 */
internal actual fun obtenerHoraFormateadaActual(): String {
    val date = NSDate()
    val calendar = NSCalendar.currentCalendar
    val hora = calendar.component(NSCalendarUnitHour, fromDate = date).toInt().toString().padStart(2, '0')
    val minuto = calendar.component(NSCalendarUnitMinute, fromDate = date).toInt().toString().padStart(2, '0')
    return "$hora:$minuto"
}

/**
 * Formatea un instante Unix en milisegundos (`ms`) como `dd/MM HH:mm` en la zona horaria local
 * de iOS mediante [NSDateFormatter].
 */
actual fun fechaHoraLocal(ms: Long): String {
    val formato = NSDateFormatter()
    formato.dateFormat = "dd/MM HH:mm"
    return formato.stringFromDate(nsDateDeMs(ms))
}

/** Formatea un instante Unix como "lun 16 dic, 18:30" en hora de Chile (`America/Santiago`). */
actual fun fechaHoraCortaPlanta(ms: Long): String {
    val formato = NSDateFormatter()
    formato.locale = NSLocale("es_CL")
    formato.timeZone = NSTimeZone.timeZoneWithName("America/Santiago") ?: NSTimeZone.localTimeZone
    formato.dateFormat = "EEE d MMM, HH:mm"
    return formato.stringFromDate(nsDateDeMs(ms)).replace(".", "")
}

/** Descompone [ms] en fecha UTC de inicio de día y hora/minuto local en iOS. */
actual fun partesFechaHoraLocal(ms: Long): PartesFechaHora {
    val fecha = nsDateDeMs(ms)
    val local = NSCalendar.currentCalendar
    val componentes = NSDateComponents().apply {
        year = local.component(NSCalendarUnitYear, fromDate = fecha)
        month = local.component(NSCalendarUnitMonth, fromDate = fecha)
        day = local.component(NSCalendarUnitDay, fromDate = fecha)
    }
    val utc = (NSCalendar.currentCalendar.copy() as NSCalendar).apply {
        timeZone = NSTimeZone.timeZoneWithName("UTC") ?: NSTimeZone.localTimeZone
    }
    val inicioUtc = utc.dateFromComponents(componentes)
    val utcMs = ((inicioUtc?.timeIntervalSince1970 ?: (ms / 1000.0)) * 1000.0).toLong()
    return PartesFechaHora(
        fechaUtcInicioDiaMs = utcMs,
        hora = local.component(NSCalendarUnitHour, fromDate = fecha).toInt(),
        minuto = local.component(NSCalendarUnitMinute, fromDate = fecha).toInt(),
    )
}

/** Combina el día elegido (UTC) con [hora] y [minuto] locales en iOS. */
actual fun combinarFechaHoraLocal(fechaUtcInicioDiaMs: Long, hora: Int, minuto: Int): Long {
    val fechaUtc = nsDateDeMs(fechaUtcInicioDiaMs)
    val utc = (NSCalendar.currentCalendar.copy() as NSCalendar).apply {
        timeZone = NSTimeZone.timeZoneWithName("UTC") ?: NSTimeZone.localTimeZone
    }
    val componentes = NSDateComponents().apply {
        year = utc.component(NSCalendarUnitYear, fromDate = fechaUtc)
        month = utc.component(NSCalendarUnitMonth, fromDate = fechaUtc)
        day = utc.component(NSCalendarUnitDay, fromDate = fechaUtc)
        hour = hora.toLong()
        minute = minuto.toLong()
        second = 0
    }
    val combinada = NSCalendar.currentCalendar.dateFromComponents(componentes)
    return ((combinada?.timeIntervalSince1970 ?: (fechaUtcInicioDiaMs / 1000.0)) * 1000.0).toLong()
}
