package com.familiasegura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.familiasegura.AppBuildConfig
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.domain.model.AppPreferences
import com.familiasegura.platform.pickDeviceContact
import com.familiasegura.ui.theme.LocalAccessibleMode
import com.familiasegura.ui.theme.familiaTextFieldColors

@Composable
fun SettingsScreen(
    state: AppUiState,
    onPreferencesChanged: (AppPreferences) -> Unit,
    onAddEmergencyContact: (name: String, phone: String) -> Unit,
    onRemoveEmergencyContact: (phoneDigits: String) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onTestHealth: () -> Unit,
    onFlushOutbox: () -> Unit,
    onDisableAdminMode: () -> Unit,
    onOpenTutorial: () -> Unit,
    onOpenAbout: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp
    var serverUrlDraft by remember(state.serverBaseUrl) { mutableStateOf(state.serverBaseUrl) }
    var emergencyNameDraft by remember { mutableStateOf("") }
    var emergencyPhoneDraft by remember { mutableStateOf("") }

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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Contactos de emergencia (${state.emergencyContacts.size})",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    "Podés elegir varios contactos de tu agenda para abrir directo su WhatsApp o llamarlos en un toque ante SOS.",
                    style = MaterialTheme.typography.bodyMedium,
                )

                OutlinedButton(
                    onClick = {
                        pickDeviceContact { picked ->
                            if (picked != null) {
                                if (picked.phone.filter { it.isDigit() }.length >= 8) {
                                    onAddEmergencyContact(picked.name, picked.phone)
                                } else {
                                    emergencyNameDraft = picked.name
                                    emergencyPhoneDraft = picked.phone
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Elegir de la agenda del celular")
                }

                if (state.emergencyContacts.isNotEmpty()) {
                    state.emergencyContacts.forEach { contact ->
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
                                    Text(contact.name, style = MaterialTheme.typography.titleMedium)
                                    Text(contact.phone, style = MaterialTheme.typography.bodyMedium)
                                }
                                TextButton(onClick = { onRemoveEmergencyContact(contact.phoneDigits()) }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Eliminar contacto",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Quitar", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = emergencyNameDraft,
                    onValueChange = { emergencyNameDraft = it },
                    label = { Text("Nombre del contacto") },
                    placeholder = { Text("Ej: Mamá / Esposa") },
                    colors = familiaTextFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = emergencyPhoneDraft,
                    onValueChange = { emergencyPhoneDraft = it },
                    label = { Text("Teléfono WhatsApp (con código de país)") },
                    placeholder = { Text("Ej: +54 9 351 1234567") },
                    colors = familiaTextFieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        onAddEmergencyContact(emergencyNameDraft, emergencyPhoneDraft)
                        emergencyNameDraft = ""
                        emergencyPhoneDraft = ""
                    },
                    enabled = emergencyNameDraft.isNotBlank() && emergencyPhoneDraft.filter { it.isDigit() }.length >= 8,
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Text("Agregar contacto de emergencia")
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Accesibilidad y alertas", style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Modo Accesible", style = MaterialTheme.typography.titleMedium)
                        Text("Texto y botones grandes", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = state.preferences.accessibleMode,
                        onCheckedChange = {
                            onPreferencesChanged(state.preferences.copy(accessibleMode = it))
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sonido de alertas", style = MaterialTheme.typography.titleMedium)
                        Text("Reproducir tono en avisos críticos", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = state.preferences.soundEnabled,
                        onCheckedChange = {
                            onPreferencesChanged(state.preferences.copy(soundEnabled = it))
                        },
                    )
                }
            }
        }

        if (AppBuildConfig.IS_BETA && state.isAdminMode) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Servidor y sincronización", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Modo administrador (solo Beta)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = serverUrlDraft,
                        onValueChange = { serverUrlDraft = it },
                        label = { Text("URL base API (/api/familia/)") },
                        colors = familiaTextFieldColors(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onSaveServerUrl(serverUrlDraft) }) {
                            Text("Guardar")
                        }
                        OutlinedButton(onClick = {
                            onSaveServerUrl(serverUrlDraft)
                            onTestHealth()
                        }) {
                            Text("Probar /health")
                        }
                    }
                    if (state.healthSummary != null) {
                        Text(state.healthSummary, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        "Eventos en cola offline: ${state.pendingOutboxCount}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(
                        onClick = onFlushOutbox,
                        modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                    ) {
                        Text("Sincronizar cola offline ahora")
                    }
                    TextButton(
                        onClick = onDisableAdminMode,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Desactivar modo administrador")
                    }
                }
            }
        } else if (state.pendingOutboxCount > 0) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Sincronización", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Eventos pendientes por enviar: ${state.pendingOutboxCount}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(
                        onClick = onFlushOutbox,
                        modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                    ) {
                        Text("Sincronizar pendientes ahora")
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Acerca de ${AppBuildConfig.APP_DISPLAY_NAME}", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Créditos, versión ${AppBuildConfig.VERSION_NAME}, privacidad y licencias",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onOpenTutorial,
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Text("Ver tutorial guiado")
                }
                OutlinedButton(
                    onClick = onOpenAbout,
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Icon(Icons.Default.Info, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ver Acerca de y créditos")
                }
            }
        }

        OutlinedButton(
            onClick = onLogout,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
        ) {
            Text("Cerrar sesión en este dispositivo")
        }
    }
}
