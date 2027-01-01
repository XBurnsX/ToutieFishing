package com.toutie.fishing.feature.session

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.systemBarsPadding
import coil.compose.AsyncImage
import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.feature.equipment.CameraCaptureDialog
import java.io.File

/**
 * « Suggestions » en session (maquette sol-en-session): tiroir avec le conseil de Sol pour le leurre monté,
 * les photos de l'endroit pour demander à Sol, et les autres leurres à essayer si ça ne mord pas.
 */
@Composable
fun SuggestDialog(
    ui: ActiveUi,
    advice: AdviceUi,
    fishingMs: Long,
    now: Long,
    gptPlan: SolPlan?,
    noBite: NoBiteUi,
    onNoBite: () -> Unit,
    onObserved: (String?, String?) -> Unit = { _, _ -> },
    onAddPhoto: (android.net.Uri, Boolean) -> Unit,
    onRemovePhoto: (android.net.Uri) -> Unit,
    onAsk: () -> Unit,
    onPickLure: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var showCamera by rememberSaveable { mutableStateOf(false) }
    var cameraMsg by remember { mutableStateOf<String?>(null) }
    var trying by rememberSaveable { mutableStateOf<Long?>(null) }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) showCamera = true else cameraMsg = "Permission caméra refusée"
        }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onAddPhoto(uri, false) }

    if (showCamera) {
        CameraCaptureDialog(
            onPhoto = { uri ->
                showCamera = false
                onAddPhoto(uri, true)
            },
            onClose = { showCamera = false },
            onError = { cameraMsg = it },
        )
    }
    val muted = Color(0xFFBCBCC3)
    val full = advice.photos.size >= 3
    val byId = ui.allLures.associateBy { it.id }
    val s = ui.session
    val paused = s?.pausedAt != null
    val cur = ui.currentLure
    val Red = Color(0xFFFF625C)

    val lureNames = ui.allLures.associate { it.id to lureTitle(it) }
    fun planOf(l: EquipmentEntity) = gptPlan?.lures?.firstOrNull { it.lureId == l.id }
    fun ctxFor() = guideCtx(ui.spot, ui.species, ui.spot?.current, ui.spot?.clarity, s?.sky ?: "")
    fun rankedOf(l: EquipmentEntity) = ui.suggestions.firstOrNull { it.first.lure.id == l.id }?.first

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF050505)).systemBarsPadding().padding(horizontal = 15.dp, vertical = 12.dp)) {
            // Rappel de la session en cours
            Row(Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFFF534D)))
                Spacer(Modifier.width(7.dp))
                Text(if (paused) "En pause" else "Session active", fontSize = 13.sp, color = Color(0xFFDDDDDD))
                Spacer(Modifier.width(9.dp))
                Text(clockText(fishingMs), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDDDDDD))
                Spacer(Modifier.weight(1f))
                Text(ui.catches.size.toString() + " prise" + (if (ui.catches.size == 1) "" else "s"), fontSize = 13.sp, color = Color(0xFFDDDDDD))
            }
            Column(
                Modifier.fillMaxWidth().weight(1f)
                    .clip(RoundedCornerShape(topStart = 23.dp, topEnd = 23.dp, bottomStart = 15.dp, bottomEnd = 15.dp))
                    .background(Color(0xFF171719))
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 15.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(41.dp).height(4.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF535356)))
                Spacer(Modifier.height(13.dp))
                val tryLure = trying?.let { byId[it] }
                if (tryLure != null) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ArrowBack, "Retour", Modifier.size(24.dp).clickable { trying = null }, tint = Color.White)
                        Spacer(Modifier.width(12.dp))
                        Text("Changer de leurre", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LureArt(tryLure)
                        Spacer(Modifier.width(10.dp))
                        Text(lureTitle(tryLure), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    SolCastGuide(tryLure, rankedOf(tryLure), ctxFor(), compact = true, gpt = planOf(tryLure), lureName = { lureNames[it] }, zone = zoneFor(ui.spot, planOf(tryLure)))
                    DrawerBtn("Utiliser ce leurre", null, Modifier.fillMaxWidth().padding(top = 12.dp), primary = true) { onPickLure(tryLure.id) }
                    DrawerBtn("Garder le montage actuel", null, Modifier.fillMaxWidth().padding(top = 10.dp)) { trying = null }
                    return@Column
                }

                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AutoAwesome, null, Modifier.size(19.dp), tint = Color.White)
                    Spacer(Modifier.width(9.dp))
                    Text("Suggestions de Toutie", fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.Close, "Fermer", Modifier.size(28.dp).clickable(onClick = onDismiss), tint = Color(0xFFDDDDDD))
                }
                if (cur == null) {
                    Text("Aucun leurre monté. Choisis un leurre du coffre.", fontSize = 14.sp)
                } else {
                    val used = lureStats(ui, now).firstOrNull { it.lure?.id == cur.id }?.millis ?: 0L
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LureArt(cur)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(lureTitle(cur), fontWeight = FontWeight.Bold)
                            Text("En cours · " + lureSub(cur), fontSize = 12.sp, color = muted)
                        }
                        Text(clockText(used), fontSize = 12.sp, color = muted)
                    }
                    Text(
                        listOf(s?.spotName.orEmpty(), ui.species.joinToString(", "), s?.sky.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                        fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 4.dp),
                    )
                    SolCastGuide(cur, rankedOf(cur), ctxFor(), Modifier.padding(top = 10.dp), compact = true, gpt = planOf(cur), lureName = { lureNames[it] }, zone = zoneFor(ui.spot, planOf(cur)))
                    // Conditions observées maintenant (courant, clarté): Sol les reçoit au prochain « Ça ne mord pas ».
                    val curNow = s?.obsCurrent?.takeIf { it.isNotBlank() } ?: s?.chosenCurrent?.takeIf { it.isNotBlank() } ?: ui.spot?.current?.takeIf { it.isNotBlank() }
                    val claNow = s?.obsClarity?.takeIf { it.isNotBlank() } ?: s?.chosenClarity?.takeIf { it.isNotBlank() } ?: ui.spot?.clarity?.takeIf { it.isNotBlank() }
                    val curOpts = listOf("Non précisé") + com.toutie.fishing.feature.spots.CURRENT_LEVELS
                    val claOpts = listOf("Non précisée") + com.toutie.fishing.feature.spots.CLARITY_LEVELS
                    Text("Ce que tu observes maintenant", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Courant", fontSize = 12.sp, color = muted, modifier = Modifier.padding(bottom = 4.dp))
                            com.toutie.fishing.feature.logbook.catches.component.PrisesSelect(curOpts, curOpts.indexOf(curNow).coerceAtLeast(0), onSelect = { onObserved(if (it == 0) null else curOpts[it], claNow) })
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Clarté de l'eau", fontSize = 12.sp, color = muted, modifier = Modifier.padding(bottom = 4.dp))
                            com.toutie.fishing.feature.logbook.catches.component.PrisesSelect(claOpts, claOpts.indexOf(claNow).coerceAtLeast(0), onSelect = { onObserved(curNow, if (it == 0) null else claOpts[it]) })
                        }
                    }
                    // Ça ne mord pas
                    Box(
                        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, Color(0xFF99433F), RoundedCornerShape(14.dp))
                            .clickable(enabled = !noBite.loading, onClick = onNoBite).padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (noBite.loading) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFFFF817A))
                                Spacer(Modifier.width(8.dp))
                                Text("Toutie analyse ta session…", color = Color(0xFFFF817A), fontWeight = FontWeight.SemiBold)
                            } else {
                                Text("Ça ne mord pas", color = Color(0xFFFF817A), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }
                        }
                    }
                    noBite.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                    noBite.advice?.let { a ->
                        val target = ui.allLures.firstOrNull { it.id == a.plan.lureId }
                        Text("Toutie ajuste ta stratégie", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                        if (a.diagnostic.isNotBlank()) Text(a.diagnostic, fontSize = 13.sp, color = Color(0xFFCCCCCC), modifier = Modifier.padding(top = 4.dp))
                        if (target != null) {
                            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                LureArt(target)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(lureTitle(target), fontWeight = FontWeight.Bold)
                                    Text(
                                        (if (target.id == s?.currentLureId) "Garde ce leurre, change la présentation" else "Passe à ce leurre") +
                                            (if (a.switchZone && a.plan.zoneId != null) " · Change de zone" else ""),
                                        fontSize = 12.sp, color = muted,
                                    )
                                }
                            }
                            SolCastGuide(target, rankedOf(target), ctxFor(), Modifier.padding(top = 10.dp), compact = true, gpt = a.plan, lureName = { lureNames[it] }, zone = zoneFor(ui.spot, a.plan))
                            if (target.id != s?.currentLureId) DrawerBtn("Utiliser ${lureTitle(target)}", null, Modifier.fillMaxWidth().padding(top = 10.dp), primary = true) { onPickLure(target.id) }
                        }
                    }
                }

                // Où lancer ici ? (photos)
                Row(Modifier.padding(top = 17.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PhotoCamera, null, Modifier.size(19.dp), tint = Red)
                    Spacer(Modifier.width(7.dp))
                    Text("Où lancer ici ?", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Text("Ajoute 1 à 3 photos de la rive, du courant ou de la zone devant toi.", fontSize = 12.sp, color = Color(0xFFBABAC0), modifier = Modifier.padding(bottom = 9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    DrawerBtn("Photo", Icons.Filled.PhotoCamera, Modifier.weight(1f), enabled = !full && !advice.loading) {
                        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
                            android.content.pm.PackageManager.PERMISSION_GRANTED
                        ) {
                            showCamera = true
                        } else {
                            permission.launch(android.Manifest.permission.CAMERA)
                        }
                    }
                    DrawerBtn("Galerie", Icons.Filled.PhotoLibrary, Modifier.weight(1f), enabled = !full && !advice.loading) {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                }
                cameraMsg?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                if (advice.photos.isNotEmpty()) {
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        advice.photos.forEach { uri ->
                            Box(Modifier.size(64.dp).clip(RoundedCornerShape(11.dp)).background(Color.Black)) {
                                AsyncImage(uri, null, Modifier.size(64.dp), contentScale = ContentScale.Crop)
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(2.dp).size(22.dp).clip(RoundedCornerShape(11.dp)).background(Color.Black.copy(alpha = 0.7f))
                                        .clickable { onRemovePhoto(uri) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Close, "Retirer la photo", Modifier.size(14.dp), tint = Color.White)
                                }
                            }
                        }
                    }
                }
                val canAsk = advice.photos.isNotEmpty() && !advice.loading
                Box(
                    Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (canAsk) Color(0xFFDC332F) else Color(0xFF414144))
                        .clickable(enabled = canAsk, onClick = onAsk).padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (advice.loading) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Toutie regarde tes photos…", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, null, Modifier.size(19.dp), tint = if (canAsk) Color.White else Color(0xFFBCBCC0))
                            Spacer(Modifier.width(9.dp))
                            Text(
                                "Demander à Toutie" + if (advice.photos.isNotEmpty()) " · ${advice.photos.size}/3" else "",
                                color = if (canAsk) Color.White else Color(0xFFBCBCC0), fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                            )
                        }
                    }
                }
                advice.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }

                advice.result?.let { r ->
                    Spacer(Modifier.height(12.dp))
                    if (r.summary.isNotBlank()) Text(r.summary, fontSize = 13.sp)
                    // Conditions que Sol voit sur les photos: on propose de les appliquer si elles diffèrent.
                    val curShown = s?.obsCurrent?.takeIf { it.isNotBlank() } ?: s?.chosenCurrent?.takeIf { it.isNotBlank() } ?: ui.spot?.current?.takeIf { it.isNotBlank() }
                    val claShown = s?.obsClarity?.takeIf { it.isNotBlank() } ?: s?.chosenClarity?.takeIf { it.isNotBlank() } ?: ui.spot?.clarity?.takeIf { it.isNotBlank() }
                    // Ce que le pêcheur a lui-même observé pendant la session garde priorité: on ne lui propose pas de le remplacer par une photo.
                    // Seules des photos prises pendant la session peuvent proposer de corriger les conditions; celles de la galerie servent aux zones seulement.
                    val allFresh = advice.photos.isNotEmpty() && advice.photos.all { it in advice.freshPhotos }
                    val diffCur = r.seenCurrent != null && r.seenCurrent != curShown && s?.obsCurrent.isNullOrBlank() && allFresh
                    val diffCla = r.seenClarity != null && r.seenClarity != claShown && s?.obsClarity.isNullOrBlank() && allFresh
                    if (diffCur || diffCla) {
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A2220)).padding(10.dp)) {
                            Text(
                                "Toutie voit sur tes photos : " + listOfNotNull(r.seenCurrent?.takeIf { diffCur }?.let { "courant ${it.lowercase()}" }, r.seenClarity?.takeIf { diffCla }?.let { "eau ${it.lowercase()}" }).joinToString(", ") + ".",
                                fontSize = 13.sp,
                            )
                            Text(
                                "Appliquer ces conditions", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFF817A),
                                modifier = Modifier.padding(top = 6.dp).clickable { onObserved(r.seenCurrent ?: curShown, r.seenClarity ?: claShown) },
                            )
                        }
                    }
                    if (r.zones.any { it.x != null && it.y != null }) {
                        val zs = r.zones.mapIndexed { i, z -> com.toutie.fishing.feature.spots.SpotZone(i + 1, z.place, z.why, advice.photos.getOrNull(z.photo - 1)?.toString().orEmpty(), z.x, z.y) }
                        advice.photos.forEachIndexed { pi, uri ->
                            if (zs.none { it.photoPath == uri.toString() }) return@forEachIndexed
                            val ratio = remember(uri) {
                                runCatching {
                                    val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
                                    if (o.outWidth > 0 && o.outHeight > 0) o.outWidth.toFloat() to o.outHeight.toFloat() else null
                                }.getOrNull()
                            }
                            Box(Modifier.padding(top = 10.dp).fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
                                AsyncImage(uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                com.toutie.fishing.feature.spots.ZoneMarkers(uri.toString(), zs, selected = null, onTap = {}, badgeSize = 30.dp, ratioOverride = ratio)
                            }
                            Text("Photo ${pi + 1}", fontSize = 11.sp, color = muted, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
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

                // Si ça ne mord pas
                val others = ui.suggestions.map { it.first.lure }.filter { it.id != s?.currentLureId }
                Row(Modifier.padding(top = 17.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Refresh, null, Modifier.size(19.dp), tint = Red)
                    Spacer(Modifier.width(7.dp))
                    Text("Si ça ne mord pas", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                if (others.isEmpty()) Text("Aucun autre leurre disponible.", fontSize = 12.sp, color = muted)
                others.forEach { l ->
                    val heavy = l.id in ui.tooHeavyIds
                    Box(Modifier.fillMaxWidth().padding(top = 14.dp).height(1.dp).background(Color(0xFF39393C)))
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        LureArt(l)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(lureTitle(l), fontWeight = FontWeight.Bold)
                            Text(if (heavy) "Trop lourd/léger pour la canne" else lureSub(l), fontSize = 12.sp, color = muted)
                        }
                        if (!heavy) {
                            Box(
                                Modifier.clip(RoundedCornerShape(11.dp)).border(1.dp, Color(0xFF99433F), RoundedCornerShape(11.dp))
                                    .clickable { trying = l.id }.padding(9.dp),
                            ) {
                                Text("Essayer", color = Color(0xFFFF817A), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                DrawerBtn("Retour à la session", null, Modifier.fillMaxWidth().padding(top = 14.dp), onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun LureArt(l: EquipmentEntity) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(11.dp)).background(Color.White)) {
        l.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
}

@Composable
private fun DrawerBtn(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(14.dp))
            .background(if (primary) Color(0xFFDC332F) else Color(0xFF262629))
            .then(if (primary) Modifier else Modifier.border(1.dp, Color(0xFF303035), RoundedCornerShape(14.dp)))
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = if (primary) 16.dp else 13.dp, horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(19.dp), tint = Color.White)
                Spacer(Modifier.width(6.dp))
            }
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = if (primary) 16.sp else 14.sp, color = Color.White)
        }
    }
}

private fun clockText(ms: Long): String {
    val t = ms / 1000
    return String.format(java.util.Locale.US, "%02d:%02d:%02d", t / 3600, (t % 3600) / 60, t % 60)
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
