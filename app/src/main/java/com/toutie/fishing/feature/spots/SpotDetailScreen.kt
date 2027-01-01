package com.toutie.fishing.feature.spots

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.toutie.fishing.feature.stats.fmtDuration
import com.toutie.fishing.feature.stats.fmtRate
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Red = Color(0xFFE53935)
private val Green = Color(0xFF3DDC84)
private val CardBg = Color(0xFF16171C)
private val Edge = Color(0xFF2A2C33)

@Composable
fun SpotDetailScreen(
    viewModel: SpotDetailViewModel = hiltViewModel(),
    onStart: () -> Unit,
) {
    val d by viewModel.detail.collectAsState()
    var tab by rememberSaveable { mutableStateOf(0) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val spotViewModel: SpotViewModel = hiltViewModel()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val det = d
    if (det == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Spot introuvable", color = muted) }
        return
    }
    val sp = det.spot
    val st = det.stats
    if (editing) SpotEditor(viewModel = spotViewModel, spot = sp, at = null, onClose = { editing = false })

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sp.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Edit, "Modifier", tint = Red, modifier = Modifier.size(22.dp).clickable { editing = true })
            Spacer(Modifier.width(14.dp))
            Icon(
                if (sp.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                "Favori",
                tint = if (sp.favorite) Color(0xFFFFCD54) else Color.White,
                modifier = Modifier.size(24.dp).clickable { viewModel.toggleFavorite() },
            )
        }
        Spacer(Modifier.height(9.dp))
        val photoList = sp.photos.split("|").filter { it.isNotBlank() }
        val zones = remember(sp.analysis, sp.photos) { parseSpotZones(sp.analysis).filter { it.photoPath in photoList } }
        var viewer by remember { mutableStateOf<Pair<Int, Int?>?>(null) }
        if (zones.isNotEmpty() || photoList.size > 1) {
            SpotPhotosWithZones(photoList, zones) { i, z -> viewer = i to z }
        } else {
            Box(Modifier.fillMaxWidth().aspectRatio(2.08f).clip(RoundedCornerShape(17.dp)).background(Color(0xFF22242B))) {
                firstPhoto(sp.photos)?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
        viewer?.let { (i, z) -> PhotoViewer(photoList, i, { viewer = null }, zones, z) }
        val sub = listOf(sp.waterType, sp.species.split(",").filter { it.isNotBlank() }.joinToString(", ")).filter { it.isNotBlank() }
        if (sub.isNotEmpty()) Text(sub.joinToString(" · "), fontSize = 13.sp, color = Color(0xFFC6C6CC), modifier = Modifier.padding(vertical = 9.dp))
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFDF3431)).clickable { onStart() }.padding(vertical = 13.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp), tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Pêcher ici", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Aperçu", "Historique", "Leurres", "Deeper").forEachIndexed { i, t ->
                val on = tab == i
                val off = i == 3
                Text(
                    t, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = if (on) Color(0xFFFFCECA) else Color.White.copy(alpha = if (off) 0.42f else 1f),
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (on) Color(0xFF46191A) else Color.Transparent)
                        .border(1.dp, if (on) Color(0xFF652020) else Color(0xFF414145), RoundedCornerShape(10.dp))
                        .clickable(enabled = !off) { tab = i }.padding(vertical = 9.dp),
                )
            }
        }

        when (tab) {
            0 -> {
                val perHour = if (st.millis >= com.toutie.fishing.feature.stats.MIN_MS) st.fish * 3_600_000.0 / st.millis else null
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kpi("${st.fish}", "Prises", Modifier.weight(1f))
                    Kpi(fmtDuration(st.millis), "Temps de pêche", Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kpi(perHour?.let { String.format(Locale.FRENCH, "%.1f/h", it) } ?: "—", "Rendement", Modifier.weight(1f))
                    Kpi(st.records.mapNotNull { it.maxCm }.maxOrNull()?.let { com.toutie.fishing.core.Units.fmtIn(it) } ?: "—", "Record", Modifier.weight(1f))
                }
                Text("Caractéristiques", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 9.dp))
                Card {
                    listOf(
                        Triple(Icons.Outlined.Waves, "Courant", sp.current),
                        Triple(Icons.Outlined.WaterDrop, "Clarté", sp.clarity),
                        Triple(Icons.Outlined.Straighten, "Largeur", com.toutie.fishing.feature.session.SolContextPlus.widthPi(sp.width)),
                    ).forEach { (ic, k, v) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(ic, null, tint = Color(0xFFFF5550), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(9.dp))
                            Text(k, color = Color(0xFFC4C4CC), modifier = Modifier.weight(1f))
                            Text(v.ifBlank { "—" }, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = Color(0xFF323237))
                    }
                    Text("Fond et structure", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    Text(sp.structure.ifBlank { "—" }, color = Color(0xFFD5D5DB))
                }
                var notes by rememberSaveable(sp.id, sp.notes) { mutableStateOf(sp.notes) }
                SpotFold("Mes notes") {
                    androidx.compose.material3.OutlinedTextField(
                        value = notes, onValueChange = { notes = it },
                        placeholder = { Text("Ajouter une observation…") }, minLines = 3, modifier = Modifier.fillMaxWidth(),
                    )
                    if (notes.trim() != sp.notes.trim()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Enregistrer la note", fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF27272B)).clickable { viewModel.saveNotes(notes) }.padding(vertical = 13.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                if (sp.analysis.isNotBlank()) SpotFold("Analyse de Toutie") { Text(analysisText(sp.analysis), color = Color(0xFFD5D5DB)) }
                SpotFold("Meilleures conditions observées") {
                    val topSky = st.skies.firstOrNull { it.perHour != null }
                    val topRate = st.hourRates.mapNotNull { r -> r.perHour?.let { r to it } }.maxByOrNull { it.second }
                    val topHour = if (topRate != null) null else st.hours.maxByOrNull { it.second }?.takeIf { st.fish >= 5 && it.second > 0 }
                    if (topSky == null && topHour == null && topRate == null) {
                        Text("Il faut au moins 15 min de pêche par condition et 5 prises pour comparer les heures.", color = Color(0xFFD5D5DB))
                    }
                    topSky?.let { Obs(it.name, fmtRate(it.perHour)) }
                    topRate?.let { (r, v) -> Obs("${r.hour} h à ${r.hour + 2} h", fmtRate(v)) }
                    topHour?.let { Obs("${it.first} h à ${it.first + 2} h", "${it.second} prise(s) sur ${st.fish}") }
                }
            }
            1 -> {
                if (det.outings.isEmpty()) Text("Aucune sortie à ce spot pour l'instant.", color = muted)
                det.outings.forEach { o ->
                    Column(Modifier.padding(bottom = 10.dp)) {
                        Card {
                            Text(fmtDayYear(o.session.startedAt), fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth().padding(top = 9.dp)) {
                                Text("Temps de pêche", color = Color(0xFFC4C4CC), modifier = Modifier.weight(1f))
                                Text(fmtDuration(o.millis), fontWeight = FontWeight.Bold)
                            }
                            val meta = listOfNotNull(o.session.sky.takeIf { it.isNotBlank() }, o.session.tempC?.let { "${it.toInt()} °C" }, o.session.windKmh?.let { "vent ${it.toInt()} km/h" })
                            if (meta.isNotEmpty()) Text(meta.joinToString(" · "), fontSize = 13.sp, color = Color(0xFFD5D5DB), modifier = Modifier.padding(top = 6.dp))
                            if (o.catches.isEmpty()) {
                                Text("Sortie sans prise", color = Color(0xFFD5D5DB), modifier = Modifier.padding(top = 9.dp))
                            } else {
                                o.catches.forEach { c ->
                                    HorizontalDivider(Modifier.padding(top = 9.dp), color = Color(0xFF323237))
                                    Row(Modifier.fillMaxWidth().padding(top = 9.dp)) {
                                        Text(c.species, color = Color(0xFFC4C4CC), modifier = Modifier.weight(1f))
                                        Text(c.lengthCm?.let { com.toutie.fishing.core.Units.fmtIn(it) } ?: "—", fontWeight = FontWeight.Bold)
                                    }
                                    val line = listOfNotNull(c.released?.let { if (it) "Relâchée" else "Gardée" }, c.place.takeIf { it.isNotBlank() })
                                    if (line.isNotEmpty()) Text(line.joinToString(" · "), fontSize = 13.sp, color = Color(0xFFD5D5DB), modifier = Modifier.padding(top = 3.dp))
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                if (st.lures.isEmpty()) Text("Aucun leurre utilisé à ce spot pour l'instant.", color = muted)
                st.lures.forEach { l ->
                    Column(Modifier.padding(bottom = 10.dp)) {
                        Card {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(48.dp).clip(RoundedCornerShape(11.dp)).background(Color.White)) {
                                    l.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(l.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                                Text("Prises", color = Color(0xFFC4C4CC), modifier = Modifier.weight(1f))
                                Text("${l.catches}", fontWeight = FontWeight.Bold)
                            }
                            HorizontalDivider(Modifier.padding(top = 9.dp), color = Color(0xFF323237))
                            Row(Modifier.fillMaxWidth().padding(top = 9.dp)) {
                                Text("Utilisation", color = Color(0xFFC4C4CC), modifier = Modifier.weight(1f))
                                Text(fmtDuration(l.millis), fontWeight = FontWeight.Bold)
                            }
                            Text(
                                l.perHour?.let { fmtRate(it) } ?: "Rendement disponible après 15 min d'utilisation.",
                                color = if (l.perHour != null) Green else Color(0xFFD5D5DB), modifier = Modifier.padding(top = 9.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Card(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF18181C)).padding(14.dp), content = content)
}

@Composable
private fun SpotFold(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF18181C)).padding(14.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.KeyboardArrowDown else Icons.Filled.ChevronRight, null, tint = Color(0xFFBBBBBB))
        }
        if (open) {
            Spacer(Modifier.height(9.dp))
            content()
        }
    }
}

private fun fmtDayYear(ms: Long): String = SimpleDateFormat("d MMMM yyyy", Locale.FRENCH).format(Date(ms))

@Composable
private fun Kpi(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF18181C)).padding(horizontal = 15.dp, vertical = 10.dp)) {
        Text(value, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Obs(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Text(value, color = Green)
    }
}

/** L'analyse est stockée telle que Sol l'a renvoyée (JSON): on montre seulement les conseils. */
private fun analysisText(raw: String): String =
    runCatching {
            val o = org.json.JSONObject(raw)
            listOf(o.optString("conseils"), o.optString("structure").takeIf { false }.orEmpty())
                .filter { it.isNotBlank() }
                .joinToString("\n")
                .ifBlank { raw }
        }
        .getOrDefault(raw)
