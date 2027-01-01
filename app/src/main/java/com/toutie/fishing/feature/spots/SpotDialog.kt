package com.toutie.fishing.feature.spots

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.google.android.gms.maps.model.LatLng
import com.toutie.fishing.core.local.db.SpotEntity
import com.toutie.fishing.feature.equipment.CameraCaptureDialog
import java.io.File
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val MAX_PHOTOS = 4

/**
 * Fiche d'un spot, en plein écran. Tout est facultatif: on peut créer un spot avec seulement un nom et un
 * type d'eau, puis ajouter les photos plus tard. L'analyse par l'IA ne part que sur demande.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpotEditor(
    viewModel: SpotViewModel,
    spot: SpotEntity?,
    at: LatLng?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf(spot?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(spot?.waterType?.takeIf { it.isNotBlank() }) }
    var species by rememberSaveable { mutableStateOf(spot?.species?.split(",")?.filter { it.isNotBlank() } ?: emptyList()) }
    var current by rememberSaveable { mutableStateOf(spot?.current?.takeIf { it.isNotBlank() }) }
    var clarity by rememberSaveable { mutableStateOf(spot?.clarity?.takeIf { it.isNotBlank() }) }
    // Le champ est en pieds. Ancienne fiche: un nombre seul = mètres, converti; « N pi » = N; tout autre texte reste tel quel.
    var width by rememberSaveable {
        mutableStateOf(
            spot?.width?.trim().orEmpty().let { w ->
                when {
                    w.matches(Regex("""\d+(?:[.,]\d+)?""")) -> Math.round(w.replace(',', '.').toDouble() * 3.28084).toString()
                    w.matches(Regex("""\d+(?:[.,]\d+)?\s*pi""")) -> w.removeSuffix("pi").trim()
                    else -> w
                }
            }
        )
    }
    var structure by rememberSaveable { mutableStateOf(spot?.structure ?: "") }
    var analysis by rememberSaveable { mutableStateOf(spot?.analysis ?: "") }
    var photos by rememberSaveable {
        mutableStateOf(
            ArrayList(
                spot?.photos?.split("|")?.filter { it.isNotBlank() }?.map { Uri.fromFile(File(it)).toString() }
                    ?: emptyList()
            )
        )
    }
    var analyzing by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var showCamera by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var viewerIndex by rememberSaveable { mutableStateOf(-1) }

    fun addPhotos(uris: List<String>) {
        val merged = ArrayList(photos)
        uris.forEach { if (merged.size < MAX_PHOTOS) merged.add(it) }
        photos = merged
    }

    val cameraPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) showCamera = true else message = "Permission caméra refusée"
        }
    val gallery =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
            addPhotos(uris.map { it.toString() })
        }

    if (viewerIndex in photos.indices) {
        PhotoViewer(photos = photos, startIndex = viewerIndex, onClose = { viewerIndex = -1 })
    }

    if (showCamera) {
        CameraCaptureDialog(
            onPhoto = { uri ->
                showCamera = false
                addPhotos(listOf(uri.toString()))
            },
            onClose = { showCamera = false },
            onError = { message = it },
        )
    }

    if (confirmDelete && spot != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer ce spot?") },
            text = { Text("Les photos du spot seront supprimées aussi.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.delete(spot)
                        onClose()
                    }
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Fermer") }
                    Text(
                        if (spot == null) "Nouveau spot" else "Spot",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom du spot") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Label("Type d'eau")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WATER_TYPES.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                    }
                }

                Spacer(Modifier.height(20.dp))
                Label("Photos du spot (facultatif)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    photos.forEachIndexed { i, p ->
                        Box(Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).clickable { viewerIndex = i }) {
                            AsyncImage(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Box(
                                Modifier.align(Alignment.TopEnd)
                                    .size(24.dp)
                                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                    .clickable { photos = ArrayList(photos).also { it.removeAt(i) } },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Close, "Retirer", Modifier.size(16.dp), tint = androidx.compose.ui.graphics.Color.White)
                            }
                        }
                    }
                }
                if (photos.isNotEmpty()) Spacer(Modifier.height(8.dp))
                if (photos.size < MAX_PHOTOS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                    PackageManager.PERMISSION_GRANTED
                                ) showCamera = true
                                else cameraPermission.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Filled.AddAPhoto, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Photo")
                        }
                        OutlinedButton(
                            onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Galerie")
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    enabled = photos.isNotEmpty() && !analyzing,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        analyzing = true
                        message = null
                        scope.launch {
                            viewModel.analyze(photos).fold(
                                onSuccess = { a ->
                                    if (a.waterType.isNotEmpty()) type = a.waterType
                                    if (a.clarity.isNotEmpty()) clarity = a.clarity
                                    if (a.current.isNotEmpty()) current = a.current
                                    if (a.species.isNotEmpty()) species = a.species
                                    if (a.structure.isNotEmpty()) structure = a.structure
                                    analysis = stampZonePhotos(a.json, photos)
                                    val filled =
                                        a.waterType.isNotEmpty() || a.clarity.isNotEmpty() || a.current.isNotEmpty() ||
                                            a.species.isNotEmpty() || a.structure.isNotEmpty()
                                    message =
                                        if (filled) "Toutie a rempli ce qu'il a pu voir. Corrige ce qui est faux."
                                        else "Toutie n'a rien pu déduire de ces photos. Essaie une photo plus claire de l'eau et des berges."
                                },
                                onFailure = { e -> message = e.message ?: "Erreur" },
                            )
                            analyzing = false
                        }
                    },
                ) {
                    if (analyzing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Analyse en cours…")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Analyser le spot avec l'IA")
                    }
                }
                if (photos.isEmpty()) {
                    Text(
                        "Ajoute au moins une photo pour pouvoir analyser.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                Spacer(Modifier.height(20.dp))
                Label("Espèces présentes (facultatif)")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SPOT_SPECIES.forEach { s ->
                        FilterChip(
                            selected = s in species,
                            onClick = { species = if (s in species) species - s else species + s },
                            label = { Text(s) },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Label("Courant")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CURRENT_LEVELS.forEach { c ->
                        FilterChip(selected = current == c, onClick = { current = if (current == c) null else c }, label = { Text(c) })
                    }
                }
                Spacer(Modifier.height(14.dp))
                Label("Clarté de l'eau")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CLARITY_LEVELS.forEach { c ->
                        FilterChip(selected = clarity == c, onClick = { clarity = if (clarity == c) null else c }, label = { Text(c) })
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = width,
                    onValueChange = { width = it },
                    label = { Text("Largeur approximative (pi)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = structure,
                    onValueChange = { structure = it },
                    label = { Text("Structure (roche, bois mort, fosses…)") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                val conseils = runCatching { JSONObject(analysis).optString("conseils") }.getOrDefault("")
                if (conseils.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Conseil de l'IA", fontWeight = FontWeight.Bold)
                    Text(conseils, style = MaterialTheme.typography.bodyMedium)
                }

                Spacer(Modifier.height(24.dp))
                Button(
                    enabled = name.isNotBlank() && type != null,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        viewModel.save(
                            existing = spot,
                            name = name,
                            waterType = type!!,
                            species = species,
                            current = current ?: "",
                            clarity = clarity ?: "",
                            photoUris = photos,
                            analysis = analysis,
                            width = width.trim().let { w -> if (w.matches(Regex("""\d+(?:[.,]\d+)?"""))) "$w pi" else w },
                            structure = structure,
                            lat = at?.latitude ?: spot?.lat ?: 0.0,
                            lng = at?.longitude ?: spot?.lng ?: 0.0,
                            onDone = onClose,
                        )
                    },
                ) {
                    Text("Enregistrer")
                }
                if (spot != null) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Supprimer ce spot", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
}
