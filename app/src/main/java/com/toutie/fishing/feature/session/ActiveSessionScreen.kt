package com.toutie.fishing.feature.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).background(Red), contentAlignment = Alignment.Center) {
                Text(if (ended) "✓" else "3", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Spacer(Modifier.width(10.dp))
            Text(if (ended) "Session terminée" else "Session active", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        Spacer(Modifier.height(12.dp))

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).border(1.dp, Edge, RoundedCornerShape(16.dp)).padding(18.dp)
        ) {
            Text("Temps de pêche", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                clock(ms),
                Modifier.fillMaxWidth().alpha(if (paused) 0.5f else 1f),
                textAlign = TextAlign.Center,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (paused) "${s.spotName} · en pause" else s.spotName,
                Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${ui.catches.size}", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text("Prises", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(perHour(ui.catches.size, ms), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text("Prises/h", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Edge))
            Spacer(Modifier.height(14.dp))

            if (!ended) {
                Text("Leurre actuellement utilisé", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                CurrentLure(ui.currentLure, enabled = !paused) { dialog = "lost" }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { dialog = "catch" },
                    enabled = !paused,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ajouter une prise", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile("Changer de leurre", Icons.Filled.Refresh, Modifier.weight(1f).alpha(if (paused) 0.4f else 1f), enabled = !paused) { dialog = "change" }
                    ActionTile("Suggestions", Icons.Filled.AutoAwesome, Modifier.weight(1f).alpha(if (paused) 0.4f else 1f), enabled = !paused) { dialog = "suggest" }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile("Carte Deeper", Icons.Filled.Map, Modifier.weight(1f).alpha(0.4f), enabled = false) {}
                    ActionTile(if (paused) "Reprendre" else "Pause", if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, Modifier.weight(1f)) {
                        viewModel.togglePause()
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { dialog = "end" },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Edge),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Terminer la session", color = Red)
                }
                if (ui.catches.isNotEmpty()) {
                    TextButton(onClick = { viewModel.undoCatch() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Annuler la dernière prise", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            } else {
                Text("Efficacité des leurres", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                val stats = lureStats(ui, now)
                if (stats.isEmpty()) {
                    Text("Aucun leurre utilisé.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                stats.forEach { st ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(st.lure?.let { lureTitle(it) } ?: "Leurre supprimé", fontWeight = FontWeight.SemiBold)
                            st.lure?.let { l -> lureSub(l).takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${st.catches} prise(s)", fontWeight = FontWeight.Bold)
                            Text(
                                "${short(st.millis)} · ${perHour(st.catches, st.millis)}/h",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    "Le chrono général continue; chaque leurre garde son propre temps d'utilisation, pauses déduites.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (ui.catches.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("Prises", fontWeight = FontWeight.Bold)
                    ui.catches.forEach { c ->
                        val bits =
                            listOfNotNull(
                                c.lengthCm?.let { String.format(Locale.FRENCH, "%.0f cm", it) },
                                c.weightLb?.let { String.format(Locale.FRENCH, "%.1f lb", it) },
                                when (c.released) { true -> "relâchée"; false -> "gardée"; null -> null },
                                c.place.takeIf { it.isNotBlank() },
                                if (c.lat != null) "sur la carte" else null,
                            )
                        Text(
                            c.species + if (bits.isEmpty()) "" else " · " + bits.joinToString(" · "),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                val bySpecies = ui.catches.groupBy { it.species }.map { "${it.key}: ${it.value.size}" }
                if (bySpecies.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Espèces: ${bySpecies.joinToString(" · ")}", fontSize = 13.sp)
                }
                Spacer(Modifier.height(16.dp))
                Button(onClick = onClose, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Fermer")
                }
            }
        }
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
            SuggestDialog(
                ui = ui,
                advice = advice,
                onAddPhoto = viewModel::addPhoto,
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
                                    "C'est ton dernier exemplaire. Son historique sera conservé, mais Sol ne te le proposera plus jusqu'à son rachat."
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
                title = { Text("Sol — Leurre de remplacement", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Text(
                        if (noneLeft)
                            "Tu n'as plus de ${lostName.ifBlank { "ce leurre" }}, et ton coffre ne contient plus aucun autre leurre disponible. " +
                                "Sol peut quand même te conseiller où lancer. Pense à en ajouter ou à en racheter dans Mon équipement."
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
