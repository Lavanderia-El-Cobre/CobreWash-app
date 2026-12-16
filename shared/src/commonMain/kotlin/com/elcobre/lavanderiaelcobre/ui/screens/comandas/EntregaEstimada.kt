package com.elcobre.lavanderiaelcobre.ui.screens.comandas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.elcobre.lavanderiaelcobre.data.model.AtajosEntrega
import com.elcobre.lavanderiaelcobre.data.model.ComandaGestion
import com.elcobre.lavanderiaelcobre.data.model.combinarFechaHoraLocal
import com.elcobre.lavanderiaelcobre.data.model.describirEntrega
import com.elcobre.lavanderiaelcobre.data.model.entregaEnHorasMs
import com.elcobre.lavanderiaelcobre.data.model.fechaHoraCortaPlanta
import com.elcobre.lavanderiaelcobre.data.model.partesFechaHoraLocal
import com.elcobre.lavanderiaelcobre.data.model.validarEntregaEstimada
import com.elcobre.lavanderiaelcobre.ui.components.ButtonVariant
import com.elcobre.lavanderiaelcobre.ui.components.ChipTono
import com.elcobre.lavanderiaelcobre.ui.components.CobreButton
import com.elcobre.lavanderiaelcobre.ui.components.CobreIcons
import com.elcobre.lavanderiaelcobre.ui.components.GlassIconButton
import com.elcobre.lavanderiaelcobre.ui.components.GlassSheet
import com.elcobre.lavanderiaelcobre.ui.components.SectionLabel
import com.elcobre.lavanderiaelcobre.ui.components.SelectableChip
import com.elcobre.lavanderiaelcobre.ui.components.Tono
import com.elcobre.lavanderiaelcobre.ui.gestion.ComandasViewModel
import com.elcobre.lavanderiaelcobre.ui.theme.CobreShapes
import com.elcobre.lavanderiaelcobre.ui.theme.CobreTheme

/**
 * Campo opcional de entrega estimada: atajos rápidos (4/24/48/72 h) y selector de fecha y
 * hora personalizado con Material 3 (`DatePickerDialog` + `TimePicker`), igual que
 * `CampoEntregaEstimada` de la web. `null` deja la comanda sin estimación.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CampoEntregaEstimada(
    valorMs: Long?,
    onChange: (Long?) -> Unit,
    ahoraMs: Long,
    enabled: Boolean = true,
) {
    val colors = CobreTheme.colors
    val error = validarEntregaEstimada(valorMs, ahoraMs)
    val descripcion = if (error == null) describirEntrega(valorMs, ahoraMs) else null
    var eligiendoFecha by remember { mutableStateOf(false) }
    var fechaElegidaUtcMs by remember { mutableStateOf<Long?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Entrega estimada · opcional")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AtajosEntrega.forEach { atajo ->
                val seleccionado = atajo.horas == null && valorMs == null
                SelectableChip(
                    label = atajo.etiqueta,
                    seleccionado = seleccionado,
                    onClick = {
                        if (!enabled) return@SelectableChip
                        onChange(atajo.horas?.let { entregaEnHorasMs(it, ahoraMs) })
                    },
                )
            }
        }
        SelectorFechaHoraFila(
            valorMs = valorMs,
            error = error != null,
            enabled = enabled,
            onAbrir = { eligiendoFecha = true },
            onLimpiar = { onChange(null) },
        )
        Text(
            text = error ?: descripcion?.let { "Se mostrará al cliente: ${it.fecha} · ${it.relativo}" }
                ?: "Sin compromiso de entrega: el seguimiento mostrará «Sin registro».",
            style = MaterialTheme.typography.bodySmall,
            color = if (error != null) colors.dangerText else colors.textSecondary,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }

    if (eligiendoFecha) {
        val baseMs = valorMs ?: entregaEnHorasMs(24, ahoraMs)
        DialogoFechaEntrega(
            inicialUtcMs = partesFechaHoraLocal(baseMs).fechaUtcInicioDiaMs,
            onCancelar = { eligiendoFecha = false },
            onConfirmar = { utcMs ->
                eligiendoFecha = false
                fechaElegidaUtcMs = utcMs
            },
        )
    }
    fechaElegidaUtcMs?.let { diaUtcMs ->
        val partes = partesFechaHoraLocal(valorMs ?: entregaEnHorasMs(24, ahoraMs))
        DialogoHoraEntrega(
            horaInicial = partes.hora,
            minutoInicial = partes.minuto,
            onCancelar = { fechaElegidaUtcMs = null },
            onConfirmar = { hora, minuto ->
                fechaElegidaUtcMs = null
                onChange(combinarFechaHoraLocal(diaUtcMs, hora, minuto))
            },
        )
    }
}

@Composable
private fun SelectorFechaHoraFila(
    valorMs: Long?,
    error: Boolean,
    enabled: Boolean,
    onAbrir: () -> Unit,
    onLimpiar: () -> Unit,
) {
    val colors = CobreTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CobreShapes.md)
                .background(colors.surface)
                .border(1.dp, if (error) colors.danger else colors.fieldBorder, CobreShapes.md)
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Elegir fecha y hora") { onAbrir() }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(CobreIcons.Event, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
            Text(
                text = valorMs?.let(::fechaHoraCortaPlanta) ?: "Elegir fecha y hora",
                style = MaterialTheme.typography.bodyLarge,
                color = if (valorMs != null) colors.textPrimary else colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Icon(CobreIcons.ChevronRight, contentDescription = null, tint = colors.textSecondary)
        }
        if (valorMs != null) {
            GlassIconButton(
                icon = CobreIcons.Close,
                contentDescription = "Quitar entrega estimada",
                onClick = onLimpiar,
                size = 44.dp,
                enabled = enabled,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogoFechaEntrega(
    inicialUtcMs: Long,
    onCancelar: () -> Unit,
    onConfirmar: (Long) -> Unit,
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = inicialUtcMs)
    DatePickerDialog(
        onDismissRequest = onCancelar,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let(onConfirmar) },
                enabled = state.selectedDateMillis != null,
            ) { Text("Siguiente") }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar") } },
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogoHoraEntrega(
    horaInicial: Int,
    minutoInicial: Int,
    onCancelar: () -> Unit,
    onConfirmar: (Int, Int) -> Unit,
) {
    val colors = CobreTheme.colors
    val state = rememberTimePickerState(initialHour = horaInicial, initialMinute = minutoInicial, is24Hour = true)
    Dialog(onDismissRequest = onCancelar) {
        val forma = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .clip(forma)
                .background(colors.surface)
                .border(1.dp, colors.hairline, forma)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Hora de entrega",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.fillMaxWidth(),
            )
            TimePicker(state = state)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CobreButton(
                    text = "Cancelar",
                    onClick = onCancelar,
                    variant = ButtonVariant.Glass,
                    modifier = Modifier.weight(1f),
                )
                CobreButton(
                    text = "Confirmar",
                    onClick = { onConfirmar(state.hour, state.minute) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Chip compacto de entrega estimada para listas y detalle ("en 3 h", "atrasada 2 d"),
 * con tono de alerta si vence en menos de 3 horas o peligro si ya venció.
 */
