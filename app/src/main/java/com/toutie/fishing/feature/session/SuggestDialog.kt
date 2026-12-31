package com.toutie.fishing.feature.session

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.feature.equipment.CameraCaptureDialog
import java.io.File

/**
 * « Suggestions »: le pêcheur prend 1 à 3 photos de l'endroit où il est, Sol dit où lancer et avec quoi.
 * Le classement local du coffre reste affiché plus bas.
 */
@Composable
fun SuggestDialog(
    ui: ActiveUi,
    advice: AdviceUi,
    onAddPhoto: (android.net.Uri) -> Unit,
    onRemovePhoto: (android.net.Uri) -> Unit,
    onAsk: () -> Unit,
    onPickLure: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var showCamera by rememberSaveable { mutableStateOf(false) }
    var cameraMsg by remember { mutableStateOf<String?>(null) }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) showCamera = true else cameraMsg = "Permission caméra refusée"
        }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onAddPhoto(uri) }

    if (showCamera) {
        CameraCaptureDialog(
            onPhoto = { uri ->
                showCamera = false
                onAddPhoto(uri)
            },
            onClose = { showCamera = false },
            onError = { cameraMsg = it },
        )
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val full = advice.photos.size >= 3
    val byId = ui.allLures.associateBy { it.id }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        title = { Text("Suggestions") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Où lancer ici?", fontWeight = FontWeight.Bold)
                Text(
                    "Prends 1 à 3 photos de l'endroit exact où tu es (le courant, la rive, l'eau devant toi). Sol te dit où lancer et avec quoi.",
                    fontSize = 12.sp,
                    color = muted,
                )
                Spacer(Modifier.height(10.dp))
                if (advice.photos.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        advice.photos.forEach { uri ->
                            Box(Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
                                AsyncImage(uri, null, Modifier.size(72.dp), contentScale = ContentScale.Crop)
                                Box(
                                    Modifier.align(Alignment.TopEnd).size(22.dp).clip(RoundedCornerShape(11.dp)).background(Color.Black.copy(alpha = 0.6f))
                                        .clickable { onRemovePhoto(uri) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Close, "Retirer", Modifier.size(14.dp), tint = Color.White)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = !full && !advice.loading,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) {
                                showCamera = true
                            } else {
                                permission.launch(android.Manifest.permission.CAMERA)
                            }
                        },
                    ) {
                        Icon(Icons.Filled.PhotoCamera, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Photo", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        enabled = !full && !advice.loading,
                        modifier = Modifier.weight(1f),
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Galerie", fontSize = 13.sp)
                    }
                }
                cameraMsg?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(8.dp))
                Button(enabled = advice.photos.isNotEmpty() && !advice.loading, onClick = onAsk, modifier = Modifier.fillMaxWidth()) {
                    if (advice.loading) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("Sol regarde tes photos…")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Demander à Sol")
                    }
                }
                advice.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }

                advice.result?.let { r ->
                    Spacer(Modifier.height(14.dp))
                    if (r.summary.isNotBlank()) Text(r.summary, fontSize = 13.sp)
                    if (r.zones.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Où lancer", fontWeight = FontWeight.Bold)
                        r.zones.forEachIndexed { i, z ->
                            Column(Modifier.padding(top = 6.dp)) {
                                Text("${i + 1}. ${z.place}", fontWeight = FontWeight.SemiBold)
                                if (z.why.isNotBlank()) Text(z.why, fontSize = 12.sp, color = muted)
                                if (z.how.isNotBlank()) Text("Présentation: ${z.how}", fontSize = 12.sp, color = muted)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Avec quoi", fontWeight = FontWeight.Bold)
                    val main = r.lureId?.let { byId[it] }
                    if (main == null) {
                        Text(r.lureWhy.ifBlank { "Aucun leurre du coffre ne convient clairement ici." }, fontSize = 12.sp, color = muted)
                    } else {
                        SolLure(main, r.lureWhy, ui.session?.currentLureId == main.id, onPickLure)
                    }
                    r.altLureId?.let { byId[it] }?.let { SolLure(it, r.altWhy, ui.session?.currentLureId == it.id, onPickLure) }
                    if (r.caveat.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(r.caveat, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                    Text("Estimation de l'IA à partir des photos, pas une garantie.", fontSize = 11.sp, color = muted, modifier = Modifier.padding(top = 8.dp))
                }

                Spacer(Modifier.height(16.dp))
                Text("Selon ton coffre et la météo", fontWeight = FontWeight.Bold)
                val items = ui.suggestions.map { it.first.lure }.filter { it.id != ui.session?.currentLureId }
                if (items.isEmpty()) Text("Rien à suggérer pour l'instant.", fontSize = 12.sp, color = muted)
                items.forEach { l ->
                    val sug = ui.suggestions.first { it.first.lure.id == l.id }
                    val heavy = l.id in ui.tooHeavyIds
                    LureRow(l, "${sug.first.score}/100 · ${sug.second}", heavy) { onPickLure(l.id) }
                }
            }
        },
    )
}

@Composable
private fun SolLure(l: EquipmentEntity, why: String, current: Boolean, onPick: (Long) -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF2A2C33), RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        LureRow(l, if (current) "Déjà au bout de ta ligne" else "Toucher pour l'utiliser", false, enabled = !current) { onPick(l.id) }
        if (why.isNotBlank()) Text(why, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LureRow(l: EquipmentEntity, extra: String, heavy: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled && !heavy, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)) {
            l.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxWidth(), contentScale = ContentScale.Fit) }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(lureTitle(l), fontWeight = FontWeight.SemiBold)
            Text(lureSub(l), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (heavy) "Trop lourd/léger pour la canne" else extra, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun SessionCatchItem(c: CatchRow, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val fmt = remember { java.text.SimpleDateFormat("d MMM yyyy · HH:mm", java.util.Locale.FRENCH) }
    Column(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, Color(0xFF2A2C33), RoundedCornerShape(14.dp))
            .background(Color(0xFF16171C))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp)
    ) {
        Text(c.species, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        val size =
            listOfNotNull(
                c.lengthCm?.let { com.toutie.fishing.core.Units.fmtIn(it) },
                c.weightLb?.let { "${if (it % 1.0 == 0.0) it.toInt() else it} lb" },
                c.released?.let { if (it) "relâchée" else "gardée" },
            )
        if (size.isNotEmpty()) Text(size.joinToString(" · "), fontSize = 13.sp)
        val where = listOfNotNull(c.spotName.takeIf { it.isNotBlank() }, c.place.takeIf { it.isNotBlank() }, if (c.lat != null) "sur la carte" else null)
        if (where.isNotEmpty()) Text(where.joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (c.lureName.isNotBlank()) Text("Leurre: ${c.lureName}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (c.note.isNotBlank()) Text(c.note, fontSize = 12.sp)
        Text(fmt.format(java.util.Date(c.at)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
