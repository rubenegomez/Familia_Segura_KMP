package com.familiasegura.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.familiasegura.domain.model.AppPreferences
import com.familiasegura.domain.model.GeoPoint
import com.familiasegura.domain.trip.SafetyEvent
import com.familiasegura.domain.trip.SafetyState
import com.familiasegura.domain.trip.TripStateMachine
import com.familiasegura.platform.MapPickerView
import com.familiasegura.platform.currentEpochSeconds
import com.familiasegura.ui.theme.FamiliaSeguraTheme
import kotlinx.coroutines.delay

private enum class MainTab(val label: String) {
    HOME("Inicio"),
    PLACES("Lugares"),
    CIRCLE("Círculo"),
    SETTINGS("Ajustes"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    var preferences by remember { mutableStateOf(AppPreferences()) }
    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    val stateMachine = remember { TripStateMachine() }
    var safetyState by remember { mutableStateOf(stateMachine.state) }

    LaunchedEffect(safetyState) {
        if (safetyState is SafetyState.SosCountdown) {
            delay(1000L)
            safetyState = stateMachine.dispatch(SafetyEvent.SosCountdownTick(currentEpochSeconds()))
        }
    }

    FamiliaSeguraTheme(accessibleMode = preferences.accessibleMode) {
        val buttonMinHeight = if (preferences.accessibleMode) 64.dp else 48.dp

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Familia Segura") },
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == MainTab.HOME,
                        onClick = { selectedTab = MainTab.HOME },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                        label = { Text(MainTab.HOME.label) },
                    )
                    NavigationBarItem(
                        selected = selectedTab == MainTab.PLACES,
                        onClick = { selectedTab = MainTab.PLACES },
                        icon = { Icon(Icons.Default.Place, contentDescription = null) },
                        label = { Text(MainTab.PLACES.label) },
                    )
                    NavigationBarItem(
                        selected = selectedTab == MainTab.CIRCLE,
                        onClick = { selectedTab = MainTab.CIRCLE },
                        icon = { Icon(Icons.Default.Group, contentDescription = null) },
                        label = { Text(MainTab.CIRCLE.label) },
                    )
                    NavigationBarItem(
                        selected = selectedTab == MainTab.SETTINGS,
                        onClick = { selectedTab = MainTab.SETTINGS },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text(MainTab.SETTINGS.label) },
                    )
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SosBanner(
                    safetyState = safetyState,
                    minHeightDp = buttonMinHeight.value,
                    onStartSos = {
                        safetyState = stateMachine.dispatch(SafetyEvent.StartSosCountdown())
                    },
                    onCancelCountdown = {
                        safetyState = stateMachine.dispatch(SafetyEvent.CancelSosCountdown)
                    },
                    onCancelActiveSos = {
                        safetyState = stateMachine.dispatch(SafetyEvent.CancelActiveSos)
                    },
                )

                when (selectedTab) {
                    MainTab.HOME -> HomeOverview(safetyState = safetyState)
                    MainTab.PLACES -> PlacesOverview()
                    MainTab.CIRCLE -> CircleOverview()
                    MainTab.SETTINGS -> SettingsOverview(
                        preferences = preferences,
                        onPreferencesChanged = { preferences = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun SosBanner(
    safetyState: SafetyState,
    minHeightDp: Float,
    onStartSos: () -> Unit,
    onCancelCountdown: () -> Unit,
    onCancelActiveSos: () -> Unit,
) {
    when (safetyState) {
        is SafetyState.SosCountdown -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enviando SOS en ${safetyState.remainingSec} s...",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    OutlinedButton(
                        onClick = onCancelCountdown,
                        modifier = Modifier.fillMaxWidth().height(minHeightDp.dp),
                    ) {
                        Text("CANCELAR SOS")
                    }
                }
            }
        }

        is SafetyState.SosActive -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "SOS ACTIVO — Ubicación en vivo compartida",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onError,
                    )
                    OutlinedButton(
                        onClick = onCancelActiveSos,
                        modifier = Modifier.fillMaxWidth().height(minHeightDp.dp),
                    ) {
                        Text("Finalizar SOS", color = MaterialTheme.colorScheme.onError)
                    }
                }
            }
        }

        else -> {
            Button(
                onClick = onStartSos,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(minHeightDp.dp),
            ) {
                Icon(Icons.Default.Warning, contentDescription = null)
                Spacer(modifier = Modifier.padding(4.dp))
                Text("BOTÓN SOS (cuenta regresiva 5s)")
            }
        }
    }
}

@Composable
private fun HomeOverview(safetyState: SafetyState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Estado de privacidad", style = MaterialTheme.typography.titleLarge)
            val trackingText = if (safetyState.shouldTrackLocation) {
                "Ubicación activa (viaje o SOS en curso)"
            } else {
                "Sin rastreo continuo (GPS detenido)"
            }
            Text(trackingText, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PlacesOverview() {
    var center by remember { mutableStateOf(GeoPoint(-34.6037, -58.3816)) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Lugares frecuentes (OpenFreeMap)", style = MaterialTheme.typography.titleLarge)
        MapPickerView(
            center = center,
            radiusMeters = 150,
            onCenterChanged = { center = it },
            modifier = Modifier.fillMaxWidth().height(260.dp),
        )
    }
}

@Composable
private fun CircleOverview() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Círculo Familiar", style = MaterialTheme.typography.titleLarge)
            Text(
                "Creá un círculo o unite con un código de 6 caracteres. Contactos sin app podrán vincularse vía Web Push o Telegram.",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun SettingsOverview(
    preferences: AppPreferences,
    onPreferencesChanged: (AppPreferences) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Preferencias", style = MaterialTheme.typography.titleLarge)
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
                    checked = preferences.accessibleMode,
                    onCheckedChange = { onPreferencesChanged(preferences.copy(accessibleMode = it)) },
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
                    checked = preferences.soundEnabled,
                    onCheckedChange = { onPreferencesChanged(preferences.copy(soundEnabled = it)) },
                )
            }
        }
    }
}
