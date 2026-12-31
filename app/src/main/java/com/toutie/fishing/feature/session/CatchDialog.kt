package com.toutie.fishing.feature.session

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import com.toutie.fishing.core.local.db.SessionCatchEntity
import com.toutie.fishing.core.local.db.SpotEntity

private val PLACES = listOf("Tête de fosse", "Fond de fosse", "Remous", "Sous la rive", "Dans le courant", "Embouchure")

/** Départ de la carte: le spot, sinon la dernière carte vue, sinon la dernière position connue, sinon Port-Cartier. */
private fun startPoint(context: Context, spot: SpotEntity?): CameraPosition {
    if (spot != null) return CameraPosition.fromLatLngZoom(LatLng(spot.lat, spot.lng), 18f)
    val prefs = context.getSharedPreferences("map_state", Context.MODE_PRIVATE)
    if (prefs.contains("lat")) {
        return CameraPosition.fromLatLngZoom(LatLng(prefs.getFloat("lat", 0f).toDouble(), prefs.getFloat("lng", 0f).toDouble()), 16f)
    }
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (fine) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = runCatching { lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } }.getOrNull()
        if (loc != null) return CameraPosition.fromLatLngZoom(LatLng(loc.latitude, loc.longitude), 17f)
    }
    return CameraPosition.fromLatLngZoom(LatLng(50.03, -66.87), 12f) // Port-Cartier
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatchDialog(
    speciesOptions: List<String>,
    lureLabel: String?,
    spot: SpotEntity?,
    earlier: List<SessionCatchEntity>,
    onSave: (CatchDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val dotDensity = context.resources.displayMetrics.density
    var species by rememberSaveable { mutableStateOf(speciesOptions.firstOrNull().orEmpty()) }
    var length by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var released by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var place by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var markLat by rememberSaveable { mutableStateOf<Double?>(null) }
    var markLng by rememberSaveable { mutableStateOf<Double?>(null) }
    val camera = rememberCameraPositionState { position = startPoint(context, spot) }
    val hasLocation =
        remember { ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ajouter une prise", Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
            Box(Modifier.fillMaxWidth().weight(0.9f)) {
                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                    cameraPositionState = camera,
                    properties = MapProperties(mapType = MapType.SATELLITE, isMyLocationEnabled = hasLocation),
                    uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false, mapToolbarEnabled = false),
                    onMapClick = {
                        markLat = it.latitude
                        markLng = it.longitude
                    },
                ) {
                    spot?.let {
                        Marker(
                            state = rememberMarkerState(key = "spot", position = LatLng(it.lat, it.lng)),
                            title = it.name,
                            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE),
                            zIndex = com.toutie.fishing.feature.map.Z_SPOT,
                        )
                    }
                    val dot = remember { com.toutie.fishing.feature.map.catchDot(dotDensity) }
                    earlier.forEach { c ->
                        if (c.lat != null && c.lng != null) {
                            Marker(
                                state = remember(c.id, c.lat, c.lng) { com.google.maps.android.compose.MarkerState(LatLng(c.lat, c.lng)) },
                                title = c.species,
                                icon = dot,
                                anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f),
                                zIndex = com.toutie.fishing.feature.map.Z_CATCH,
                            )
                        }
                    }
                    val la = markLat
                    val ln = markLng
                    if (la != null && ln != null) {
                        Marker(
                            state = rememberMarkerState(key = "mark-$la-$ln", position = LatLng(la, ln)),
                            title = "Prise ici",
                            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED),
                            zIndex = com.toutie.fishing.feature.map.Z_PIN,
                        )
                    }
                }
                Text(
                    if (markLat == null) "Touche la carte où tu as lancé, ou où ça a mordu" else "Marqueur placé. Touche ailleurs pour le déplacer.",
                    modifier =
                        Modifier.align(Alignment.TopCenter)
                            .padding(8.dp)
                            .background(Color0.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = androidx.compose.ui.graphics.Color.White,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Column(Modifier.fillMaxWidth().weight(1.1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Espèce", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    speciesOptions.forEach { sp -> FilterChip(selected = species == sp, onClick = { species = sp }, label = { Text(sp) }) }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = length,
                        onValueChange = { length = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Longueur (po)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = weight,
                        onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Poids (lb)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Relâchée?", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = released == true, onClick = { released = if (released == true) null else true }, label = { Text("Oui, relâchée") })
                    FilterChip(selected = released == false, onClick = { released = if (released == false) null else false }, label = { Text("Non, gardée") })
                }
                Spacer(Modifier.height(10.dp))
                Text("Où sur le spot?", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PLACES.forEach { p -> FilterChip(selected = place == p, onClick = { place = if (place == p) "" else p }, label = { Text(p) }) }
                }
                OutlinedTextField(
                    value = place,
                    onValueChange = { place = it },
                    label = { Text("Endroit (ou écris le tien)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
                if (lureLabel != null) {
                    Text("Leurre: $lureLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Button(
                    onClick = {
                        onSave(
                            CatchDraft(
                                species = species,
                                lengthCm = length.replace(',', '.').toDoubleOrNull()?.let { com.toutie.fishing.core.Units.inToCm(it) },
                                weightLb = weight.replace(',', '.').toDoubleOrNull(),
                                released = released,
                                place = place.trim(),
                                note = note.trim(),
                                lat = markLat,
                                lng = markLng,
                            )
                        )
                    },
                    enabled = species.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) {
                    Text("Enregistrer la prise", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private val Color0 = androidx.compose.ui.graphics.Color.Black
