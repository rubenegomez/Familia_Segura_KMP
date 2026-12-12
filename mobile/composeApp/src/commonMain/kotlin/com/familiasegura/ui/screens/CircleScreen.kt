package com.familiasegura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.ui.theme.LocalAccessibleMode
import com.familiasegura.ui.theme.familiaTextFieldColors

@OptIn(ExperimentalLayoutApi::class)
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
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    var contactName by remember { mutableStateOf("") }
    var selectedChannel by remember { mutableStateOf("WEB_PUSH") }
    var copiedFeedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val circle = state.circle
        if (!state.emergencyContact.isConfigured) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Recordá configurar tu Contacto de emergencia (SOS) en Ajustes para abrir directo su WhatsApp o llamarlo en un toque.",
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }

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

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(code))
                            copiedFeedback = "Código $code copiado"
                        },
                        enabled = code != "------",
                    ) {
                        Text("Copiar código")
                    }
                    OutlinedButton(
                        onClick = {
                            val sender = state.session?.displayName ?: "Tu familiar"
                            onShareWhatsApp(
                                "Hola, soy $sender. Unite a nuestro círculo '${circle?.name ?: "Familia"}' en Familia Segura con el código: $code",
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
                if (copiedFeedback != null) {
                    Text(
                        copiedFeedback!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        if (!state.emergencyContact.isConfigured) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Recordá configurar tu Contacto de emergencia (SOS) en Ajustes para abrir directo su WhatsApp o llamarlo en un toque.",
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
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
                    val clickableUrl = link.webPushUrl ?: link.telegramUrl
                    val sender = state.session?.displayName ?: "Tu familiar"
                    val cName = state.circle?.name ?: state.session?.circleName ?: "Familia Segura"
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Enlace listo (${link.channelType})", style = MaterialTheme.typography.titleMedium)
                            if (clickableUrl != null) {
                                SelectionContainer {
                                    Text(clickableUrl, style = MaterialTheme.typography.bodyMedium)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { runCatching { uriHandler.openUri(clickableUrl) } },
                                    ) {
                                        Text(if (link.channelType == "TELEGRAM") "Abrir en Telegram" else "Abrir enlace")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(clickableUrl))
                                            copiedFeedback = "Enlace copiado al portapapeles"
                                        },
                                    ) {
                                        Text("Copiar enlace")
                                    }
                                }
                                Button(
                                    onClick = {
                                        onShareWhatsApp(
                                            "Hola, soy $sender ($cName). Activá los avisos de Familia Segura acá: $clickableUrl",
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                                ) {
                                    Text("Enviar invitación por WhatsApp")
                                }
                            } else {
                                Text(
                                    "Falta configurar el Bot de Telegram (TELEGRAM_BOT_USERNAME de @BotFather) en el servidor para generar el link directo https://t.me/TuBot?start=...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                SelectionContainer {
                                    Text("Token: ${link.linkToken}", style = MaterialTheme.typography.bodyMedium)
                                }
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(link.linkToken))
                                        copiedFeedback = "Token copiado"
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                                ) {
                                    Text("Copiar token")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!state.emergencyContact.isConfigured) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Recordá configurar tu Contacto de emergencia (SOS) en Ajustes para abrir directo su WhatsApp o llamarlo en un toque.",
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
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
