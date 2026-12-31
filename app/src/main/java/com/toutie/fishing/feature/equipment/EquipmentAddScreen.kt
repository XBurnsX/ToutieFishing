package com.toutie.fishing.feature.equipment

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EquipmentAddScreen(
    viewModel: EquipmentAddViewModel = hiltViewModel(),
    onSaved: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val category = viewModel.category
    val isLure = category == EquipmentCategory.LEURRES

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) viewModel.update { copy(photoUri = uri, message = null) }
        }
    var showCamera by rememberSaveable { mutableStateOf(false) }
    val cameraPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) showCamera = true else viewModel.update { copy(message = "Permission caméra refusée") }
        }
    val context = androidx.compose.ui.platform.LocalContext.current
    val shape = RoundedCornerShape(12.dp)

    if (showCamera) {
        CameraCaptureDialog(
            onPhoto = { uri ->
                showCamera = false
                viewModel.update { copy(photoUri = uri, message = null) }
            },
            onClose = { showCamera = false },
            onError = { msg -> viewModel.update { copy(message = msg) } },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        // Photo
        Box(
            Modifier.fillMaxWidth()
                .aspectRatio(if (state.photoUri != null) 0.75f else 1.333f)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(
                            context,
                            android.Manifest.permission.CAMERA,
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        showCamera = true
                    } else {
                        cameraPermission.launch(android.Manifest.permission.CAMERA)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (state.photoUri != null) {
                AsyncImage(state.photoUri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.AddAPhoto, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    Text("Prendre une photo", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Choisir dans la galerie")
        }
        Spacer(Modifier.height(16.dp))

        if (isLure) {
            OutlinedTextField(
                value = state.weight,
                onValueChange = { v -> viewModel.update { copy(weight = v) } },
                label = { Text("Poids (g)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = shape,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = state.specs["longueur_po"].orEmpty(),
                onValueChange = { v -> viewModel.update { copy(specs = specs + ("longueur_po" to v)) } },
                label = { Text("Longueur (po)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = shape,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { viewModel.analyze() },
                enabled = state.photoUri != null && !state.analyzing,
                shape = shape,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (state.analyzing) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.size(10.dp))
                    Text("Analyse en cours…")
                } else {
                    Icon(Icons.Filled.AutoAwesome, null)
                    Spacer(Modifier.size(10.dp))
                    Text("Analyser avec l'IA")
                }
            }
            if (state.photoUri == null) {
                Text(
                    "Ajoute d'abord une photo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            state.message?.let {
                Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(16.dp))
        }

        // Identification (remplie par l'IA ou à la main)
        Text("Identification", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (isLure && state.confidence.isNotBlank()) {
            Text(
                "Confiance de l'IA : ${state.confidence}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Field("Marque", state.brand, shape) { v -> viewModel.update { copy(brand = v) } }
        Field("Nom", state.name, shape) { v -> viewModel.update { copy(name = v) } }

        Text("Type", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
        val chips = category.subcategories + listOfNotNull(state.subcategory.takeIf { it.isNotBlank() && it !in category.subcategories })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { sub ->
                FilterChip(
                    selected = state.subcategory == sub,
                    onClick = { viewModel.update { copy(subcategory = if (subcategory == sub) "" else sub) } },
                    label = { Text(sub) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        var custom by remember { mutableStateOf("") }
        Field("Autre type (si absent de la liste)", custom, shape) { v ->
            custom = v
            if (v.isNotBlank()) viewModel.update { copy(subcategory = v) }
        }

        if (isLure) {
            Field("Couleur", state.color, shape) { v -> viewModel.update { copy(color = v) } }
            Field("Profondeur", state.depth, shape) { v -> viewModel.update { copy(depth = v) } }
            if (state.conditionsJson.isNotBlank() || state.speciesJson.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                AnalysisSections(state.conditionsJson, state.speciesJson)
                Spacer(Modifier.height(16.dp))
                AdviceSection(state.adviceJson)
            }
        }
        SPEC_FIELDS[category]?.let { fields ->
            Spacer(Modifier.height(8.dp))
            Text("Caractéristiques", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            fields.forEach { f ->
                val v = state.specs[f.key].orEmpty()
                if (f.choices.isNotEmpty()) {
                    Text(f.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        f.choices.forEach { c ->
                            FilterChip(
                                selected = v == c,
                                onClick = { viewModel.update { copy(specs = specs + (f.key to if (v == c) "" else c)) } },
                                label = { Text(c) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                } else {
                    OutlinedTextField(
                        value = v,
                        onValueChange = { nv -> viewModel.update { copy(specs = specs + (f.key to nv)) } },
                        label = { Text(f.label) },
                        placeholder = if (f.hint.isNotBlank()) ({ Text(f.hint) }) else null,
                        singleLine = true,
                        keyboardOptions = if (f.numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
                        shape = shape,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    )
                }
            }
        }
        Field("Notes", state.notes, shape, singleLine = false) { v -> viewModel.update { copy(notes = v) } }

        if (!isLure) {
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { viewModel.save(onSaved) },
                enabled = !state.saving && !state.analyzing,
                shape = shape,
                modifier = Modifier.weight(1f).height(52.dp),
            ) {
                Text("Enregistrer")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    shape: RoundedCornerShape,
    singleLine: Boolean = true,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        shape = shape,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
    )
}
