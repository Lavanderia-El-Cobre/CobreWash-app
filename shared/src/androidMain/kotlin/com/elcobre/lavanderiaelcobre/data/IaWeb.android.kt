package com.elcobre.lavanderiaelcobre.data

import com.elcobre.lavanderiaelcobre.data.model.ConsumoPrendaInsumo
import com.elcobre.lavanderiaelcobre.data.model.DesglosePrenda
import com.elcobre.lavanderiaelcobre.data.model.EstimacionConsumo
import com.elcobre.lavanderiaelcobre.data.model.InsumoEstimado
import com.elcobre.lavanderiaelcobre.data.model.NivelStock
import com.elcobre.lavanderiaelcobre.data.model.PesoPrendaInput
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

private const val ENDPOINT_ESTIMACION = "$ORIGEN_WEB/api/ia/estimar-comanda"
private const val LIMITE_RESPUESTA = 64 * 1024

/**
 * Pide a la web la estimación de consumo de insumos de una comanda. La app no incluye el
 * modelo de IA ni ninguna clave: envía el ID token de la sesión y el servidor verifica rol,
 * cuenta activa y revocación antes de calcular. Cuando [prendas] no está vacía, el servidor
 * pondera cada kg por el factor de la prenda y devuelve el desglose `porPrenda` (IA01).
 */
@Suppress("ThrowsCount") // Un mensaje por tipo de falla: respuesta del servidor, red o JSON.
internal suspend fun estimarConsumoWeb(
    tipoServicioId: String,
    pesoKg: Double,
    prendas: List<PesoPrendaInput> = emptyList(),
): EstimacionConsumo {
    val token = tokenEvidencia()
    return withContext(Dispatchers.IO) {
        val conexion = URL(ENDPOINT_ESTIMACION).openConnection() as HttpURLConnection
        try {
            conexion.requestMethod = "POST"
            conexion.connectTimeout = 10_000
            conexion.readTimeout = 15_000
            conexion.doOutput = true
            conexion.setRequestProperty("Authorization", "Bearer $token")
            conexion.setRequestProperty("Content-Type", "application/json")
            val cuerpo = construirCuerpoEstimacion(tipoServicioId, pesoKg, prendas).toString().toByteArray()
            conexion.setFixedLengthStreamingMode(cuerpo.size)
            conexion.outputStream.use { it.write(cuerpo) }
            val codigo = conexion.responseCode
            val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
            val texto = flujo?.use { leerAcotado(it) }.orEmpty()
            if (codigo !in 200..299) {
                val mensaje = runCatching {
                    Json.parseToJsonElement(texto).jsonObject["error"]?.jsonPrimitive?.contentOrNull
                }.getOrNull()?.takeIf { it.isNotBlank() }
                throw OperacionComandaException(mensaje ?: "No se pudo cargar la estimación ($codigo).")
            }
            leerEstimacion(texto)
        } catch (error: IOException) {
            throw OperacionComandaException("No se pudo cargar la estimación. Puedes guardar la comanda igualmente.", error)
        } catch (error: SerializationException) {
            throw OperacionComandaException("La estimación llegó incompleta. Puedes guardar la comanda igualmente.", error)
        } catch (error: IllegalArgumentException) {
            throw OperacionComandaException("La estimación llegó incompleta. Puedes guardar la comanda igualmente.", error)
        } finally {
            conexion.disconnect()
        }
    }
}

/** Construye el cuerpo JSON de `POST /api/ia/estimar-comanda`; omite `prendas` cuando está vacía. */
internal fun construirCuerpoEstimacion(
    tipoServicioId: String,
    pesoKg: Double,
    prendas: List<PesoPrendaInput> = emptyList(),
): JsonObject = buildJsonObject {
    put("tipoServicioId", tipoServicioId)
    put("pesoKg", pesoKg)
    if (prendas.isNotEmpty()) {
        putJsonArray("prendas") {
            prendas.forEach { prenda ->
                add(
                    buildJsonObject {
                        put("tipoPrendaId", prenda.tipoPrendaId)
                        put("pesoKg", prenda.pesoKg)
                    },
                )
            }
        }
    }
}

/** Lee la respuesta hasta [LIMITE_RESPUESTA] bytes (la de la web pesa unos pocos KB). */
private fun leerAcotado(entrada: java.io.InputStream): String {
    val salida = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    var leidos = entrada.read(buffer)
    while (leidos >= 0 && salida.size() < LIMITE_RESPUESTA) {
        salida.write(buffer, 0, leidos)
        leidos = entrada.read(buffer)
    }
    return salida.toString(Charsets.UTF_8.name())
}

/** Parsea la respuesta JSON del endpoint de estimación (incluyendo `porPrenda` si viene presente). */
internal fun leerEstimacion(texto: String): EstimacionConsumo {
    val json = Json.parseToJsonElement(texto).jsonObject
    val lista = json["insumos"]?.jsonArray ?: throw IllegalArgumentException("Falta el campo insumos.")
    val insumos = lista.map { elemento ->
        val insumo = elemento.jsonObject
        InsumoEstimado(
            nombre = insumo.textoRequerido("nombre"),
            unidad = insumo.textoRequerido("unidad"),
            minimo = insumo.numeroRequerido("minimo"),
            maximo = insumo.numeroRequerido("maximo"),
            nivel = NivelStock.desdeCodigo(insumo["nivel"]?.jsonPrimitive?.contentOrNull),
            stockActual = insumo["stockActual"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.doubleOrNull,
        )
    }
    val porPrenda = leerDesglosePrendas(json["porPrenda"]?.takeIf { it !is JsonNull }?.jsonArray)
    return EstimacionConsumo(
        insumos = insumos,
        alerta = json["alerta"]?.jsonPrimitive?.booleanOrNull ?: false,
        sinTasas = json["sinTasas"]?.jsonPrimitive?.booleanOrNull ?: false,
        porPrenda = porPrenda,
    )
}

private fun leerDesglosePrendas(arreglo: JsonArray?): List<DesglosePrenda> {
    if (arreglo == null) return emptyList()
    return arreglo.map { elemento ->
        val item = elemento.jsonObject
        val insumosPrenda = item["insumos"]?.takeIf { it !is JsonNull }?.jsonArray?.map { ins ->
            val obj = ins.jsonObject
            ConsumoPrendaInsumo(
                nombre = obj.textoRequerido("nombre"),
                unidad = obj.textoRequerido("unidad"),
                estimado = obj.numeroRequerido("estimado"),
            )
        }.orEmpty()
        DesglosePrenda(
            tipoPrendaId = item["tipoPrendaId"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            nombre = item.textoRequerido("nombre"),
            pesoKg = item.numeroRequerido("pesoKg"),
            factor = item["factor"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.doubleOrNull ?: 1.0,
            insumos = insumosPrenda,
        )
    }
}

private fun JsonObject.textoRequerido(campo: String): String =
    this[campo]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull
        ?: throw IllegalArgumentException("Falta $campo.")

private fun JsonObject.numeroRequerido(campo: String): Double =
    this[campo]?.takeIf { it !is JsonNull }?.jsonPrimitive?.doubleOrNull
        ?: throw IllegalArgumentException("Número inválido en $campo.")