@Composable
internal fun ChipEntregaEstimada(
    entregaMs: Long?,
    ahoraMs: Long,
    activa: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val descripcion = describirEntrega(entregaMs, ahoraMs) ?: return
    val tono = when {
        !activa -> Tono.NEUTRO
        descripcion.atrasada -> Tono.PELIGRO
        descripcion.proxima -> Tono.ALERTA
        else -> Tono.NEUTRO
    }
    ChipTono(
        texto = if (activa) descripcion.relativo else descripcion.fecha,
        tono = tono,
        icono = CobreIcons.Event,
        modifier = modifier,
    )
}

/** Hoja para fijar, cambiar o quitar la entrega estimada de una comanda activa. */
@Composable
internal fun EntregaEstimadaSheet(
    comanda: ComandaGestion,
    vm: ComandasViewModel,
    ahoraMs: Long,
    onCerrar: () -> Unit,
) {
    var valorMs by remember(comanda.id) { mutableStateOf(comanda.fechaEntregaEstimadaMs) }
    var error by remember(comanda.id) { mutableStateOf<String?>(null) }
    val sinCambios = valorMs == comanda.fechaEntregaEstimadaMs
    val invalido = validarEntregaEstimada(valorMs, ahoraMs) != null
    GlassSheet(
        onDismiss = { if (!vm.guardando) onCerrar() },
        title = "Entrega de ${comanda.numero}",
        subtitle = "Compromiso de entrega que verá el cliente en el seguimiento.",
    ) {
        CampoEntregaEstimada(
            valorMs = valorMs,
            onChange = {
                valorMs = it
                error = null
            },
            ahoraMs = ahoraMs,
            enabled = !vm.guardando,
        )
        error?.let {
            Text(
                it,
                color = CobreTheme.colors.dangerText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        CobreButton(
            text = if (valorMs != null) "Guardar entrega" else "Quitar estimación",
            onClick = {
                vm.fijarEntregaEstimada(comanda, valorMs) { problema ->
                    if (problema == null) {
                        onCerrar()
                    } else {
                        error = "$problema La comanda pudo cambiar de estado; actualiza e intenta de nuevo."
                    }
                }
            },
            icon = CobreIcons.Check,
            enabled = !vm.guardando && !sinCambios && !invalido,
            loading = vm.guardando,
            fillWidth = true,
        )
    }
}
