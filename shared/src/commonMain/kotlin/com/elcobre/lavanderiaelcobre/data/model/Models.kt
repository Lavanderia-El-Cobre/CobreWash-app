package com.elcobre.lavanderiaelcobre.data.model

import kotlinx.serialization.Serializable

/**
 * Etapas del proceso productivo; el orden real lo define [TipoComanda.flujo], no la
 * declaración del enum. Recepción/Lavado/Secado/Planchado/Entrega son las mismas 5
 * etapas que usa la web (`lib/mock/comandas.ts`); Retiro, Recepción en planta y
 * Entrega a domicilio son propias del flujo a domicilio, que no existe en la web.
 */
enum class EtapaProceso(val displayName: String, val corto: String) {
    RETIRO("Retiro en domicilio", "Retiro"),
    RECEPCION("Recepción", "Recepción"),
    RECEPCION_PLANTA("Recepción en planta", "Recepción"),
    LAVADO("Lavado", "Lavado"),
    SECADO("Secado", "Secado"),
    PLANCHADO("Planchado", "Planchado"),
    ENTREGA("Entrega", "Entrega"),
    ENTREGA_DOMICILIO("Entrega a domicilio", "Entrega"),
}

/** Tipo de comanda: determina el flujo de etapas que sigue el pedido. */
enum class TipoComanda(val displayName: String, val corto: String) {
    EN_TIENDA("Retiro en tienda", "Tienda"),
    DOMICILIO("Envío a domicilio", "Domicilio");

    /** Secuencia ordenada de etapas que debe recorrer una comanda de este tipo. */
    val flujo: List<EtapaProceso>
        get() = when (this) {
            EN_TIENDA -> listOf(
                EtapaProceso.RECEPCION,
                EtapaProceso.LAVADO,
                EtapaProceso.SECADO,
                EtapaProceso.PLANCHADO,
                EtapaProceso.ENTREGA,
            )
            DOMICILIO -> listOf(
                EtapaProceso.RETIRO,
                EtapaProceso.RECEPCION_PLANTA,
                EtapaProceso.LAVADO,
                EtapaProceso.SECADO,
                EtapaProceso.PLANCHADO,
                EtapaProceso.ENTREGA_DOMICILIO,
            )
        }
}

/** Nivel de urgencia operativa usado para priorizar y destacar pedidos en planta. */
enum class Prioridad(val displayName: String) {
    ALTA("Alta"),
    MEDIA("Media"),
    BAJA("Baja"),
}

/** Categoría de incidencia que bloquea el avance de un [Pedido] hasta ser resuelta. */
enum class TipoAlerta(val displayName: String, val descripcionCorta: String) {
    RETRASO("Retraso", "El pedido va con demora respecto al plazo"),
    INCIDENCIA("Incidencia", "Problema con una prenda o el proceso"),
    INSUMO_CRITICO("Insumo crítico", "Falta de detergente, agua o consumible"),
}

/** Tipo de registro en la línea de tiempo auditable de un [Pedido]. */
enum class TipoEvento {
    CAMBIO_ETAPA,
    COMENTARIO,
    ALERTA,
    ALERTA_RESUELTA,
}

/**
 * Entrada inmutable del historial de un [Pedido]. Es `@Serializable` para persistir
 * la caché local de lectura y los cambios encolados sin conexión.
 */
@Serializable
data class EventoHistorial(
    val tipo: TipoEvento,
    val titulo: String,
    val detalle: String,
    val hora: String,
    val autor: String,
)

/**
 * Modelo de dominio del pedido, inmutable y sin dependencias de Compose: cada
 * transición devuelve una copia; [com.elcobre.lavanderiaelcobre.ui.CobreViewModel]
 * observa los cambios y guarda el estado. Historial con el evento más reciente primero.
 */
