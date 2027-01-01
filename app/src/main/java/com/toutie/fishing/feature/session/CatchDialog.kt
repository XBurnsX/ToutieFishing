package com.toutie.fishing.feature.session

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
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

private val PanelBg = androidx.compose.ui.graphics.Color(0xFF171719)
private val RedBtn = androidx.compose.ui.graphics.Color(0xFFDC332F)
private val RedTxt = androidx.compose.ui.graphics.Color(0xFFFF625C)

@Composable
private fun ToggleChip(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Text(
        (if (on) "✓ " else "") + text, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        color = if (on) androidx.compose.ui.graphics.Color(0xFFFFE1DD) else androidx.compose.ui.graphics.Color.White,
        modifier = modifier.heightIn(min = 43.dp).clip(RoundedCornerShape(10.dp))
            .background(if (on) androidx.compose.ui.graphics.Color(0xFF421719) else androidx.compose.ui.graphics.Color.Transparent)
            .border(1.dp, if (on) androidx.compose.ui.graphics.Color(0xFFE44943) else androidx.compose.ui.graphics.Color(0xFF454549), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 12.dp),
    )
}

@Composable
private fun SaveButton(enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(14.dp)).background(RedBtn.copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Check, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text("Enregistrer la prise", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White)
    }
}

@Composable
private fun PhotoButton(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, tint: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(if (tint) androidx.compose.ui.graphics.Color(0xFF211516) else androidx.compose.ui.graphics.Color(0xFF1C1C1F))
            .border(1.dp, if (tint) androidx.compose.ui.graphics.Color(0xFF713436) else androidx.compose.ui.graphics.Color(0xFF303035), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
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
    var released by rememberSaveable { mutableStateOf(false) }
    var place by rememberSaveable { mutableStateOf("") }
    var otherPlace by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf("") }
    var byOther by rememberSaveable { mutableStateOf(false) }
    var otherName by rememberSaveable { mutableStateOf("") }
    var otherLure by rememberSaveable { mutableStateOf("") }
    var mapOpen by rememberSaveable { mutableStateOf(false) }
    var markLat by rememberSaveable { mutableStateOf<Double?>(null) }
    var markLng by rememberSaveable { mutableStateOf<Double?>(null) }
    val camera = rememberCameraPositionState { position = startPoint(context, spot) }
    val hasLocation =
        remember { ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED }
    val cameraLauncher =
        androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()) { bmp ->
            if (bmp != null) photo = com.toutie.fishing.feature.equipment.saveJpeg(context, bmp)
        }
    val galleryLauncher =
        androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) com.toutie.fishing.feature.equipment.loadScaledBitmap(context, uri, 1600)?.let { photo = com.toutie.fishing.feature.equipment.saveJpeg(context, it) }
        }
    fun save() {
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
                photo = photo,
                byOther = byOther,
                otherName = otherName.trim(),
                otherLure = otherLure.trim(),
            )
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ajouter une prise", Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
                com.toutie.fishing.feature.logbook.catches.component.PrisesSelect(
                    options = speciesOptions, selected = speciesOptions.indexOf(species).coerceAtLeast(0), onSelect = { species = speciesOptions[it] },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "${spot?.name ?: "Sans spot"} · ${lureLabel ?: "Sans leurre"}", fontSize = 12.sp,
                    color = androidx.compose.ui.graphics.Color(0xFFBCBCC3), modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    ToggleChip("Gardée", !released, Modifier.weight(1f)) { released = false }
                    ToggleChip("Relâchée", released, Modifier.weight(1f)) { released = true }
                }
                SaveButton(species.isNotBlank() && (!byOther || markLat != null), ::save)
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    PhotoButton(Icons.Filled.PhotoCamera, "Prendre une photo", true, Modifier.weight(1.6f)) { cameraLauncher.launch(null) }
                    PhotoButton(Icons.Filled.Image, "Galerie", false, Modifier.weight(1f)) { galleryLauncher.launch("image/*") }
                }
                if (photo.isNotBlank()) {
                    coil.compose.AsyncImage(
                        model = java.io.File(photo), contentDescription = "Prise",
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 190.dp).padding(top = 9.dp).clip(RoundedCornerShape(13.dp)),
                    )
                    Text("Retirer la photo", color = RedTxt, modifier = Modifier.padding(vertical = 8.dp).clickable { photo = "" })
                }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Où ça a mordu ?", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("Facultatif", fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFFBCBCC3))
                }
                Spacer(Modifier.height(8.dp))
                val choices = listOf("Dans le courant", "Roches", "Bord", "Tête de fosse", "Fond de fosse", "Remous", "Sous la rive", "Embouchure", "Autre")
                choices.chunked(3).forEach { rowItems ->
                    Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowItems.forEach { c ->
                            val on = if (c == "Autre") otherPlace else (!otherPlace && place == c)
                            Box(Modifier.weight(1f)) {
                                ToggleChip(c, on, Modifier.fillMaxWidth()) {
                                    if (c == "Autre") { otherPlace = !otherPlace; if (otherPlace) place = "" else place = "" }
                                    else { otherPlace = false; place = if (place == c) "" else c }
                                }
                            }
                        }
                    }
                }
                if (otherPlace) {
                    OutlinedTextField(value = place, onValueChange = { place = it }, placeholder = { Text("Écris ton endroit") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = length, onValueChange = { length = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Longueur (po)") }, placeholder = { Text("—") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = weight, onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Poids (lb)") }, placeholder = { Text("—") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                    )
                }
                Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(PanelBg).padding(14.dp)) {
                    Row(Modifier.fillMaxWidth().clickable { mapOpen = !mapOpen }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Carte et note", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Icon(if (mapOpen) Icons.Filled.KeyboardArrowDown else Icons.Filled.ChevronRight, null, tint = androidx.compose.ui.graphics.Color(0xFFBBBBBB))
                    }
                    if (mapOpen) {
                        Text(
                            if (markLat == null) "Touche la carte où ça a mordu." else "Point placé. Touche ailleurs pour le déplacer.",
                            fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFFBCBCC3), modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                        )
                        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(12.dp))) {
                            GoogleMap(
                                modifier = Modifier.fillMaxSize(),
                                cameraPositionState = camera,
                                properties = MapProperties(mapType = MapType.SATELLITE, isMyLocationEnabled = hasLocation),
                                uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false, mapToolbarEnabled = false),
                                onMapClick = { markLat = it.latitude; markLng = it.longitude },
                            ) {
                                spot?.let {
                                    Marker(
                                        state = rememberMarkerState(key = "spot", position = LatLng(it.lat, it.lng)), title = it.name,
                                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE), zIndex = com.toutie.fishing.feature.map.Z_SPOT,
                                    )
                                }
                                val dot = remember { com.toutie.fishing.feature.map.catchDot(dotDensity) }
                                earlier.forEach { c ->
                                    if (c.lat != null && c.lng != null) {
                                        Marker(
                                            state = remember(c.id, c.lat, c.lng) { com.google.maps.android.compose.MarkerState(LatLng(c.lat, c.lng)) },
                                            title = c.species, icon = dot, anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f), zIndex = com.toutie.fishing.feature.map.Z_CATCH,
                                        )
                                    }
                                }
                                val la = markLat
                                val ln = markLng
                                if (la != null && ln != null) {
                                    Marker(
                                        state = rememberMarkerState(key = "mark-$la-$ln", position = LatLng(la, ln)), title = "Prise ici",
                                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED), zIndex = com.toutie.fishing.feature.map.Z_PIN,
                                    )
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            ToggleChip("Moi", !byOther, Modifier.weight(1f)) { byOther = false }
                            ToggleChip("Quelqu'un d'autre", byOther, Modifier.weight(1.4f)) { byOther = true }
                        }
                        if (byOther) {
                            OutlinedTextField(
                                value = otherName, onValueChange = { otherName = it }, label = { Text("Nom (facultatif)") },
                                placeholder = { Text("ex.: Papa") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            )
                            Text(
                                "Épingle mauve sur la carte seulement: cette prise n'entre dans aucune statistique.",
                                fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFFBCBCC3), modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        if (markLat != null) Text("Retirer le point", color = RedTxt, modifier = Modifier.padding(top = 8.dp).clickable { markLat = null; markLng = null })
                        OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, placeholder = { Text("Facultatif") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                        if (byOther) {
                            OutlinedTextField(
                                value = otherLure, onValueChange = { otherLure = it }, label = { Text("Leurre (approximatif)") },
                                placeholder = { Text("ex.: wobbler blanc et rouge") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            )
                        } else {
                            Text("Leurre", fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFFBCBCC3), modifier = Modifier.padding(top = 10.dp))
                            Text(lureLabel ?: "Sans leurre", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
                if (byOther && markLat == null) {
                    Text("Ouvre « Carte et note » et touche la carte où il a pris le poisson.", fontSize = 12.sp, color = RedTxt, modifier = Modifier.padding(top = 6.dp))
                }
                SaveButton(species.isNotBlank() && (!byOther || markLat != null), ::save)
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
