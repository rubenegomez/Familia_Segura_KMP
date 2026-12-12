package com.familiasegura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.domain.model.AppPreferences
import com.familiasegura.ui.theme.LocalAccessibleMode
import com.familiasegura.ui.theme.familiaTextFieldColors

@Composable
fun SettingsScreen(
    state: AppUiState,
    onPreferencesChanged: (AppPreferences) -> Unit,
    onSaveEmergencyContact: (name: String, phone: String) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onTestHealth: () -> Unit,
    onFlushOutbox: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp
    var serverUrlDraft by remember(state.serverBaseUrl) { mutableStateOf(state.serverBaseUrl) }
    var emergencyNameDraft by remember(state.emergencyContact.name) {
        mutableStateOf(state.emergencyContact.name)
    }
    var emergencyPhoneDraft by remember(state.emergencyContact.phone) {
        mutableStateOf(state.emergencyContact.phone)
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Contacto de emergencia (SOS)", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Al activar SOS se abrirá WhatsApp directo a este número (o podrás llamarlo con un toque).",
                    style = MaterialTheme.typography.bodyMedium,
                )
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
                    onClick = { onSaveEmergencyContact(emergencyNameDraft, emergencyPhoneDraft) },
                    enabled = emergencyNameDraft.isNotBlank() && emergencyPhoneDraft.filter { it.isDigit() }.length >= 8,
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Text("Guardar contacto de emergencia")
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

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Servidor y sincronización", style = MaterialTheme.typography.titleLarge)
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
