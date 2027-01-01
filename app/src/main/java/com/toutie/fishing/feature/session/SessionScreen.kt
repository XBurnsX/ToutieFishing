package com.toutie.fishing.feature.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.toutie.fishing.feature.equipment.SPECIES
import com.toutie.fishing.feature.spots.CLARITY_LEVELS
import com.toutie.fishing.feature.spots.CURRENT_LEVELS
import java.io.File

private val Green = Color(0xFF3DAA6B)
private val Amber = Color(0xFFDDA545)
private val Red = Color(0xFFD9625B)

private val PanelBg = Color(0xFF171719)
private val RedFg = Color(0xFFFF625C)
private val Soft = Color(0xFFBCBCC3)

@Composable
private fun Title(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.padding(top = 17.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = RedFg, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(7.dp))
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        color = if (on) Color(0xFFFFE1DD) else Color.White,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(if (on) Color(0xFF421719) else Color.Transparent)
            .border(1.dp, if (on) Color(0xFFE44943) else Color(0xFF454549), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 9.dp),
    )
}

@Composable
private fun Pick(label: String, options: List<String>, selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    Column(modifier) {
        Text(label, fontSize = 13.sp, color = Color(0xFFDEDEE3), modifier = Modifier.padding(bottom = 5.dp))
        com.toutie.fishing.feature.logbook.catches.component.PrisesSelect(options, selected, onSelect)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionScreen(viewModel: SessionViewModel = hiltViewModel(), onStarted: (Long) -> Unit, onRodsClick: () -> Unit = {}) {
    val ui by viewModel.ui.collectAsState()
    val active by viewModel.activeSession.collectAsState()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        active?.let { a ->
            Card(
                onClick = { onStarted(a.id) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            ) {
                Text("Une session est en cours (${a.spotName}). Touche pour la reprendre.", modifier = Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
            }
        }
        // Météo
        val cur = ui.weather?.current
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF78061A), Color(0xFF440C17)))).padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (cur == null) {
                Text("Météo non chargée. Ouvre l'Accueil avec la localisation activée.", fontSize = 13.sp, color = Color.White)
            } else {
                val parts = listOfNotNull(cur.weatherCode?.description, cur.windSpeed10m?.let { "${it.toInt()} km/h" }, cur.pressureMsl?.let { "${it.toInt()} hPa" })
                Icon(androidx.compose.material.icons.Icons.Outlined.Cloud, null, tint = Color.White, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                cur.temperature2m?.let { Text("${it.toInt()} °C", fontSize = 16.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.width(8.dp)) }
                Text(parts.joinToString("  ·  "), fontSize = 13.sp, color = Color.White)
            }
        }

        Title(androidx.compose.material.icons.Icons.Outlined.LocationOn, "Où pêches-tu ?")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Chip("Sans spot", ui.selectedSpot == null) { viewModel.selectSpot(null) }
            ui.spots.forEach { sp -> Chip(sp.name, ui.selectedSpot?.id == sp.id) { viewModel.selectSpot(sp) } }
        }
        if (ui.spots.isEmpty()) Text("Aucun spot pour l'instant. Appuie longtemps sur la carte pour en ajouter un.", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 8.dp))
        ui.selectedSpot?.let { sp ->
            val info = listOf(sp.waterType, sp.species.replace(",", ", "), sp.structure).filter { it.isNotBlank() }.joinToString(" · ")
            if (info.isNotBlank()) Text(info, fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 6.dp))
        }

        Title(com.toutie.fishing.feature.home.presentation.component.LucideFish, "Espèce recherchée")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            SPECIES.forEach { sp -> Chip(sp, sp in ui.targetSpecies) { viewModel.toggleSpecies(sp) } }
        }

        // Canne: obligatoire
        Row(Modifier.fillMaxWidth().padding(top = 17.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Canne", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("Mon coffre ›", fontSize = 13.sp, color = RedFg, modifier = Modifier.clickable(onClick = onRodsClick))
        }
        if (ui.rods.isEmpty()) {
            Text(
                "Ajouter une canne",
                fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1C1F))
                    .border(1.dp, Color(0xFF303035), RoundedCornerShape(14.dp)).clickable(onClick = onRodsClick).padding(vertical = 13.dp),
            )
            Text("Enregistre une canne pour démarrer ta session.", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 5.dp))
        } else {
            val sel = ui.selectedRod
            if (ui.rods.size == 1 && sel != null) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF19191C)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(lureTitle(sel), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Icon(androidx.compose.material.icons.Icons.Filled.Check, null, tint = RedFg, modifier = Modifier.size(19.dp))
                }
            } else {
                Pick("Modèle", ui.rods.map { lureTitle(it) }, ui.rods.indexOfFirst { it.id == sel?.id }.coerceAtLeast(0), Modifier.fillMaxWidth()) { viewModel.selectRod(ui.rods[it].id) }
            }
            sel?.let { r ->
                val sp = runCatching { org.json.JSONObject(r.specs) }.getOrNull()
                val mn = sp?.optString("leurre_min_oz").orEmpty()
                val mx = sp?.optString("leurre_max_oz").orEmpty()
                val line = listOfNotNull(
                    sp?.optString("puissance")?.takeIf { it.isNotBlank() },
                    sp?.optString("action")?.takeIf { it.isNotBlank() },
                    if (mn.isNotBlank() || mx.isNotBlank()) "${mn.ifBlank { "?" }} à ${mx.ifBlank { "?" }} oz" else null,
                )
                Text(
                    if (line.isEmpty()) "Cette canne n'a pas de caractéristiques: aucun leurre n'est écarté." else line.joinToString(" · "),
                    fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 5.dp),
                )
            }
        }

        // Conditions
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            val cl = listOf("Non précisé") + CURRENT_LEVELS
            Pick("Courant", cl, cl.indexOf(ui.current).coerceAtLeast(0), Modifier.weight(1f)) { viewModel.setCurrent(if (it == 0) null else cl[it]) }
            val wl = listOf("Non précisée") + CLARITY_LEVELS
            Pick("Clarté de l'eau", wl, wl.indexOf(ui.clarity).coerceAtLeast(0), Modifier.weight(1f)) { viewModel.setClarity(if (it == 0) null else wl[it]) }
        }
        Text("Ces conditions ne modifient pas ton spot.", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 5.dp))


        Title(androidx.compose.material.icons.Icons.Outlined.AutoAwesome, "Suggestions de Toutie")
        Text("Toutie propose le premier leurre. Tu peux le changer ou le désélectionner.", fontSize = 12.sp, color = Color(0xFFBABAC0), modifier = Modifier.padding(bottom = 9.dp))
        if (ui.sol.loading) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 9.dp)) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Color(0xFFFF625C))
                Spacer(Modifier.width(8.dp))
                Text("Toutie prépare ton plan…", fontSize = 12.sp, color = Soft)
            }
        } else if (ui.sol.error != null) {
            Text("Toutie hors ligne (${ui.sol.error}) · règles locales.", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(bottom = 9.dp))
        }
        when {
            ui.lureCount == 0 -> Text("Aucun leurre disponible dans ton coffre.", color = Soft)
            ui.suggestions.isEmpty() -> Text("Tes leurres n'ont pas encore été analysés par l'IA.", color = Soft)
            else -> {
                val bestId = ui.suggestions.first().first.lure.id
                // Seulement les suggestions de Sol (A, B, C, ou les 3 premiers); le reste du coffre est replié.
                val planChoices = ui.sol.plan?.choices?.values?.toSet().orEmpty()
                val top = if (planChoices.isNotEmpty()) ui.suggestions.filter { it.first.lure.id in planChoices } else ui.suggestions.take(3)
                val shown = top.map { it.first.lure.id }.toSet() + setOfNotNull(ui.startLureId)
                var showOthers by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
                val others = ui.suggestions.filter { it.first.lure.id !in shown }
                (ui.suggestions.filter { it.first.lure.id in shown } + if (showOthers) others else emptyList()).forEach { (r, _) ->
                    LureCard(r = r, chosen = ui.startLureId == r.lure.id, best = r.lure.id == bestId, choice = ui.sol.plan?.lures?.firstOrNull { it.lureId == r.lure.id }?.choice, onClick = { viewModel.chooseLure(r.lure.id) })
                    Spacer(Modifier.height(7.dp))
                }
                if (others.isNotEmpty()) {
                    Text(
                        if (showOthers) "Masquer les autres leurres" else "Autres leurres du coffre (${others.size})",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFF8079),
                        modifier = Modifier.clickable { showOthers = !showOthers }.padding(vertical = 6.dp),
                    )
                }
                val chosen = ui.ranked.firstOrNull { it.lure.id == ui.startLureId }
                if (chosen != null) {
                    val sky = skyCategory(ui.weather?.current?.weatherCode)
                    val names = ui.ranked.associate { it.lure.id to lureTitle(it.lure) }
                    SolCastGuide(
                        chosen.lure, chosen, guideCtx(ui.selectedSpot, ui.targetSpecies, ui.current, ui.clarity, sky), Modifier.padding(top = 3.dp),
                        gpt = ui.sol.plan?.lures?.firstOrNull { it.lureId == chosen.lure.id }, lureName = { names[it] },
                        zone = zoneFor(ui.selectedSpot, ui.sol.plan?.lures?.firstOrNull { it.lureId == chosen.lure.id }),
                    )
                    if (ui.excluded > 0) Text("${ui.excluded} leurre(s) écarté(s): trop lourds ou trop légers pour cette canne.", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val canStart = ui.selectedRod != null
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFDC332F).copy(alpha = if (canStart) 1f else 0.4f))
                .clickable(enabled = canStart) { viewModel.start(onStarted) }.padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(androidx.compose.material.icons.Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Commencer à pêcher", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun LureCard(r: RankedLure, chosen: Boolean, best: Boolean, choice: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Color(0xFF19191C))
            .border(1.dp, if (chosen) Color(0xFFE44943) else Color.Transparent, RoundedCornerShape(15.dp))
            .clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(11.dp)).background(Color.White)) {
            r.lure.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(lureTitle(r.lure), fontWeight = FontWeight.Bold)
            lureSub(r.lure).takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 4.dp)) }
        }
        Text(if (chosen) "✓ Sélectionné" + (choice?.let { " · $it" } ?: "") else if (choice != null) "Choix $choice" else if (best) "Conseil de Toutie" else "×${r.lure.quantity}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7FDFBC), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
