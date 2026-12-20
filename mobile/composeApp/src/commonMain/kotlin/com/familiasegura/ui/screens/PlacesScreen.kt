package com.familiasegura.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.familiasegura.data.remote.AddressSearchResult
import com.familiasegura.data.remote.GeocodingClient
import com.familiasegura.data.repo.AppUiState
import com.familiasegura.domain.model.GeoPoint
import com.familiasegura.domain.model.PlaceCategory
import com.familiasegura.domain.model.displayNameEs
import com.familiasegura.platform.MapPickerView
import com.familiasegura.platform.fetchCurrentLocation
import com.familiasegura.ui.theme.LocalAccessibleMode
import com.familiasegura.ui.theme.familiaTextFieldColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlacesScreen(
    state: AppUiState,
    onCreatePlace: (name: String, category: PlaceCategory, point: GeoPoint, radiusMeters: Int) -> Unit,
    onUpdatePlace: (placeId: String, name: String, category: PlaceCategory, point: GeoPoint, radiusMeters: Int) -> Unit,
    onDeletePlace: (placeId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp
    val scrollState = rememberScrollState()

    var editingPlaceId by remember { mutableStateOf<String?>(null) }
    var center by remember { mutableStateOf(GeoPoint(-34.603722, -58.381592)) }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(PlaceCategory.HOME) }
    var radiusMeters by remember { mutableStateOf(150) }
    var locating by remember { mutableStateOf(false) }
    var locationStatus by remember { mutableStateOf<String?>(null) }

    val geocodingClient = remember { GeocodingClient() }
    val searchScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<AddressSearchResult>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { geocodingClient.close() }
    }

    fun runAddressSearch() {
        if (searching || searchQuery.trim().length < 3) return
        searching = true
        searchError = null
        searchScope.launch {
            runCatching { geocodingClient.search(searchQuery) }
                .onSuccess { results ->
                    searching = false
                    searchResults = results
                    if (results.isEmpty()) {
                        searchError = "No se encontraron resultados para esa dirección"
                    }
                }
                .onFailure { err ->
                    searching = false
                    searchResults = emptyList()
                    searchError = err.message ?: "Error buscando dirección"
                }
        }
    }

    fun centerOnCurrentLocation(ignoreIfEditing: Boolean = false) {
        locating = true
        locationStatus = "Obteniendo tu ubicación GPS..."
        fetchCurrentLocation { point ->
            locating = false
            if (ignoreIfEditing && editingPlaceId != null) return@fetchCurrentLocation
            if (point != null) {
                center = point
                locationStatus = "Mapa centrado en tu ubicación actual"
            } else {
                locationStatus = "No se pudo obtener ubicación (revisá GPS y permisos)"
            }
        }
    }

    LaunchedEffect(Unit) {
        if (editingPlaceId == null) {
            centerOnCurrentLocation(ignoreIfEditing = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Lugares frecuentes (OpenFreeMap)", style = MaterialTheme.typography.titleLarge)

        if (editingPlaceId != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Editando lugar guardado",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            editingPlaceId = null
                            name = ""
                            category = PlaceCategory.HOME
                            radiusMeters = 150
                            locationStatus = null
                        },
                    ) {
                        Text("Cancelar")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Buscar dirección o lugar") },
                placeholder = { Text("Ej: Av. Corrientes 1234, Córdoba") },
                colors = familiaTextFieldColors(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runAddressSearch() }),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { runAddressSearch() },
                enabled = !searching && searchQuery.trim().length >= 3,
                modifier = Modifier.heightIn(min = btnHeight),
            ) {
                Icon(Icons.Default.Search, contentDescription = "Buscar")
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (searching) "..." else "Buscar")
            }
        }

        if (searchError != null) {
            Text(
                searchError!!,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (searchResults.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tocá un resultado para mover el pin:", style = MaterialTheme.typography.labelLarge)
                    searchResults.forEach { result ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    center = result.point
                                    searchResults = emptyList()
                                    searchError = null
                                    locationStatus = "Pin movido a: ${result.displayName.take(60)}"
                                },
                        ) {
                            Text(
                                text = result.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }
        }

        Text(
            "Tocá el mapa para ajustar el pin. Coordenadas: ${center.lat}, ${center.lng}",
            style = MaterialTheme.typography.bodyMedium,
        )

        Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
            MapPickerView(
                center = center,
                radiusMeters = radiusMeters,
                onCenterChanged = {
                    center = it
                    locationStatus = null
                },
                modifier = Modifier.matchParentSize(),
            )
            SmallFloatingActionButton(
                onClick = { if (!locating) centerOnCurrentLocation() },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Centrar en mi ubicación")
            }
        }

        OutlinedButton(
            onClick = { centerOnCurrentLocation() },
            enabled = !locating,
            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
        ) {
            Icon(Icons.Default.MyLocation, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (locating) "Buscando ubicación..." else "Centrar en mi ubicación")
        }

        if (locationStatus != null) {
            Text(
                locationStatus!!,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nombre del lugar (ej. Casa, Trabajo)") },
            colors = familiaTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("Categoría (toca para completar el nombre)", style = MaterialTheme.typography.titleMedium)
        val categoryPresets = PlaceCategory.entries.map { it to it.displayNameEs() }
        val autoLabels = setOf("Casa", "Trabajo", "Pariente", "Amigo")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categoryPresets.forEach { (cat, label) ->
                FilterChip(
                    selected = category == cat,
                    onClick = {
                        category = cat
                        if (cat == PlaceCategory.OTHER) {
                            if (name.trim() in autoLabels) name = ""
                        } else if (name.isBlank() || name.trim() in autoLabels) {
                            name = label
                        }
                    },
                    label = { Text(label) },
                )
            }
        }

        Text("Radio de geocerca", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(50, 75, 100, 150, 250, 500).forEach { r ->
                FilterChip(
                    selected = radiusMeters == r,
                    onClick = { radiusMeters = r },
                    label = { Text("$r m") },
                )
            }
        }
        if (radiusMeters < 100) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "En interiores el GPS puede oscilar 20–50 m. Si no registra la llegada automática, probá 100 o 150 m.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }

        Button(
            onClick = {
                val activeEditId = editingPlaceId
                if (activeEditId != null) {
                    onUpdatePlace(activeEditId, name, category, center, radiusMeters)
                    editingPlaceId = null
                } else {
                    onCreatePlace(name, category, center, radiusMeters)
                }
                name = ""
                radiusMeters = 150
                locationStatus = null
            },
            enabled = !state.isLoading && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
        ) {
            Text(if (editingPlaceId != null) "Guardar cambios" else "Guardar lugar frecuente")
        }

        if (state.places.isNotEmpty()) {
            Text("Guardados (${state.places.size})", style = MaterialTheme.typography.titleMedium)
            state.places.forEach { place ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (editingPlaceId == place.id) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(place.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${place.category.displayNameEs()} • Radio ${place.radiusMeters} m",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        IconButton(
                            onClick = {
                                editingPlaceId = place.id
                                name = place.name
                                category = place.category
                                center = place.location
                                radiusMeters = place.radiusMeters
                                locationStatus = "Editando: ${place.name}"
                                searchScope.launch {
                                    scrollState.animateScrollTo(0)
                                }
                            },
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Editar lugar")
                        }
                        IconButton(
                            onClick = {
                                if (editingPlaceId == place.id) {
                                    editingPlaceId = null
                                    name = ""
                                }
                                onDeletePlace(place.id)
                            },
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar lugar")
                        }
                    }
                }
            }
        }
    }
}
