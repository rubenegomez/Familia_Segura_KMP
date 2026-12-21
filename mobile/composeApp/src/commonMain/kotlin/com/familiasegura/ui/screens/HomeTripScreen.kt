package com.familiasegura.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.savedCircles.size > 1) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Círculo:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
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
                    accessible = accessible,
                    onStartTrip = onStartTrip,
                    onGoToPlaces = onGoToPlaces,
                )
            }

            else -> {
                TripSetupCard(
                    state = state,
                    btnHeight = btnHeight,
                    accessible = accessible,
                    onStartTrip = onStartTrip,
                    onGoToPlaces = onGoToPlaces,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Sin rastreo 24/7 · GPS solo en viaje o SOS",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (state.allCirclesTrips.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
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

@Composable
private fun TripSetupCard(
    state: AppUiState,
    btnHeight: androidx.compose.ui.unit.Dp,
    accessible: Boolean,
    onStartTrip: (originPlaceId: String?, destPlace: Place?, freeDestLabel: String?, etaMinutes: Int, recipients: List<String>) -> Unit,
    onGoToPlaces: () -> Unit,
) {
    val places = state.places
    var selectedOriginId by remember(places) { mutableStateOf<String?>(null) }
    var selectedDestId by remember(places) { mutableStateOf(places.firstOrNull()?.id) }
    var freeDestLabel by remember { mutableStateOf("") }
    var selectedEta by remember { mutableStateOf(25) }
    var showOriginDialog by remember { mutableStateOf(false) }
    var showRecipientsDialog by remember { mutableStateOf(false) }

    val otherMembers = remember(state.circle, state.session) {
        state.circle?.members?.filter { it.id != state.session?.memberId }.orEmpty()
    }
    var selectedRecipients by remember(otherMembers) {
        mutableStateOf(otherMembers.map { it.id }.toSet())
    }

    val rowMinHeight = if (accessible) 56.dp else 44.dp
    val originLabel = selectedOriginId?.let { id -> places.firstOrNull { it.id == id }?.name } ?: "Ubicación actual"
    val recipientsSummary = when {
        otherMembers.isEmpty() -> ""
        selectedRecipients.isEmpty() -> "Ninguno"
        selectedRecipients.size == otherMembers.size -> "Todos (${otherMembers.size})"
        selectedRecipients.size == 1 -> otherMembers.firstOrNull { it.id in selectedRecipients }?.displayName ?: "1 contacto"
        else -> "${selectedRecipients.size} de ${otherMembers.size}"
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Nuevo viaje", style = MaterialTheme.typography.titleLarge)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Destino", style = MaterialTheme.typography.titleMedium)
                    if (places.size > 2) {
                        Text(
                            text = "deslizá →",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedDestId == null,
                        onClick = { selectedDestId = null },
                        label = { Text("Sin destino (libre)") },
                    )
                    places.forEach { place ->
                        FilterChip(
                            selected = selectedDestId == place.id,
                            onClick = { selectedDestId = place.id },
                            label = { Text(place.name) },
                        )
                    }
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
                Text(
                    text = "Llegada manual: tocá \"Ya llegué bien\" al llegar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

            if (places.isNotEmpty() || otherMembers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (places.isNotEmpty()) {
                        CompactPickerRow(
                            label = "Origen",
                            value = originLabel,
                            minHeight = rowMinHeight,
                            onClick = { showOriginDialog = true },
                        )
                    }
                    if (otherMembers.isNotEmpty()) {
                        CompactPickerRow(
                            label = "Avisar a",
                            value = recipientsSummary,
                            minHeight = rowMinHeight,
                            onClick = { showRecipientsDialog = true },
                        )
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

    if (showOriginDialog) {
        AlertDialog(
            onDismissRequest = { showOriginDialog = false },
            title = { Text("Origen del viaje") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = rowMinHeight)
                            .clickable {
                                selectedOriginId = null
                                showOriginDialog = false
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedOriginId == null,
                            onClick = {
                                selectedOriginId = null
                                showOriginDialog = false
                            },
                        )
                        Text("Ubicación actual", modifier = Modifier.padding(start = 8.dp))
                    }
                    places.forEach { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = rowMinHeight)
                                .clickable {
                                    selectedOriginId = place.id
                                    showOriginDialog = false
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selectedOriginId == place.id,
                                onClick = {
                                    selectedOriginId = place.id
                                    showOriginDialog = false
                                },
                            )
                            Text(place.name, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOriginDialog = false }) {
                    Text("Cerrar")
                }
            },
        )
    }

    if (showRecipientsDialog) {
        AlertDialog(
            onDismissRequest = { showRecipientsDialog = false },
            title = { Text("Contactos a avisar") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (otherMembers.size > 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { selectedRecipients = otherMembers.map { it.id }.toSet() },
                            ) {
                                Text("Todos")
                            }
                            TextButton(
                                onClick = { selectedRecipients = emptySet() },
                            ) {
                                Text("Ninguno")
                            }
                        }
                    }
                    otherMembers.forEach { member ->
                        val checked = member.id in selectedRecipients
                        val channelTag = member.channels.joinToString(", ") { it.channelType }
                            .ifEmpty { member.platform }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = rowMinHeight)
                                .clickable {
                                    selectedRecipients = if (checked) {
                                        selectedRecipients - member.id
                                    } else {
                                        selectedRecipients + member.id
                                    }
                                },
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
            },
            confirmButton = {
                Button(onClick = { showRecipientsDialog = false }) {
                    Text("Listo")
                }
            },
        )
    }
}

@Composable
private fun CompactPickerRow(
    label: String,
    value: String,
    minHeight: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .heightIn(min = minHeight)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(start = 12.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
