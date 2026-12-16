package com.elcobre.lavanderiaelcobre

import com.elcobre.lavanderiaelcobre.data.model.MAX_DIAS_ENTREGA
import com.elcobre.lavanderiaelcobre.data.model.describirEntrega
import com.elcobre.lavanderiaelcobre.data.model.entregaEnHorasMs
import com.elcobre.lavanderiaelcobre.data.model.validarEntregaEstimada
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pruebas del cálculo, validación y descripción relativa de la entrega estimada opcional. */
class EntregaEstimadaTest {
    private val minuto = 60_000L
    private val hora = 3_600_000L
    private val dia = 86_400_000L

    // Base exacta en hora cerrada: 2026-12-15T18:00:00Z (múltiplo exacto de 1 hora).
    private val baseHoraExacta = 1_797_357_600_000L

    @Test
    fun entregaEnHoras_redondeaAlCuartoDeHoraSiguiente() {
        // 18:07:30 + 4 h = 22:07:30 -> 22:15:00.
        val ahora = baseHoraExacta + 7 * minuto + 30_000L
        assertEquals(baseHoraExacta + 4 * hora + 15 * minuto, entregaEnHorasMs(4, ahora))

        // 18:00:45 + 24 h = +24 h exactas (sin saltar al siguiente cuarto).
        val enPunto = baseHoraExacta + 45_000L
        assertEquals(baseHoraExacta + 24 * hora, entregaEnHorasMs(24, enPunto))

        // 18:15:00 + 4 h = 22:15:00 exactas.
        val cuarto = baseHoraExacta + 15 * minuto
        assertEquals(baseHoraExacta + 4 * hora + 15 * minuto, entregaEnHorasMs(4, cuarto))
    }

    @Test
    fun validarEntregaEstimada_aceptaVacioYFuturoAcotado() {
        assertNull(validarEntregaEstimada(null, baseHoraExacta))
        assertNotNull(validarEntregaEstimada(baseHoraExacta, baseHoraExacta))
        assertNotNull(validarEntregaEstimada(baseHoraExacta - minuto, baseHoraExacta))
        assertNull(validarEntregaEstimada(baseHoraExacta + 4 * hora, baseHoraExacta))
        assertNull(validarEntregaEstimada(baseHoraExacta + MAX_DIAS_ENTREGA * dia, baseHoraExacta))
        assertNotNull(validarEntregaEstimada(baseHoraExacta + MAX_DIAS_ENTREGA * dia + minuto, baseHoraExacta))
    }

    @Test
    fun describirEntrega_calculaPlazoProximaYAtrasada() {
        assertNull(describirEntrega(null, baseHoraExacta) { "f" })

        val enMinutos = describirEntrega(baseHoraExacta + 25 * minuto, baseHoraExacta) { "mar 15 dic, 18:25" }!!
        assertEquals("en 25 min", enMinutos.relativo)
        assertTrue(enMinutos.proxima)
        assertFalse(enMinutos.atrasada)

        val enHoras = describirEntrega(baseHoraExacta + 5 * hora, baseHoraExacta) { "mar 15 dic, 23:00" }!!
        assertEquals("en 5 h", enHoras.relativo)
        assertFalse(enHoras.proxima)
        assertFalse(enHoras.atrasada)

        val enDias = describirEntrega(baseHoraExacta + 3 * dia, baseHoraExacta) { "vie 18 dic, 18:00" }!!
        assertEquals("en 3 d", enDias.relativo)
        assertFalse(enDias.proxima)
        assertFalse(enDias.atrasada)

        val atrasada = describirEntrega(baseHoraExacta - 2 * dia, baseHoraExacta) { "dom 13 dic, 18:00" }!!
        assertEquals("atrasada 2 d", atrasada.relativo)
        assertTrue(atrasada.atrasada)
        assertFalse(atrasada.proxima)
    }
}
