package com.elcobre.lavanderiaelcobre.data.model

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round

/**
 * Estimación de consumo de insumos de una comanda, calculada por la web
 * (`POST /api/ia/estimar-comanda`). La app no incluye el modelo de IA ni claves: envía
 * el servicio, el peso total y (cuando todas las prendas existen en catálogo) el reparto
 * por tipo de prenda (IA01). Solo informa; no impide guardar la comanda.
 */
enum class NivelStock(val etiqueta: String) {
    OK("Alcanza"),
    JUSTO("Justo, sin margen"),
    INSUFICIENTE("No alcanza"),
    ;

    companion object {
        fun desdeCodigo(codigo: String?): NivelStock = when (codigo) {
            "insuficiente" -> INSUFICIENTE
            "justo" -> JUSTO
            else -> OK
        }
    }
}

/** Parte del peso de la comanda atribuida a un tipo de prenda del catálogo (entrada para IA01). */
data class PesoPrendaInput(val tipoPrendaId: String, val pesoKg: Double)

/** Consumo estimado de un insumo atribuido a una prenda específica. */
data class ConsumoPrendaInsumo(
    val nombre: String,
    val unidad: String,
    val estimado: Double,
)

/** Desglose del consumo estimado para un tipo de prenda (IA01). */
data class DesglosePrenda(
    val tipoPrendaId: String?,
    val nombre: String,
    val pesoKg: Double,
    val factor: Double,
    val insumos: List<ConsumoPrendaInsumo>,
)

/** Rango estimado de consumo de un insumo específico y su disponibilidad frente al stock. */
data class InsumoEstimado(
    val nombre: String,
    val unidad: String,
    val minimo: Double,
    val maximo: Double,
    val nivel: NivelStock,
    /** Solo para administración, como en la web; `null` para recepción. */
    val stockActual: Double? = null,
)

/** Respuesta del cálculo de consumo esperado para el servicio y peso de una comanda. */
data class EstimacionConsumo(
    val insumos: List<InsumoEstimado>,
    val alerta: Boolean,
    /** El servicio aún no tiene tasas de consumo en el Módulo IA. */
    val sinTasas: Boolean,
    /** Desglose por tipo de prenda devuelto por IA01 (vacío si no se desglosó). */
    val porPrenda: List<DesglosePrenda> = emptyList(),
) {
    /** Insumos cuyo stock actual no cubre el consumo estimado de la comanda. */
    val faltantes: List<InsumoEstimado> get() = insumos.filter { it.nivel == NivelStock.INSUFICIENTE }
}

/** Estado del panel de estimación en el formulario de comanda. */
sealed interface EstadoEstimacion {
    data object SinPeso : EstadoEstimacion
    data object Cargando : EstadoEstimacion
    data class Lista(val estimacion: EstimacionConsumo) : EstadoEstimacion

    /** Sin conexión o falla del servidor: la comanda se puede guardar igual. */
    data object NoDisponible : EstadoEstimacion
}

private const val FACTOR_PRENDA_MIN = 0.1
private const val FACTOR_PRENDA_MAX = 5.0
private const val FACTOR_PRENDA_DEFECTO = 1.0

/** Factor válido en el rango `[0.1, 5.0]`, o `1.0` si viene ausente o fuera de rango. */
fun factorPrendaValido(factor: Double?): Double =
    if (factor != null && factor.isFinite() && factor in FACTOR_PRENDA_MIN..FACTOR_PRENDA_MAX) {
        factor
    } else {
        FACTOR_PRENDA_DEFECTO
    }

/** Explicación corta del factor para la interfaz: "30 % más que el promedio" (espejo de `lib/ia/prendas.ts`). */
fun describirFactor(factor: Double): String {
    val diferencia = floor((factorPrendaValido(factor) - 1.0) * 100.0 + 0.5).toInt()
    if (diferencia == 0) return "Consumo promedio"
    return "${abs(diferencia)} % ${if (diferencia > 0) "más" else "menos"} que el promedio"
}

/** Cantidad con coma decimal y la precisión de la web (2, 1 o 0 decimales según su tamaño). */
@Suppress("MagicNumber")
fun formatearCantidad(valor: Double): String {
    val decimales = when {
        abs(valor) < 10 -> 2
        abs(valor) < 100 -> 1
        else -> 0
    }
    var factor = 1.0
    repeat(decimales) { factor *= 10 }
    val redondeado = round(valor * factor) / factor
    val entero = redondeado.toLong()
    val parteEntera = abs(entero).toString().reversed().chunked(3).joinToString(".").reversed()
    val signo = if (redondeado < 0) "-" else ""
    val fraccion = ((abs(redondeado) - abs(entero)) * factor).let { round(it).toLong() }
    if (decimales == 0 || fraccion == 0L) return "$signo$parteEntera"
    val texto = fraccion.toString().padStart(decimales, '0').trimEnd('0')
    return "$signo$parteEntera,$texto"
}

/** Muestra cantidades pequeñas en su subunidad (0,18 L → "180 ml"), como `formatoCantidad` de la web. */
@Suppress("MagicNumber")
fun cantidadLegible(valor: Double, unidad: String): String {
    val sub = when (unidad) {
        "L" -> "ml"
        "kg" -> "g"
        else -> null
    }
    val usarSub = sub != null && valor < 1.0
    val escalado = if (usarSub) valor * 1000.0 else valor
    return "${formatearCantidad(escalado)} ${if (usarSub) sub else unidad}"
}

/** Rango en una misma unidad legible, como la web: "150 a 180 ml" o "2,1 a 2,6 L". */
@Suppress("MagicNumber")
fun rangoConsumo(minimo: Double, maximo: Double, unidad: String): String {
    val sub = when (unidad) {
        "L" -> "ml"
        "kg" -> "g"
        else -> null
    }
    val factor = if (sub != null && maximo < 1) 1000.0 else 1.0
    return "${formatearCantidad(minimo * factor)} a ${formatearCantidad(maximo * factor)} ${if (factor == 1000.0) sub else unidad}"
}

/**
 * Reparte el peso total del formulario entre las prendas seleccionadas para enviarlo a
 * `/api/ia/estimar-comanda` (IA01). Si no hay prendas o alguna todavía no existe en el
 * catálogo (no tiene UUID), devuelve lista vacía para que el servidor estime por servicio
 * sin rechazar la suma incompleta con HTTP 400.
 */
fun pesosPorPrenda(
    lineas: List<LineaFormulario>,
    pesoTexto: String,
    catalogoPrendas: List<TipoPrendaCatalogo>,
): List<PesoPrendaInput> {
    val kg = Cobro.leerPesoKg(pesoTexto) ?: return emptyList()
    val conPrenda = lineas.filter { it.prenda.isNotBlank() }
    val ids = catalogoPrendas.associate { Validaciones.normalizarCatalogo(it.nombre) to it.id }
    val resueltos = conPrenda.mapNotNull { ids[Validaciones.normalizarCatalogo(it.prenda)] }
    if (conPrenda.isEmpty() || resueltos.size != conPrenda.size) return emptyList()
    val pesos = Cobro.repartirPeso(kg, conPrenda.map { it.cantidad })
    return resueltos.mapIndexed { i, id -> PesoPrendaInput(tipoPrendaId = id, pesoKg = pesos[i]) }
}