@Serializable
data class Pedido(
    val id: String,
    val comanda: String,
    val cliente: String,
    val tipo: TipoComanda,
    val tipoServicio: String,
    val prioridad: Prioridad,
    val piezas: Int,
    val plazoEntrega: String,
    val etapaActual: EtapaProceso,
    val alertaActiva: TipoAlerta? = null,
    val historial: List<EventoHistorial> = emptyList(),
    // Referencias para la mutación en Firebase:
    val etapaIdDb: String? = null,
    val ordenEtapaDb: Int? = null,
    val estadoComandaDb: String? = null,
    val datosComanda: List<String> = emptyList(),
    val prendas: List<String> = emptyList(),
    val etapasDetalle: List<String> = emptyList(),
) {
    /** `true` si existe una alerta sin resolver que impide avanzar de etapa. */
    val estaBloqueado: Boolean get() = alertaActiva != null
    val flujo: List<EtapaProceso> get() = tipo.flujo

    /** 0-based; usado también para armar textos "Etapa X de N" junto a [totalEtapas]. */
    val indiceEtapa: Int get() = flujo.indexOf(etapaActual).coerceAtLeast(0)
    val totalEtapas: Int get() = flujo.size
    val siguienteEtapa: EtapaProceso? get() = flujo.getOrNull(indiceEtapa + 1)

    /**
     * Indica si la comanda terminó su ciclo. Con respaldo de Firebase manda [estadoComandaDb];
     * en modo local se infiere por ausencia de [siguienteEtapa].
     */
    val esFinal: Boolean get() = if (estadoComandaDb != null) {
        estadoComandaDb in setOf("ENTREGADA", "ANULADA")
    } else siguienteEtapa == null

    /**
     * Indica si la etapa actual puede completarse. En modo Firebase exige además contar con
     * [etapaIdDb] y [ordenEtapaDb] para ejecutar la mutación remota con seguridad.
     */
    val puedeCompletar: Boolean get() = if (estadoComandaDb != null) {
        !esFinal && etapaIdDb != null && ordenEtapaDb != null
    } else siguienteEtapa != null

    /** Avanza a la etapa siguiente. Sin efecto si está bloqueado o ya es final. */
    fun avanzarEtapa(hora: String, autor: String, comentario: String?): Pedido {
        if (estaBloqueado) return this // no se avanza con alertas activas
        val siguiente = siguienteEtapa ?: return this
        return copy(
            etapaActual = siguiente,
            historial = listOf(
                EventoHistorial(
                    tipo = TipoEvento.CAMBIO_ETAPA,
                    titulo = "${etapaActual.displayName} → ${siguiente.displayName}",
                    detalle = comentario?.takeIf { it.isNotBlank() }
                        ?: "Avance de etapa registrado.",
                    hora = hora,
                    autor = autor,
                ),
            ) + historial,
        )
    }

    /** Devuelve una copia con un comentario antepuesto al historial (más reciente primero). */
    fun agregarComentario(texto: String, hora: String, autor: String): Pedido = copy(
        historial = listOf(
            EventoHistorial(TipoEvento.COMENTARIO, "Comentario", texto, hora, autor),
        ) + historial,
    )

    /** Activa una alerta bloqueante sobre el pedido y la registra al inicio del historial. */
    fun registrarAlerta(tipo: TipoAlerta, texto: String, hora: String, autor: String): Pedido = copy(
        alertaActiva = tipo,
        historial = listOf(
            EventoHistorial(
                tipo = TipoEvento.ALERTA,
                titulo = "ALERTA: ${tipo.displayName}",
                detalle = texto.takeIf { it.isNotBlank() } ?: tipo.descripcionCorta,
                hora = hora,
                autor = autor,
            ),
        ) + historial,
    )

    /** Limpia [alertaActiva] para desbloquear el flujo; sin efecto si no hay alerta activa. */
    fun resolverAlerta(hora: String, autor: String): Pedido {
        val tipo = alertaActiva ?: return this
        return copy(
            alertaActiva = null,
            historial = listOf(
                EventoHistorial(
                    tipo = TipoEvento.ALERTA_RESUELTA,
                    titulo = "Resuelto: ${tipo.displayName}",
                    detalle = "Incidencia solucionada. El proceso puede continuar.",
                    hora = hora,
                    autor = autor,
                ),
            ) + historial,
        )
    }
}

/** Operario autenticado. */
data class Operario(
    val nombre: String,
    val rol: String,
)

/** Administrador autenticado; gestiona la flota de reparto (RF-VE01 a RF-VE04). */
data class Administrador(
    val nombre: String,
    val rol: String = "Administrador",
)

/** Recepcionista autenticada: crea y gestiona comandas, clientes y cotizaciones. */
data class Recepcionista(
    val nombre: String,
    val rol: String = "Recepción",
)

/** Repartidor o conductor autenticado: opera las salidas de vehículos que tiene asignadas. */
data class Repartidor(
    val nombre: String,
    val rol: String = "Repartidor",
)

/**
 * Sesión activa: cada rol interno de la intranet tiene su propia barra de pestañas
 * (ver [com.elcobre.lavanderiaelcobre.ui.CobreApp]). El rol "cliente" no usa esta app.
 */
sealed interface Sesion {
    val nombre: String
    val rolVisible: String

    data class DeOperario(val operario: Operario) : Sesion {
        override val nombre get() = operario.nombre
        override val rolVisible get() = operario.rol
    }

    data class DeAdministrador(val administrador: Administrador) : Sesion {
        override val nombre get() = administrador.nombre
        override val rolVisible get() = administrador.rol
    }

    data class DeRecepcionista(val recepcionista: Recepcionista) : Sesion {
        override val nombre get() = recepcionista.nombre
        override val rolVisible get() = recepcionista.rol
    }

    data class DeRepartidor(val repartidor: Repartidor) : Sesion {
        override val nombre get() = repartidor.nombre
        override val rolVisible get() = repartidor.rol
    }
}

/** Comunicado de administración visible para su equipo destinatario. */
@Serializable
data class Aviso(
    val id: String,
    val titulo: String,
    val mensaje: String,
    val hora: String,
    val dirigidoA: String,
    val destacado: Boolean = false,
    val autor: String = "",
)

/** Insumo del catálogo de lavandería, reportable por el operario cuando escasea (RF-AN05 / RF-IN). */
enum class Insumo(val displayName: String, val unidad: String) {
    DETERGENTE("Detergente industrial", "L"),
    SUAVIZANTE("Suavizante", "L"),
    CLORO("Cloro / desinfectante", "L"),
    QUITAMANCHAS("Quitamanchas", "L"),
    BOLSAS("Bolsas de empaque", "un"),
    PERCHAS("Perchas", "un"),
}

/** Nivel de urgencia al reportar la escasez de un [Insumo] desde planta. */
enum class SeveridadStock(val displayName: String) {
    BAJO("Stock bajo"),
    AGOTADO("Agotado"),
}

/** Alerta de stock creada por el operario (RF-AN05), independiente de un pedido. */
data class AlertaStock(
    val id: String,
    val insumo: Insumo,
    val severidad: SeveridadStock,
    val nota: String,
    val hora: String,
    val autor: String,
)
