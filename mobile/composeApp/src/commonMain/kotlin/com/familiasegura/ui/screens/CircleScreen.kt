package com.familiasegura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.ui.theme.LocalAccessibleMode
import com.familiasegura.ui.theme.familiaTextFieldColors

@Composable
fun CircleScreen(
    state: AppUiState,
    onRotateCode: () -> Unit,
    onCreateExternalContact: (displayName: String, channelType: String) -> Unit,
    onShareWhatsApp: (String) -> Unit,
    onRefreshCircle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp

    var contactName by remember { mutableStateOf("") }
    var selectedChannel by remember { mutableStateOf("WEB_PUSH") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val circle = state.circle
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    circle?.name ?: state.session?.circleName ?: "Mi Círculo",
                    style = MaterialTheme.typography.titleLarge,
                )
                val code = circle?.inviteCode ?: "------"
                Text("Código de invitación: $code", style = MaterialTheme.typography.headlineMedium)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onShareWhatsApp(
                                "Unite a nuestro círculo '${circle?.name ?: "Familia"}' en Familia Segura con el código: $code",
                            )
                        },
                        enabled = code != "------",
                    ) {
                        Text("Compartir por WhatsApp")
                    }
                    if (state.session?.role == "ADMIN") {
                        OutlinedButton(onClick = onRotateCode, enabled = !state.isLoading) {
                            Text("Rotar código")
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Agregar contacto sin app", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Recibe avisos automáticos por Web Push (en Chrome/Safari) o Bot de Telegram.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = contactName,
                    onValueChange = { contactName = it },
                    label = { Text("Nombre del familiar (ej. Abuela)") },
                    colors = familiaTextFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedChannel == "WEB_PUSH",
                        onClick = { selectedChannel = "WEB_PUSH" },
                        label = { Text("Web Push") },
                    )
                    FilterChip(
                        selected = selectedChannel == "TELEGRAM",
                        onClick = { selectedChannel = "TELEGRAM" },
                        label = { Text("Telegram") },
                    )
                }
                Button(
                    onClick = {
                        onCreateExternalContact(contactName, selectedChannel)
                        contactName = ""
                    },
                    enabled = !state.isLoading && contactName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Text("Generar enlace de invitación")
                }

                val link = state.lastExternalLink
                if (link != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Enlace listo (${link.channelType})", style = MaterialTheme.typography.titleMedium)
                            val urlText = link.webPushUrl ?: link.telegramUrl ?: link.linkToken
                            Text(urlText, style = MaterialTheme.typography.bodyMedium)
                            Button(
                                onClick = {
                                    onShareWhatsApp(
                                        "Hola, activá los avisos de Familia Segura acá: $urlText",
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                            ) {
                                Text("Enviar invitación por WhatsApp")
                            }
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Miembros (${circle?.members?.size ?: 0})", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(onClick = onRefreshCircle) {
                        Text("Actualizar")
                    }
                }
                circle?.members.orEmpty().forEach { m ->
                    val channelsDesc = if (m.channels.isEmpty()) {
                        "Sin canal vinculado"
                    } else {
                        m.channels.joinToString { ch ->
                            val stateLabel = if (ch.linked && ch.enabled) "activo" else "pendiente"
                            "${ch.channelType} ($stateLabel)"
                        }
                    }
                    Text("• ${m.displayName} [${m.role}] — $channelsDesc")
                }
            }
        }
    }
}
