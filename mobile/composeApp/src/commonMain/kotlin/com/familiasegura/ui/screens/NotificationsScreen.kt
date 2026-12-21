package com.familiasegura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.platform.openLocationInMaps
import com.familiasegura.ui.theme.LocalAccessibleMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationsScreen(
    state: AppUiState,
    onRefresh: () -> Unit,
    onDismissAlert: (alertId: String) -> Unit,
    onClearAll: () -> Unit,
    onAckAlert: (alertId: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                "Notificaciones",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Actualizar")
            }
        }

        if (state.circleAlerts.isNotEmpty() || state.localNotices.isNotEmpty()) {
            OutlinedButton(
                onClick = onClearAll,
                modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Borrar notificaciones leídas")
            }
        }

        Text("Alertas del círculo", style = MaterialTheme.typography.titleMedium)

        if (state.circleAlerts.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Todavía no hay alertas registradas en este círculo. Aquí verás salidas, llegadas, ETA vencidos y SOS.",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            state.circleAlerts.forEach { alert ->
                val containerColor = when (alert.type) {
                    "SOS" -> MaterialTheme.colorScheme.errorContainer
                    "OVERDUE" -> MaterialTheme.colorScheme.tertiaryContainer
                    "ARRIVED" -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                val contentColor = when (alert.type) {
                    "SOS" -> MaterialTheme.colorScheme.onErrorContainer
                    "OVERDUE" -> MaterialTheme.colorScheme.onTertiaryContainer
                    "ARRIVED" -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = containerColor),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = alert.createdAt.take(16).replace("T", " "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor.copy(alpha = 0.78f),
                            )
                            IconButton(onClick = { onDismissAlert(alert.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Borrar alerta",
                                    tint = contentColor.copy(alpha = 0.78f),
                                )
                            }
                        }
                        Text(
                            text = alert.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor,
                        )
                        if (alert.batteryPct != null) {
                            Text(
                                text = "Batería reportada: ${alert.batteryPct}%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor.copy(alpha = 0.85f),
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val hasCoords = alert.lat != null && alert.lng != null
                            if (hasCoords) {
                                val openMaps: () -> Unit = {
                                    openLocationInMaps(alert.lat!!, alert.lng!!, alert.senderName)
                                }
                                if (alert.type == "SOS" || alert.type == "OVERDUE") {
                                    Button(onClick = openMaps) {
                                        Icon(Icons.Default.Directions, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Cómo llegar (Maps)")
                                    }
                                } else {
                                    OutlinedButton(onClick = openMaps) {
                                        Icon(Icons.Default.Directions, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Cómo llegar (Maps)")
                                    }
                                }
                            } else if (alert.mapUrl != null) {
                                OutlinedButton(
                                    onClick = { runCatching { uriHandler.openUri(alert.mapUrl) } },
                                ) {
                                    Icon(Icons.Default.Map, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ver en mapa")
                                }
                            }
                            if (alert.type == "SOS" && alert.triggeredByMemberId != state.session?.memberId) {
                                Button(
                                    onClick = { onAckAlert(alert.id) },
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ya vi la alerta")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.localNotices.isNotEmpty()) {
            HorizontalDivider()
            Text("Actividad de la app", style = MaterialTheme.typography.titleMedium)
            state.localNotices.forEach { notice ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(notice.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            notice.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Button(
            onClick = onBack,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Volver")
        }
    }
}
