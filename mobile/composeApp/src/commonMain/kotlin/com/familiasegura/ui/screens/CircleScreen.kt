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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.familiasegura.data.remote.MemberDto
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.domain.model.extractInviteCode
import com.familiasegura.platform.pickDeviceContact
import com.familiasegura.ui.theme.LocalAccessibleMode
import com.familiasegura.ui.theme.familiaTextFieldColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CircleScreen(
    state: AppUiState,
    onRotateCode: () -> Unit,
    onCreateExternalContact: (displayName: String, channelType: String) -> Unit,
    onRemoveMember: (memberId: String) -> Unit,
    onSwitchCircle: (circleId: String) -> Unit,
    onCreateAnotherCircle: (circleName: String, displayName: String) -> Unit,
    onJoinAnotherCircle: (inviteCode: String, displayName: String) -> Unit,
    onLeaveLocalCircle: (circleId: String) -> Unit,
    onShareWhatsApp: (phoneDigits: String?, message: String) -> Unit,
    onRefreshCircle: () -> Unit,
    pendingJoinCode: String? = null,
    onConsumePendingJoinCode: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    var contactName by remember { mutableStateOf("") }
    var selectedContactPhone by remember { mutableStateOf<String?>(null) }
    var selectedChannel by remember { mutableStateOf("WEB_PUSH") }
    var copiedFeedback by remember { mutableStateOf<String?>(null) }
    var memberPendingDelete by remember { mutableStateOf<MemberDto?>(null) }
    var circlePendingLeave by remember { mutableStateOf<com.familiasegura.domain.model.SavedCircleAccount?>(null) }
    var showAddCircleDialog by remember { mutableStateOf(false) }
    var dialogInitialModeCreate by remember { mutableStateOf(true) }
    var dialogInitialInviteCode by remember { mutableStateOf("") }

    LaunchedEffect(pendingJoinCode) {
        if (!pendingJoinCode.isNullOrBlank()) {
            dialogInitialModeCreate = false
            dialogInitialInviteCode = extractInviteCode(pendingJoinCode)
            showAddCircleDialog = true
            onConsumePendingJoinCode()
        }
    }

    if (circlePendingLeave != null) {
        val targetCircle = circlePendingLeave!!
        AlertDialog(
            onDismissRequest = { circlePendingLeave = null },
            title = { Text("Salir de este círculo en el dispositivo") },
            text = { Text("Se quitará ${targetCircle.circleName} de esta lista local. Tus otros círculos siguen activos.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        circlePendingLeave = null
                        onLeaveLocalCircle(targetCircle.circleId)
                    },
                ) {
                    Text("Quitar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { circlePendingLeave = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (showAddCircleDialog) {
        var createNewMode by remember { mutableStateOf(dialogInitialModeCreate) }
        var newCircleName by remember { mutableStateOf("") }
        var newInviteCode by remember { mutableStateOf(dialogInitialInviteCode) }
        var newDisplayName by remember { mutableStateOf(state.session?.displayName.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showAddCircleDialog = false },
            title = { Text("Agregar otro círculo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = createNewMode,
                            onClick = { createNewMode = true },
                            label = { Text("Crear") },
                        )
                        FilterChip(
                            selected = !createNewMode,
                            onClick = { createNewMode = false },
                            label = { Text("Unirme con código") },
                        )
                    }
                    if (createNewMode) {
                        OutlinedTextField(
                            value = newCircleName,
                            onValueChange = { newCircleName = it },
                            label = { Text("Nombre del nuevo círculo") },
                            placeholder = { Text("Ej: Trabajo / Amigos") },
                            colors = familiaTextFieldColors(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        OutlinedTextField(
                            value = newInviteCode,
                            onValueChange = { newInviteCode = extractInviteCode(it) },
                            label = { Text("Código de invitación (6 caracteres)") },
                            placeholder = { Text("Ej: A7K9M2 (o pegá el mensaje completo)") },
                            colors = familiaTextFieldColors(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextButton(
                            onClick = {
                                val clip = clipboard.getText()?.text.orEmpty()
                                if (clip.isNotBlank()) {
                                    newInviteCode = extractInviteCode(clip)
                                }
                            },
                        ) {
                            Text("Pegar código")
                        }
                    }
                    OutlinedTextField(
                        value = newDisplayName,
                        onValueChange = { newDisplayName = it },
                        label = { Text("Tu nombre en este círculo") },
                        colors = familiaTextFieldColors(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newDisplayName.isNotBlank() &&
                        (if (createNewMode) newCircleName.isNotBlank() else newInviteCode.trim().length == 6),
                    onClick = {
                        showAddCircleDialog = false
                        if (createNewMode) {
                            onCreateAnotherCircle(newCircleName, newDisplayName)
                        } else {
                            onJoinAnotherCircle(newInviteCode, newDisplayName)
                        }
                    },
                ) {
                    Text(if (createNewMode) "Crear círculo" else "Unirme")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCircleDialog = false }) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (memberPendingDelete != null) {
        val target = memberPendingDelete!!
        AlertDialog(
            onDismissRequest = { memberPendingDelete = null },
            title = { Text("Quitar del círculo") },
            text = { Text("¿Seguro que querés eliminar a ${target.displayName} de este círculo familiar?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        memberPendingDelete = null
                        onRemoveMember(target.id)
                    },
                ) {
                    Text("Quitar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { memberPendingDelete = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Mis círculos (${state.savedCircles.size})", style = MaterialTheme.typography.titleLarge)
                state.savedCircles.forEach { account ->
                    val isCurrent = account.circleId == state.session?.circleId
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(account.circleName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Tu nombre: ${account.displayName} · ${account.role}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isCurrent) {
                                    Text(
                                        "Activo",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                } else {
                                    TextButton(onClick = { onSwitchCircle(account.circleId) }) {
                                        Text("Activar")
                                    }
                                }
                                if (state.savedCircles.size > 1) {
                                    TextButton(onClick = { circlePendingLeave = account }) {
                                        Text("Quitar", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        dialogInitialModeCreate = true
                        dialogInitialInviteCode = ""
                        showAddCircleDialog = true
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Crear o unir otro círculo")
                }
            }
        }

        val circle = state.circle
        if (state.emergencyContacts.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Recordá configurar tus Contactos de emergencia (SOS) en Ajustes para abrir directo su WhatsApp o llamarlos en un toque.",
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
                SelectionContainer {
                    Text("Código de invitación: $code", style = MaterialTheme.typography.headlineMedium)
                }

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
                            val cName = circle?.name ?: "Familia"
                            onShareWhatsApp(
                                null,
                                "Hola, soy $sender. Unite a nuestro círculo '$cName' en Familia Segura.\n\nCódigo:\n`$code`\n\nO tocá este enlace:\nhttps://ellocodelpedal.duckdns.org/familia/unirse/$code",
                            )
                        },
                        enabled = code != "------",
                    ) {
                        Text("Compartir por WhatsApp")
                    }
                    OutlinedButton(
                        onClick = {
                            pickDeviceContact { picked ->
                                if (picked != null) {
                                    val sender = state.session?.displayName ?: "Tu familiar"
                                    val cName = circle?.name ?: "Familia"
                                    val digits = picked.phone.filter { it.isDigit() }.takeIf { it.length >= 8 }
                                    onShareWhatsApp(
                                        digits,
                                        "Hola ${picked.name}, soy $sender. Unite a nuestro círculo '$cName' en Familia Segura.\n\nCódigo:\n`$code`\n\nO tocá este enlace:\nhttps://ellocodelpedal.duckdns.org/familia/unirse/$code",
                                    )
                                }
                            }
                        },
                        enabled = code != "------",
                    ) {
                        Icon(Icons.Default.Contacts, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Invitar desde agenda")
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

        if (state.emergencyContacts.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Recordá configurar tus Contactos de emergencia (SOS) en Ajustes para abrir directo su WhatsApp o llamarlos en un toque.",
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
                OutlinedButton(
                    onClick = {
                        pickDeviceContact { picked ->
                            if (picked != null) {
                                contactName = picked.name
                                selectedContactPhone = picked.phone.filter { it.isDigit() }
                                    .takeIf { it.length >= 8 }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Elegir contacto de la agenda")
                }
                OutlinedTextField(
                    value = contactName,
                    onValueChange = { contactName = it },
                    label = { Text("Nombre del familiar (ej. Abuela)") },
                    colors = familiaTextFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (selectedContactPhone != null) {
                    Text(
                        "Teléfono elegido de agenda listo para enviar directo por WhatsApp",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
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
                                            selectedContactPhone,
                                            "Hola, soy $sender ($cName). Activá los avisos de Familia Segura acá: $clickableUrl",
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                                ) {
                                    Text(
                                        if (selectedContactPhone != null) "Enviar por WhatsApp al contacto"
                                        else "Enviar invitación por WhatsApp",
                                    )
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

        if (state.emergencyContacts.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Recordá configurar tus Contactos de emergencia (SOS) en Ajustes para abrir directo su WhatsApp o llamarlos en un toque.",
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
                    val canRemove = state.session?.role == "ADMIN" && m.id != state.session.memberId
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${m.displayName} [${m.role}]", style = MaterialTheme.typography.titleMedium)
                                Text(channelsDesc, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (canRemove) {
                                TextButton(
                                    onClick = { memberPendingDelete = m },
                                    enabled = !state.isLoading,
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Quitar miembro",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Quitar", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
