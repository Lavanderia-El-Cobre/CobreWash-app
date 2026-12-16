package com.elcobre.lavanderiaelcobre.data

import com.elcobre.lavanderiaelcobre.data.model.NivelStock
import com.elcobre.lavanderiaelcobre.data.model.PesoPrendaInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class IaWebTest {
    @Test
    fun construirCuerpoEstimacion_incluyePrendasSoloCuandoHayDesglose() {
        val sinPrendas = construirCuerpoEstimacion("serv-1", 10.0)
        assertEquals("serv-1", sinPrendas["tipoServicioId"]?.jsonPrimitive?.content)
        assertEquals(10.0, sinPrendas["pesoKg"]?.jsonPrimitive?.double)
        assertFalse("prendas" in sinPrendas)

        val conPrendas = construirCuerpoEstimacion(
            "serv-1",
            10.0,
            listOf(PesoPrendaInput("p-1", 6.0), PesoPrendaInput("p-2", 4.0)),
        )
        assertTrue("prendas" in conPrendas)
        val arreglo = conPrendas["prendas"]!!.jsonArray
        assertEquals(2, arreglo.size)
        assertEquals("p-1", arreglo[0].jsonObject["tipoPrendaId"]?.jsonPrimitive?.content)
        assertEquals(6.0, arreglo[0].jsonObject["pesoKg"]?.jsonPrimitive?.double)
    }

    @Test
    fun leerEstimacion_soportaRespuestaConYSinPorPrenda() {
        val respuestaLegacy = """
            {
              "insumos": [
                { "nombre": "Cloro", "unidad": "L", "minimo": 0.15, "maximo": 0.2, "nivel": "ok" }
              ],
              "alerta": false,
              "sinTasas": false
            }
        """.trimIndent()
        val legacy = leerEstimacion(respuestaLegacy)
        assertEquals(1, legacy.insumos.size)
        assertNull(legacy.insumos.single().stockActual)
        assertTrue(legacy.porPrenda.isEmpty())

        val respuestaIa01 = """
            {
              "insumos": [
                { "nombre": "Cloro", "unidad": "L", "minimo": 0.2, "maximo": 0.3, "nivel": "insuficiente", "stockActual": 0.1 }
              ],
              "alerta": true,
              "sinTasas": false,
              "porPrenda": [
                {
                  "tipoPrendaId": "p-toalla",
                  "nombre": "TOALLA",
                  "pesoKg": 6.0,
                  "factor": 1.5,
                  "insumos": [
                    { "insumoId": "i1", "nombre": "Cloro", "unidad": "L", "estimado": 0.18 }
                  ]
                }
              ]
            }
        """.trimIndent()
        val ia01 = leerEstimacion(respuestaIa01)
        assertEquals(NivelStock.INSUFICIENTE, ia01.insumos.single().nivel)
        assertEquals(0.1, ia01.insumos.single().stockActual)
        assertEquals(1, ia01.porPrenda.size)
        val prenda = ia01.porPrenda.single()
        assertEquals("p-toalla", prenda.tipoPrendaId)
        assertEquals("TOALLA", prenda.nombre)
        assertEquals(1.5, prenda.factor)
        assertEquals(0.18, prenda.insumos.single().estimado)
    }
}
