package com.toutie.fishing.feature.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.feature.equipment.SPECIES
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay

private val Edge = Color(0xFF2A2C33)
private val CardBg = Color(0xFF16171C)
private val Red = Color(0xFFE53935)

private fun clock(ms: Long): String {
    val s = ms / 1000
    return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
}

private fun short(ms: Long): String = clock(ms)

private fun perHour(count: Int, ms: Long): String =
    if (ms < 60_000 || count == 0) "0" else String.format(Locale.FRENCH, "%.1f", count * 3_600_000.0 / ms)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveSessionScreen(viewModel: ActiveSessionViewModel = hiltViewModel(), onClose: () -> Unit) {
    val ui by viewModel.ui.collectAsState()
    val s = ui.session
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    var dialog by rememberSaveable { mutableStateOf("") }
    var lostName by rememberSaveable { mutableStateOf("") }

    if (s == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Session introuvable", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val ended = s.endedAt != null
    val ms = fishingMillis(s, now)
    val paused = s.pausedAt != null

    val losses by viewModel.losses.collectAsState()
    val gptPlan by viewModel.gptPlan.collectAsState()
    val stats = lureStats(ui, now)
    val Panel = Color(0xFF171719)
    val Line = Color(0xFF393236)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(if (ended) "Session terminée" else if (paused) "Session en pause" else "Session active", fontWeight = FontWeight.Bold, fontSize = 21.sp)
        Spacer(Modifier.height(14.dp))

        // Panneau chrono
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF271315), Panel, Panel), start = androidx.compose.ui.geometry.Offset.Zero, end = androidx.compose.ui.geometry.Offset(1000f, 1400f)))
                .padding(horizontal = 12.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                listOf(s.spotName, ui.species.joinToString(", ")).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 12.sp, color = Color(0xFFBCBCC3), textAlign = TextAlign.Center,
            )
            Text(clock(ms), fontSize = 46.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alpha(if (paused) 0.5f else 1f))
            Text("Temps de pêche · pauses exclues", fontSize = 12.sp, color = Color(0xFFBCBCC3))
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                listOf(
                    ui.catches.size.toString() to "Prises",
                    perHour(ui.catches.size, ms) to "Prises/h",
                    losses.toString() to "Leurres perdus",
                ).forEachIndexed { i, (v, l) ->
                    if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Line))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(v, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text(l, fontSize = 12.sp, color = Color(0xFFBCBCC3))
                    }
                }
            }
        }
        ui.rod?.let { r -> Text("Canne · ${lureTitle(r)}", fontSize = 12.sp, color = Color(0xFFBCBCC3), modifier = Modifier.padding(top = 6.dp)) }

        if (!ended) {
            Row(Modifier.padding(top = 17.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(com.toutie.fishing.feature.home.presentation.component.LucideFish, null, tint = Color(0xFFFF625C), modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(7.dp))
                Text("Leurre en cours", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            val cl = ui.currentLure
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp)) {
                if (cl == null) {
                    SessBtn("Choisir un leurre", Icons.Filled.Refresh, Modifier.fillMaxWidth(), enabled = !paused) { dialog = "change" }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(11.dp)).background(Color.White)) {
                            cl.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(lureTitle(cl), fontWeight = FontWeight.Bold)
                            Text(
                                listOf(lureSub(cl), "×${cl.quantity}").filter { it.isNotBlank() }.joinToString(" · "),
                                fontSize = 12.sp, color = Color(0xFFBCBCC3), modifier = Modifier.padding(top = 4.dp),
                            )
                            Text(
                                clock(stats.firstOrNull { it.lure?.id == cl.id }?.millis ?: 0L),
                                fontSize = 12.sp, color = Color(0xFFBCBCC3), modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        Text(
                            "Perdu", color = Color(0xFFFF7772), fontSize = 13.sp,
                            modifier = Modifier.alpha(if (paused) 0.4f else 1f).clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFFC74040), RoundedCornerShape(10.dp)).clickable(enabled = !paused) { dialog = "lost" }.padding(9.dp),
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).alpha(if (paused) 0.4f else 1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFFDC332F))
                    .clickable(enabled = !paused) { dialog = "catch" }.padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                Text("Ajouter une prise", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                SessBtn("Changer de leurre", Icons.Filled.Refresh, Modifier.weight(1f), column = true, enabled = !paused) { dialog = "change" }
                SessBtn("Suggestions", Icons.Filled.AutoAwesome, Modifier.weight(1f), column = true, enabled = !paused) { dialog = "suggest" }
            }
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                SessBtn("Carte Deeper", Icons.Filled.Map, Modifier.weight(1f), column = true, enabled = false) {}
                SessBtn(if (paused) "Reprendre" else "Pause", if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, Modifier.weight(1f), column = true) { viewModel.togglePause() }
            }
            ui.catches.lastOrNull()?.let { c ->
                Text(
                    "✓ " + c.species + " · " + when (c.released) { true -> "Relâchée"; false -> "Gardée"; null -> "" } +
                        (if (c.place.isNotBlank()) " · " + c.place else "") + (if (c.photo.isNotBlank()) " · Photo jointe" else ""),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF292022)).padding(10.dp),
                )
                SessBtn("Annuler la dernière prise", null, Modifier.fillMaxWidth().padding(top = 10.dp)) { viewModel.undoCatch() }
            }
            SessBtn("Terminer la session", null, Modifier.fillMaxWidth().padding(top = 10.dp), textColor = Color(0xFFFF625C)) { dialog = "end" }
            cl?.let { l ->
                var tips by rememberSaveable { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF171719)).padding(14.dp)) {
                    Row(Modifier.fillMaxWidth().clickable { tips = !tips }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Conseils de Toutie · " + lureTitle(l), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Icon(if (tips) Icons.Filled.KeyboardArrowDown else Icons.Filled.ChevronRight, null, tint = Color(0xFFBBBBBB))
                    }
                    if (tips) {
                        val ctx = guideCtx(ui.spot, ui.species, ui.spot?.current, ui.spot?.clarity, s.sky)
                        SolCastGuide(l, ui.suggestions.firstOrNull { it.first.lure.id == l.id }?.first, ctx, Modifier.padding(top = 10.dp), gpt = gptPlan?.lures?.firstOrNull { it.lureId == l.id }, lureName = { id -> ui.allLures.firstOrNull { it.id == id }?.let(::lureTitle) }, zone = zoneFor(ui.spot, gptPlan?.lures?.firstOrNull { it.lureId == l.id }))
                    }
                }
            }
        } else {
            Row(Modifier.padding(top = 17.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, null, tint = Color(0xFFFF625C), modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(7.dp))
                Text("Efficacité des leurres", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp)) {
                if (stats.isEmpty()) Text("Aucun leurre utilisé.", color = Color(0xFFBCBCC3))
                stats.forEach { st ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(11.dp)).background(Color.White)) {
                            st.lure?.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.lure?.let { lureTitle(it) } ?: "Leurre supprimé", fontWeight = FontWeight.Bold)
                            Text("${short(st.millis)} · ${st.catches} prise(s)", fontSize = 12.sp, color = Color(0xFFBCBCC3), modifier = Modifier.padding(top = 3.dp))
                        }
                        Text(if (st.millis >= 900_000) "${perHour(st.catches, st.millis)}/h" else "—", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text("Rendement après 15 min d’utilisation, pauses exclues.", fontSize = 12.sp, color = Color(0xFFBCBCC3), modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 17.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(com.toutie.fishing.feature.home.presentation.component.LucideFish, null, tint = Color(0xFFFF625C), modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(7.dp))
                Text("Mes prises", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp)) {
                if (ui.catches.isEmpty()) Text("Aucune prise enregistrée.", fontSize = 12.sp, color = Color(0xFFBCBCC3))
                ui.catches.forEach { c ->
                    val bits =
                        listOfNotNull(
                            c.lengthCm?.let { com.toutie.fishing.core.Units.fmtIn(it) },
                            c.weightLb?.let { String.format(Locale.FRENCH, "%.1f lb", it) },
                            when (c.released) { true -> "Relâchée"; false -> "Gardée"; null -> null },
                            c.place.takeIf { it.isNotBlank() },
                            if (c.lat != null) "Sur la carte" else null,
                            c.note.takeIf { it.isNotBlank() },
                        )
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(c.species, fontWeight = FontWeight.Bold)
                        if (bits.isNotEmpty()) Text(bits.joinToString(" · "), fontSize = 12.sp, color = Color(0xFFBCBCC3), modifier = Modifier.padding(top = 4.dp))
                        if (c.photo.isNotBlank()) AsyncImage(File(c.photo), null, Modifier.fillMaxWidth().heightIn(max = 250.dp).padding(top = 9.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Fit)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFDC332F)).clickable(onClick = onClose).padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
            ) { Text("Fermer", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        }
        Spacer(Modifier.height(12.dp))
    }

    when (dialog) {
        "catch" ->
            CatchDialog(
                speciesOptions = ui.species + SPECIES.filter { it !in ui.species },
                lureLabel = ui.currentLure?.let { l -> lureTitle(l) + lureSub(l).let { if (it.isBlank()) "" else " ($it)" } },
                spot = ui.spot,
                earlier = ui.catches,
                onSave = {
                    viewModel.addCatch(it)
                    dialog = ""
                },
                onDismiss = { dialog = "" },
            )
        "change" ->
            LurePicker(
                title = "Changer de leurre",
                ui = ui,
                items =
                    (ui.suggestions.map { it.first.lure } +
                            ui.allLures.filter { l -> ui.suggestions.none { it.first.lure.id == l.id } })
                        .filter { it.id != ui.session?.currentLureId },
                labels = ui.suggestions.associate { it.first.lure.id to "${it.first.score}/100 · ${it.second}" },
                onPick = {
                    viewModel.changeLure(it)
                    dialog = ""
                },
                onDismiss = { dialog = "" },
            )
        "suggest" -> {
            val advice by viewModel.advice.collectAsState()
            val noBite by viewModel.noBite.collectAsState()
            SuggestDialog(
                ui = ui,
                advice = advice,
                fishingMs = ms,
                now = now,
                gptPlan = gptPlan,
                noBite = noBite,
                onNoBite = viewModel::askNoBite,
                onObserved = viewModel::setObserved,
                onAddPhoto = { uri, cam -> viewModel.addPhoto(uri, cam) },
                onRemovePhoto = viewModel::removePhoto,
                onAsk = viewModel::askSol,
                onPickLure = {
                    viewModel.changeLure(it)
                    dialog = ""
                },
                onDismiss = { dialog = "" },
            )
        }
        "lost" -> {
            val l = ui.currentLure
            if (l == null) dialog = "" else
                AlertDialog(
                    onDismissRequest = { dialog = "" },
                    title = { Text("Leurre perdu ?") },
                    text = {
                        Column {
                            Text(lureTitle(l), fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (l.quantity <= 1)
                                    "C'est ton dernier exemplaire. Son historique sera conservé, mais Toutie ne te le proposera plus jusqu'à son rachat."
                                else
                                    "Il te restera ${l.quantity - 1} exemplaire${if (l.quantity - 1 > 1) "s" else ""} dans ton coffre.",
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                lostName = lureTitle(l)
                                viewModel.declareLoss { left -> dialog = if (left == 0) "replace" else "" }
                            },
                        ) { Text("Confirmer la perte", color = Red) }
                    },
                    dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Annuler") } },
                )
        }
        "replace" -> {
            val noneLeft = ui.allLures.none { it.quantity > 0 }
            AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text("Toutie — Leurre de remplacement", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Text(
                        if (noneLeft)
                            "Tu n'as plus de ${lostName.ifBlank { "ce leurre" }}, et ton coffre ne contient plus aucun autre leurre disponible. " +
                                "Toutie peut quand même te conseiller où lancer. Pense à en ajouter ou à en racheter dans Mon équipement."
                        else
                            "Tu n'as plus de ${lostName.ifBlank { "ce leurre" }}. " +
                                "Voici les meilleures alternatives disponibles dans ton coffre pour les conditions actuelles.",
                    )
                },
                confirmButton = {
                    Button(onClick = { dialog = "suggest" }, shape = RoundedCornerShape(10.dp)) { Text("Voir les suggestions") }
                },
                dismissButton = { TextButton(onClick = { dialog = "change" }) { Text("Choisir moi-même", color = Red) } },
            )
        }
        "end" ->
            AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text("Terminer la session?") },
                text = { Text("${ui.catches.size} prise(s) en ${short(ms)}. Tu verras ensuite l'efficacité de chaque leurre.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.finish()
                            dialog = ""
                        }
                    ) {
                        Text("Terminer", color = Red)
                    }
                },
                dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Continuer à pêcher") } },
            )
    }
}

