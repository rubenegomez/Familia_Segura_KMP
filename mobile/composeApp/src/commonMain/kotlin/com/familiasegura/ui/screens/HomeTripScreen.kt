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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.domain.model.GeoPoint
import com.familiasegura.domain.model.Place
import com.familiasegura.domain.model.PlaceCategory
import com.familiasegura.domain.model.formatEtaLabel
import com.familiasegura.domain.trip.SafetyState
import com.familiasegura.platform.fetchCurrentLocation
import com.familiasegura.ui.components.EtaSelector
import com.familiasegura.ui.theme.LocalAccessibleMode
import com.familiasegura.ui.theme.familiaTextFieldColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeTripScreen(
    state: AppUiState,
    onStartTrip: (originPlaceId: String?, destPlace: Place?, freeDestLabel: String?, etaMinutes: Int, recipients: List<String>) -> Unit,
    onSaveArrivedPlace: (name: String, category: PlaceCategory, point: GeoPoint, radiusMeters: Int) -> Unit,
    onMarkArrived: () -> Unit,
    onCancelTrip: () -> Unit,
    onShareTripWhatsApp: () -> Unit,
    onSwitchCircle: (circleId: String) -> Unit,
    onGoToPlaces: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp
    var showSaveArrivedDialog by remember { mutableStateOf(false) }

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
                        if (trip.isOpenDestination) {
                            Text("Destino: ${trip.destLabel} (llegada manual)")
                            Text(
                                "Modo libre: tocá \"Ya llegué bien\" cuando llegues.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        } else {
                            Text("Destino: ${trip.destLabel} (radio ${trip.radiusMeters} m)")
                            Text("Permanencia en destino (dwell): $dwellSec / 150 s")
                        }
                        Text("Tiempo estimado: ${formatEtaLabel(trip.etaMinutes)}")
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
                        Text(
                            if (st.wasOpenDestination && st.destLabel == "Destino libre") {
                                "El rastreo GPS se detuvo automáticamente."
                            } else {
                                "Destino: ${st.destLabel}. El rastreo GPS se detuvo automáticamente."
                            },
                        )
                        if (st.wasOpenDestination) {
                            Button(
                                onClick = { showSaveArrivedDialog = true },
                                modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                            ) {
                                Icon(Icons.Default.BookmarkAdd, contentDescription = null)
                                Text("  Guardar este lugar")
                            }
                        }
                        OutlinedButton(
                            onClick = onShareTripWhatsApp,
                            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                        ) {
                            Text("Avisar también por WhatsApp")
                        }
                    }
                }
                if (showSaveArrivedDialog && st.wasOpenDestination) {
                    SaveArrivedPlaceDialog(
                        initialLabel = st.destLabel.takeUnless { it == "Destino libre" }.orEmpty(),
                        initialPoint = st.arrivedPoint,
                        btnHeight = btnHeight,
                        onSave = { name, category, point, radius ->
                            onSaveArrivedPlace(name, category, point, radius)
                            showSaveArrivedDialog = false
                        },
                        onDismiss = { showSaveArrivedDialog = false },
                    )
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
                        val statusLabel = when (item.status) {
                            "ACTIVE" -> "En viaje"
                            "OVERDUE" -> "ETA vencido"
                            "SOS" -> "SOS"
                            "ARRIVED" -> "Llegó"
                            "CANCELLED" -> "Cancelado"
                            else -> item.status
                        }
                        Text("• ${item.memberName}$circlePrefix → ${item.destLabel} ($statusLabel)")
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
    onStartTrip: (originPlaceId: String?, destPlace: Place?, freeDestLabel: String?, etaMinutes: Int, recipients: List<String>) -> Unit,
    onGoToPlaces: () -> Unit,
) {
    val places = state.places
    var selectedOriginId by remember(places) { mutableStateOf<String?>(null) }
    var selectedDestId by remember(places) { mutableStateOf(places.firstOrNull()?.id) }
    var freeDestLabel by remember { mutableStateOf("") }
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

            if (places.isNotEmpty()) {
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
            }

            Text("Destino", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedDestId == null,
                    onClick = { selectedDestId = null },
                    label = { Text("Sin destino (aviso manual)") },
                )
                places.forEach { place ->
                    FilterChip(
                        selected = selectedDestId == place.id,
                        onClick = { selectedDestId = place.id },
                        label = { Text(place.name) },
                    )
                }
            }

            if (selectedDestId == null) {
                OutlinedTextField(
                    value = freeDestLabel,
                    onValueChange = { freeDestLabel = it },
                    label = { Text("¿A dónde vas? (opcional)") },
                    placeholder = { Text("Ej: Paseo, Médico, Centro") },
                    colors = familiaTextFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Sin destino fijo no hay llegada automática por geocerca: tocá \"Ya llegué bien\" al llegar y podrás guardar el lugar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (places.isEmpty()) {
                OutlinedButton(
                    onClick = onGoToPlaces,
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Text("Agregar lugares frecuentes")
                }
            }

            EtaSelector(
                etaMinutes = selectedEta,
                onEtaChanged = { selectedEta = it },
                allowArrivalClock = true,
                btnHeight = btnHeight,
            )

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

            val destPlace = selectedDestId?.let { id -> places.firstOrNull { it.id == id } }
            Button(
                onClick = {
                    onStartTrip(
                        selectedOriginId,
                        destPlace,
                        if (destPlace == null) freeDestLabel else null,
                        selectedEta,
                        selectedRecipients.toList(),
                    )
                },
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
            ) {
                Text(if (destPlace == null) "Iniciar viaje libre" else "Iniciar trayecto")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaveArrivedPlaceDialog(
    initialLabel: String,
    initialPoint: GeoPoint?,
    btnHeight: androidx.compose.ui.unit.Dp,
    onSave: (name: String, category: PlaceCategory, point: GeoPoint, radiusMeters: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var placeName by remember { mutableStateOf(initialLabel) }
    var category by remember { mutableStateOf(PlaceCategory.OTHER) }
    var radiusMeters by remember { mutableStateOf(150) }
    var point by remember { mutableStateOf(initialPoint) }
    var locating by remember { mutableStateOf(false) }
    var status by remember {
        mutableStateOf(
            if (initialPoint != null) "Usando tu ubicación de llegada."
            else "Obteniendo tu ubicación GPS...",
        )
    }

    fun refreshLocation() {
        locating = true
        status = "Obteniendo tu ubicación GPS..."
        fetchCurrentLocation { fetched ->
            locating = false
            if (fetched != null) {
                point = fetched
                status = "GPS listo: ${fetched.lat}, ${fetched.lng}"
            } else {
                status = "No se pudo obtener ubicación (revisá GPS y permisos)."
            }
        }
    }

    LaunchedEffect(Unit) {
        if (point == null) {
            refreshLocation()
        }
    }

    val categoryPresets = listOf(
        PlaceCategory.HOME to "Casa",
        PlaceCategory.WORK to "Trabajo",
        PlaceCategory.RELATIVE to "Pariente",
        PlaceCategory.FRIEND to "Amigo",
        PlaceCategory.OTHER to "Otro",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Guardar lugar de llegada") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = placeName,
                    onValueChange = { placeName = it },
                    label = { Text("Nombre del lugar") },
                    placeholder = { Text("Ej: Casa de Luis, Clínica") },
                    colors = familiaTextFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Categoría", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categoryPresets.forEach { (cat, label) ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(label) },
                        )
                    }
                }
                Text("Radio de geocerca", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(50, 75, 100, 150, 250, 500).forEach { r ->
                        FilterChip(
                            selected = radiusMeters == r,
                            onClick = { radiusMeters = r },
                            label = { Text("$r m") },
                        )
                    }
                }
                if (radiusMeters < 100) {
                    Text(
                        text = "En interiores el GPS puede oscilar 20–50 m; si no detecta llegada automática, probá 100 o 150 m.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { refreshLocation() },
                    enabled = !locating,
                    modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = null)
                    Text(if (locating) "  Actualizando GPS..." else "  Actualizar GPS")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targetPoint = point
                    if (targetPoint != null && placeName.isNotBlank()) {
                        onSave(placeName, category, targetPoint, radiusMeters)
                    }
                },
                enabled = !locating && point != null && placeName.isNotBlank(),
            ) {
                Text("Guardar lugar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}
