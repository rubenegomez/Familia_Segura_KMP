package com.familiasegura.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.familiasegura.domain.model.MAX_ETA_MINUTES
import com.familiasegura.domain.model.MIN_ETA_MINUTES
import com.familiasegura.domain.model.computeEtaUntilClockTime
import com.familiasegura.domain.model.formatEtaChipLabel
import com.familiasegura.domain.model.formatEtaLabel
import com.familiasegura.platform.currentEpochSeconds
import com.familiasegura.ui.theme.familiaTextFieldColors
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private val ETA_COMPACT_PRESETS = listOf(15, 25, 45, 60)
private val ETA_QUICK_PRESETS = listOf(10, 15, 25, 45, 60, 90, 120)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EtaSelector(
    etaMinutes: Int,
    onEtaChanged: (Int) -> Unit,
    allowArrivalClock: Boolean,
    btnHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val safeEta = etaMinutes.coerceIn(MIN_ETA_MINUTES, MAX_ETA_MINUTES)
    var showCustomDialog by remember { mutableStateOf(false) }
    val isCustomSelected = safeEta !in ETA_COMPACT_PRESETS

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Tiempo estimado: ${formatEtaLabel(safeEta)}",
            style = MaterialTheme.typography.titleMedium,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ETA_COMPACT_PRESETS.forEach { preset ->
                FilterChip(
                    selected = safeEta == preset,
                    onClick = { onEtaChanged(preset) },
                    label = { Text(formatEtaChipLabel(preset)) },
                )
            }
            val customLabel = if (allowArrivalClock) {
                if (isCustomSelected) "${formatEtaChipLabel(safeEta)} · Reloj" else "Personalizar / Reloj"
            } else {
                if (isCustomSelected) formatEtaChipLabel(safeEta) else "Otro"
            }
            FilterChip(
                selected = isCustomSelected,
                onClick = { showCustomDialog = true },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                label = { Text(customLabel) },
            )
        }
    }

    if (showCustomDialog) {
        var draftEta by remember(showCustomDialog) { mutableStateOf(safeEta) }
        var hoursText by remember(showCustomDialog) { mutableStateOf((safeEta / 60).toString()) }
        var minutesText by remember(showCustomDialog) { mutableStateOf((safeEta % 60).toString()) }
        var useClockMode by remember(showCustomDialog) { mutableStateOf(false) }

        fun applyDraftEta(next: Int) {
            val clamped = next.coerceIn(MIN_ETA_MINUTES, MAX_ETA_MINUTES)
            draftEta = clamped
            hoursText = (clamped / 60).toString()
            minutesText = (clamped % 60).toString()
        }

        val nowMillis = remember(showCustomDialog) { currentEpochSeconds() * 1000L }
        val tz = remember { TimeZone.currentSystemDefault() }
        val initialDt = remember(nowMillis, safeEta) {
            Instant.fromEpochMilliseconds(nowMillis + safeEta * 60_000L).toLocalDateTime(tz)
        }
        val pickerState = rememberTimePickerState(
            initialHour = initialDt.hour,
            initialMinute = initialDt.minute,
            is24Hour = true,
        )
        val preview = computeEtaUntilClockTime(
            targetHour = pickerState.hour,
            targetMinute = pickerState.minute,
            nowEpochMillis = nowMillis,
            timeZone = tz,
        )

        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = {
                Text(
                    if (allowArrivalClock && useClockMode) "¿A qué hora estimás llegar?"
                    else "Personalizar tiempo estimado",
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (allowArrivalClock) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !useClockMode,
                                onClick = { useClockMode = false },
                                label = { Text("Duración") },
                            )
                            FilterChip(
                                selected = useClockMode,
                                onClick = { useClockMode = true },
                                label = { Text("Hora de llegada") },
                            )
                        }
                    }

                    if (allowArrivalClock && useClockMode) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TimePicker(state = pickerState)
                            Text(
                                text = "Duración estimada: ${formatEtaLabel(preview.clampedMinutes)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (preview.wasClamped) {
                                Text(
                                    text = if (preview.rawMinutes > MAX_ETA_MINUTES) {
                                        "Supera el máximo de 6 h; se ajustará a 6 h."
                                    } else {
                                        "El mínimo permitido es 5 min; se ajustará a 5 min."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Seleccionado: ${formatEtaLabel(draftEta)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ETA_QUICK_PRESETS.forEach { preset ->
                                FilterChip(
                                    selected = draftEta == preset,
                                    onClick = { applyDraftEta(preset) },
                                    label = { Text(formatEtaChipLabel(preset)) },
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(-15, -5, 5, 15).forEach { delta ->
                                OutlinedButton(
                                    onClick = { applyDraftEta(draftEta + delta) },
                                ) {
                                    Text(if (delta > 0) "+$delta m" else "$delta m")
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = hoursText,
                                onValueChange = { raw ->
                                    val filtered = raw.filter { it.isDigit() }.take(1)
                                    hoursText = filtered
                                    val h = (filtered.toIntOrNull() ?: 0).coerceIn(0, 6)
                                    val m = (minutesText.toIntOrNull() ?: 0).coerceIn(0, 59)
                                    if (h > 0 || m >= MIN_ETA_MINUTES) {
                                        draftEta = (h * 60 + m).coerceIn(MIN_ETA_MINUTES, MAX_ETA_MINUTES)
                                    }
                                },
                                label = { Text("Horas (0-6)") },
                                colors = familiaTextFieldColors(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = minutesText,
                                onValueChange = { raw ->
                                    val filtered = raw.filter { it.isDigit() }.take(2)
                                    minutesText = filtered
                                    val h = (hoursText.toIntOrNull() ?: 0).coerceIn(0, 6)
                                    val m = (filtered.toIntOrNull() ?: 0).coerceIn(0, 59)
                                    if (filtered.isNotEmpty() || h > 0) {
                                        draftEta = (h * 60 + m).coerceIn(MIN_ETA_MINUTES, MAX_ETA_MINUTES)
                                    }
                                },
                                label = { Text("Min (0-59)") },
                                colors = familiaTextFieldColors(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            text = "Rango permitido: 5 min a 6 h.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (allowArrivalClock && useClockMode) {
                            onEtaChanged(preview.clampedMinutes)
                        } else {
                            onEtaChanged(draftEta.coerceIn(MIN_ETA_MINUTES, MAX_ETA_MINUTES))
                        }
                        showCustomDialog = false
                    },
                ) {
                    Text(
                        if (allowArrivalClock && useClockMode) {
                            "Usar ${pickerState.hour.toString().padStart(2, '0')}:${pickerState.minute.toString().padStart(2, '0')}"
                        } else {
                            "Aplicar"
                        },
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text("Cancelar")
                }
            },
        )
    }
}
