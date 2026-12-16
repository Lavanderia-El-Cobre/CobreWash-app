package com.elcobre.lavanderiaelcobre.data.model

/**
 * Proveedor multiplataforma de la hora actual en formato "HH:mm" usando la zona horaria local.
 */
internal expect fun obtenerHoraFormateadaActual(): String

/** Formatea un timestamp en milisegundos como "dd/MM HH:mm" en la zona horaria del dispositivo. */
expect fun fechaHoraLocal(ms: Long): String

/** Formatea un timestamp como "lun 16 dic, 18:30" en zona horaria de Chile (`America/Santiago`). */
expect fun fechaHoraCortaPlanta(ms: Long): String

/** Descompone un instante Unix en fecha (inicio de día UTC) y hora/minuto local del dispositivo. */
expect fun partesFechaHoraLocal(ms: Long): PartesFechaHora

/** Combina el día elegido (medianoche UTC de `DatePicker`) con [hora] y [minuto] locales. */
expect fun combinarFechaHoraLocal(fechaUtcInicioDiaMs: Long, hora: Int, minuto: Int): Long
