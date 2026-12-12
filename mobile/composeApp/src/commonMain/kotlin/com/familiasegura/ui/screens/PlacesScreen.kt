package com.familiasegura.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.familiasegura.domain.model.GeoPoint
import com.familiasegura.domain.model.PlaceCategory
import com.familiasegura.platform.MapPickerView
import com.familiasegura.ui.theme.LocalAccessibleMode
import com.familiasegura.ui.theme.familiaTextFieldColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlacesScreen(
    state: AppUiState,
    onCreatePlace: (name: String, category: PlaceCategory, point: GeoPoint, radiusMeters: Int) -> Unit,
    onDeletePlace: (placeId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessible = LocalAccessibleMode.current
    val btnHeight = if (accessible) 64.dp else 48.dp

    var center by remember { mutableStateOf(GeoPoint(-34.603722, -58.381592)) }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(PlaceCategory.HOME) }
    var radiusMeters by remember { mutableStateOf(150) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Lugares frecuentes (OpenFreeMap)", style = MaterialTheme.typography.titleLarge)
        Text(
            "Tocá el mapa para mover el pin. Coordenadas: ${center.lat}, ${center.lng}",
            style = MaterialTheme.typography.bodyMedium,
        )

        MapPickerView(
            center = center,
            radiusMeters = radiusMeters,
            onCenterChanged = { center = it },
            modifier = Modifier.fillMaxWidth().height(250.dp),
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nombre del lugar (ej. Casa, Trabajo)") },
            colors = familiaTextFieldColors(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("Categoría", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                PlaceCategory.HOME to "Casa",
                PlaceCategory.WORK to "Trabajo",
                PlaceCategory.RELATIVE to "Pariente",
                PlaceCategory.FRIEND to "Amigo",
                PlaceCategory.OTHER to "Otro",
            ).forEach { (cat, label) ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(label) },
                )
            }
        }

        Text("Radio de geocerca", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(100, 150, 250, 500).forEach { r ->
                FilterChip(
                    selected = radiusMeters == r,
                    onClick = { radiusMeters = r },
                    label = { Text("$r m") },
                )
            }
        }

        Button(
            onClick = {
                onCreatePlace(name, category, center, radiusMeters)
                name = ""
            },
            enabled = !state.isLoading && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = btnHeight),
        ) {
            Text("Guardar lugar frecuente")
        }

        if (state.places.isNotEmpty()) {
            Text("Guardados (${state.places.size})", style = MaterialTheme.typography.titleMedium)
            state.places.forEach { place ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(place.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${place.category} • Radio ${place.radiusMeters} m",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        IconButton(onClick = { onDeletePlace(place.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar lugar")
                        }
                    }
                }
            }
        }
    }
}