@Composable
private fun CurrentLure(l: EquipmentEntity?, enabled: Boolean, onLost: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            l?.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(l?.let { lureTitle(it) } ?: "Aucun leurre choisi", fontWeight = FontWeight.Bold)
            l?.let { lureSub(it).takeIf { s -> s.isNotBlank() }?.let { s -> Text(s, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            l?.let { Text(if (it.quantity > 0) "En stock: ${it.quantity}" else "Plus en stock", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (l != null) {
            OutlinedButton(
                onClick = onLost,
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Red),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Perdu", color = Red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ActionTile(label: String, icon: ImageVector, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, Edge, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun LurePicker(
    title: String,
    ui: ActiveUi,
    items: List<EquipmentEntity>,
    labels: Map<Long, String>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
    empty: String = "Aucun leurre dans ton coffre.",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (items.isEmpty()) Text(empty)
                items.sortedBy { it.quantity <= 0 }.forEach { l ->
                    val soldOut = l.quantity <= 0
                    val heavy = l.id in ui.tooHeavyIds || soldOut
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !heavy) { onPick(l.id) }
                            .alpha(if (soldOut) 0.65f else if (heavy) 0.4f else 1f)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)) {
                            l.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(lureTitle(l), fontWeight = FontWeight.SemiBold)
                            Text(listOf(lureSub(l), "En stock: ${l.quantity}").filter { it.isNotBlank() }.joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val extra = if (soldOut) "Épuisé" else if (heavy) "Trop lourd/léger pour la canne" else labels[l.id]
                            if (extra != null) Text(extra, fontSize = 12.sp, color = if (soldOut) Color(0xFFFF8A80) else MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun SessBtn(
    label: String,
    icon: ImageVector?,
    modifier: Modifier,
    column: Boolean = false,
    enabled: Boolean = true,
    textColor: Color = Color.White,
    onClick: () -> Unit,
) {
    val m = modifier.alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1C1F))
        .border(1.dp, Color(0xFF303035), RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 13.dp, horizontal = 5.dp)
    if (column) {
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
            icon?.let { Icon(it, null, tint = Color.White, modifier = Modifier.size(19.dp)) }
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = textColor)
        }
    } else {
        Row(m, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, tint = Color.White, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(9.dp)) }
            Text(label, fontWeight = FontWeight.SemiBold, color = textColor)
        }
    }
}
