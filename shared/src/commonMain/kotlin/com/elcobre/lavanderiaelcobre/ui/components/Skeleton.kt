package com.elcobre.lavanderiaelcobre.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.elcobre.lavanderiaelcobre.ui.theme.CobreShapes
import com.elcobre.lavanderiaelcobre.ui.theme.CobreTheme

/**
 * Piezas de carga tipo "skeleton" (equivalentes a `components/intranet/Skeleton.tsx` de la web):
 * en la carga inicial de una lista vacía dibujan la silueta de las tarjetas que están por llegar
 * para que la vista no salte y la espera se perciba más corta. En refrescos silenciosos con
 * datos ya visibles no se muestran.
 */
@Composable
fun Hueso(modifier: Modifier = Modifier, shape: Shape = CobreShapes.md) {
    val colors = CobreTheme.colors
    val base = colors.surfaceMuted
    if (CobreTheme.reduceTransparency) {
        Box(modifier = modifier.clip(shape).background(base))
        return
    }
    val brillo = if (colors.isDark) colors.hairline.copy(alpha = 0.7f) else colors.surface.copy(alpha = 0.85f)
    val transicion = rememberInfiniteTransition(label = "skeleton")
    val desplazamiento by transicion.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer",
    )
    val brocha = Brush.linearGradient(
        colors = listOf(base, brillo, base),
        start = Offset(desplazamiento, 0f),
        end = Offset(desplazamiento + 320f, 120f),
    )
    Box(modifier = modifier.clip(shape).background(brocha))
}

/** Silueta de una tarjeta de gestión (título, chip lateral, métricas y barra opcional). */
@Composable
fun TarjetaHueso(modifier: Modifier = Modifier, conProgreso: Boolean = false) {
    ContentCard(modifier = modifier.clearAndSetSemantics {}) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Hueso(Modifier.fillMaxWidth(0.45f).height(16.dp))
                Hueso(Modifier.fillMaxWidth(0.72f).height(12.dp))
            }
            Hueso(Modifier.width(72.dp).height(24.dp), shape = CobreShapes.full)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Hueso(Modifier.width(64.dp).height(12.dp))
            Hueso(Modifier.width(84.dp).height(12.dp))
            Hueso(Modifier.width(76.dp).height(12.dp))
        }
        if (conProgreso) {
            Spacer(Modifier.height(12.dp))
            Hueso(Modifier.fillMaxWidth().height(6.dp), shape = CobreShapes.full)
        }
    }
}

/**
 * Pila de tarjetas skeleton con degradado progresivo de opacidad, pensada para la carga inicial
 * de listas vacías. Expone un único anuncio de accesibilidad ("Cargando…").
 */
@Composable
fun ListaTarjetasHueso(
    cantidad: Int = 4,
    conProgreso: Boolean = false,
    etiqueta: String = "Cargando…",
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().semantics { contentDescription = etiqueta },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(cantidad) { indice ->
            val opacidad = (1f - indice * 0.14f).coerceAtLeast(0.4f)
            TarjetaHueso(
                conProgreso = conProgreso,
                modifier = Modifier.fillMaxWidth().alpha(opacidad),
            )
        }
    }
}

/** Panel skeleton genérico para tableros o reportes (encabezado + bloque principal). */
@Composable
fun PanelHueso(modifier: Modifier = Modifier, etiqueta: String = "Cargando resumen…") {
    Column(
        modifier = modifier.fillMaxWidth().semantics { contentDescription = etiqueta },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            repeat(3) {
                ContentCard(modifier = Modifier.weight(1f).clearAndSetSemantics {}) {
                    Hueso(Modifier.width(44.dp).height(24.dp))
                    Spacer(Modifier.height(6.dp))
                    Hueso(Modifier.fillMaxWidth(0.8f).height(10.dp))
                }
            }
        }
        TarjetaHueso(conProgreso = true, modifier = Modifier.fillMaxWidth())
        TarjetaHueso(conProgreso = false, modifier = Modifier.fillMaxWidth().alpha(0.75f))
    }
}
