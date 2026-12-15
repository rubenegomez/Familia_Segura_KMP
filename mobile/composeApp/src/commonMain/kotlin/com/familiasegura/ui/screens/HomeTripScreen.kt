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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.domain.model.Place
import com.familiasegura.domain.trip.SafetyState
import com.familiasegura.ui.theme.LocalAccessibleMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeTripScreen(
    state: AppUiState,
    onStartTrip: (originPlaceId: String?, destPlace: Place, etaMinutes: Int, recipients: List<String>) -> Unit,
    onMarkArrived: () -> Unit,
    onCancelTrip: () -> Unit,
    onShareTripWhatsApp: () -> Unit,
    onSwitchCircle: (circleId: String) -> Unit,
    onGoToPlaces: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.savedCircles.size > 1) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Círculo activo", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.savedCircles.forEach { account ->
                            val isActive = account.circleId == state.session?.circleId
                            FilterChip(
                                selected = isActive,
                                onClick = { if (!isActive) onSwitchCircle(account.circleId) },
                                label = { Text(account.circleName) },
                            )
                        }
                    }
                }
            }
        }

        when (val st = state.safetyState) {
            is SafetyState.TripActive,
            is SafetyState.TripOverdue,
            -> {
                val trip = if (st is SafetyState.TripActive) st.trip else (st as SafetyState.TripOverdue).trip
                val dwellSec = (st as? SafetyState.TripActive)?.dwellElapsedSec ?: 0L
                val sample = if (st is SafetyState.TripActive) st.lastSample else (st as SafetyState.TripOverdue).lastSample
                val battery = if (st is SafetyState.TripActive) st.lastBatteryPct else (st as SafetyState.TripOverdue).lastBatteryPct
                val isOverdue = st is SafetyState.TripOverdue

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isOverdue) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            if (isOverdue) "Tiempo estimado vencido" else "Viaje en curso",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text("Destino: ${trip.destLabel} (radio ${trip.radiusMeters} m)")
                        Text("Tiempo estimado: ${trip.etaMinutes} min")
                        Text("Permanencia en destino (dwell): $dwellSec / 150 s")
                        if (sample != null) {
                            Text("Última ubicación: ${sample.lat}, ${sample.lng}")
                        }
                        if (battery != null) {
                            Text("Batería reportada: $battery%")
                        }
                        if (state.pendingOutboxCount > 0) {
                            Text("Pendientes offline: ${state.pendingOutboxCount}")
                        }

                        Button(
                            onClick = onMarkArrived,
                            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                        ) {
                            Text("Ya llegué bien")
                        }
                        OutlinedButton(
                            onClick = onShareTripWhatsApp,
                            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                        ) {
                            Text("Compartir ubicación por WhatsApp")
                        }
                        OutlinedButton(
                            onClick = onCancelTrip,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                        ) {
                            Text("Cancelar viaje")
                        }
                    }
                }
            }

            is SafetyState.TripArrived -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("¡Llegaste bien!", style = MaterialTheme.typography.titleLarge)
                        Text("Destino: ${st.destLabel}. El rastreo GPS se detuvo automáticamente.")
                        OutlinedButton(
                            onClick = onShareTripWhatsApp,
                            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                        ) {
                            Text("Avisar también por WhatsApp")
                        }
                    }
                }
                TripSetupCard(
                    state = state,
                    btnHeight = btnHeight,
                    onStartTrip = onStartTrip,
                    onGoToPlaces = onGoToPlaces,
                )
            }

            else -> {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Privacidad activa", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Sin rastreo 24/7: el GPS solo enciende al iniciar un viaje o activar SOS.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                TripSetupCard(
                    state = state,
                    btnHeight = btnHeight,
                    onStartTrip = onStartTrip,
                    onGoToPlaces = onGoToPlaces,
                )
            }
        }

        if (state.allCirclesTrips.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Viajes activos en tus círculos", style = MaterialTheme.typography.titleMedium)
                    state.allCirclesTrips.forEach { item ->
                        val circlePrefix = if (state.savedCircles.size > 1) " (${item.circleName})" else ""
                        Text("• ${item.memberName}$circlePrefix → ${item.destLabel} (${item.status})")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TripSetupCard(
    state: AppUiState,
    btnHeight: androidx.compose.ui.unit.Dp,
    onStartTrip: (originPlaceId: String?, destPlace: Place, etaMinutes: Int, recipients: List<String>) -> Unit,
    onGoToPlaces: () -> Unit,
) {
    val places = state.places
    var selectedOriginId by remember(places) { mutableStateOf<String?>(null) }
    var selectedDestId by remember(places) { mutableStateOf(places.firstOrNull()?.id) }
    var selectedEta by remember { mutableStateOf(25) }

    val otherMembers = remember(state.circle, state.session) {
        state.circle?.members?.filter { it.id != state.session?.memberId }.orEmpty()
    }
    var selectedRecipients by remember(otherMembers) {
        mutableStateOf(otherMembers.map { it.id }.toSet())
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Configurar nuevo viaje", style = MaterialTheme.typography.titleLarge)

            if (places.isEmpty()) {
                Text(
                    "Agregá al menos un lugar frecuente (Casa, Trabajo, etc.) para elegir tu destino.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(
                    onClick = onGoToPlaces,
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Text("Ir a Lugares Frecuentes")
                }
            } else {
                Text("Origen (opcional)", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedOriginId == null,
                        onClick = { selectedOriginId = null },
                        label = { Text("Ubicación actual") },
                    )
                    places.forEach { place ->
                        FilterChip(
                            selected = selectedOriginId == place.id,
                            onClick = { selectedOriginId = place.id },
                            label = { Text(place.name) },
                        )
                    }
                }

                Text("Destino", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    places.forEach { place ->
                        FilterChip(
                            selected = selectedDestId == place.id,
                            onClick = { selectedDestId = place.id },
                            label = { Text(place.name) },
                        )
                    }
                }

                Text("Tiempo estimado (ETA)", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 25, 45, 60).forEach { mins ->
                        FilterChip(
                            selected = selectedEta == mins,
                            onClick = { selectedEta = mins },
                            label = { Text("$mins min") },
                        )
                    }
                }

                if (otherMembers.isNotEmpty()) {
                    Text("Contactos a avisar", style = MaterialTheme.typography.titleMedium)
                    otherMembers.forEach { member ->
                        val checked = member.id in selectedRecipients
                        val channelTag = member.channels.joinToString(", ") { it.channelType }
                            .ifEmpty { member.platform }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedRecipients = if (isChecked) {
                                        selectedRecipients + member.id
                                    } else {
                                        selectedRecipients - member.id
                                    }
                                },
                            )
                            Text("${member.displayName} ($channelTag)")
                        }
                    }
                }

                val destPlace = places.firstOrNull { it.id == selectedDestId }
                Button(
                    onClick = {
                        if (destPlace != null) {
                            onStartTrip(
                                selectedOriginId,
                                destPlace,
                                selectedEta,
                                selectedRecipients.toList(),
                            )
                        }
                    },
                    enabled = !state.isLoading && destPlace != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Text("Iniciar trayecto")
                }
            }
        }
    }
}
