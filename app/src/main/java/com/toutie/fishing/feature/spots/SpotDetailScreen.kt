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
            Text(sp.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Edit, "Modifier", tint = Red, modifier = Modifier.size(24.dp).clickable { editing = true })
            Spacer(Modifier.width(14.dp))
            Icon(
                if (sp.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                "Favori",
                tint = if (sp.favorite) Color(0xFFFFC107) else muted,
                modifier = Modifier.size(26.dp).clickable { viewModel.toggleFavorite() },
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF22242B))) {
            firstPhoto(sp.photos)?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        val sub = listOf(sp.waterType, sp.species.split(",").filter { it.isNotBlank() }.joinToString(", ")).filter { it.isNotBlank() }
        if (sub.isNotEmpty()) Text(sub.joinToString(" · "), fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Aperçu", "Historique", "Leurres").forEachIndexed { i, t ->
                FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(t) })
            }
            FilterChip(selected = false, onClick = {}, enabled = false, label = { Text("Deeper") })
        }
        Spacer(Modifier.height(12.dp))

        when (tab) {
            0 -> {
                val perHour = if (st.millis >= com.toutie.fishing.feature.stats.MIN_MS) st.fish * 3_600_000.0 / st.millis else null
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Kpi("${st.fish}", "Prises", Modifier.weight(1f))
                    Kpi(fmtDuration(st.millis), "Temps de pêche", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Kpi(perHour?.let { String.format(Locale.FRENCH, "%.1f/h", it) } ?: "—", "Rendement", Modifier.weight(1f))
                    Kpi(st.records.mapNotNull { it.maxCm }.maxOrNull()?.let { "${if (it % 1.0 == 0.0) it.toInt() else it} cm" } ?: "—", "Record", Modifier.weight(1f))
                }
                Text("Caractéristiques", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                listOf("Courant" to sp.current, "Clarté" to sp.clarity, "Largeur" to sp.width.let { if (it.isNotBlank()) "$it m" else "" }).forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text(k, color = muted, modifier = Modifier.weight(1f))
                        Text(v.ifBlank { "—" }, fontWeight = FontWeight.Medium)
                    }
                }
                if (sp.structure.isNotBlank()) {
                    Text("Fond / structure", color = muted, modifier = Modifier.padding(top = 5.dp))
                    Text(sp.structure, fontSize = 14.sp)
                }
                Text("Mes notes", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                var notes by rememberSaveable(sp.id, sp.notes) { mutableStateOf(sp.notes) }
                androidx.compose.material3.OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    placeholder = { Text("Ex.: la truite sort au coucher du soleil, approcher par la gauche…") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (notes.trim() != sp.notes.trim()) {
                    Button(onClick = { viewModel.saveNotes(notes) }, modifier = Modifier.padding(top = 8.dp)) { Text("Enregistrer la note") }
                }
                if (sp.analysis.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AutoAwesome, null, tint = Red, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Analyse de Sol", fontWeight = FontWeight.Bold)
                        }
                        Text(analysisText(sp.analysis), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                Text("Meilleures conditions observées", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                val topSky = st.skies.firstOrNull { it.perHour != null }
                val topRate = st.hourRates.mapNotNull { r -> r.perHour?.let { r to it } }.maxByOrNull { it.second }
                val topHour = if (topRate != null) null else st.hours.maxByOrNull { it.second }?.takeIf { st.fish >= 5 && it.second > 0 }
                if (topSky == null && topHour == null && topRate == null) {
                    Text("Pas encore assez de données (il faut au moins 15 min de pêche par condition et 5 prises pour l'heure).", color = muted, fontSize = 13.sp)
                }
                topSky?.let { Obs(it.name, fmtRate(it.perHour)) }
                topRate?.let { (r, v) -> Obs("${r.hour} h à ${r.hour + 2} h", fmtRate(v)) }
                topHour?.let { Obs("${it.first} h à ${it.first + 2} h", "${it.second} prise(s) sur ${st.fish}") }
            }
            1 -> {
                if (det.outings.isEmpty()) Text("Aucune sortie à ce spot pour l'instant.", color = muted)
                det.outings.forEach { o ->
                    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp)) {
                        Row {
                            Text(fmtDay(o.session.startedAt), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(fmtDuration(o.millis), color = muted, fontSize = 13.sp)
                        }
                        val meta = listOfNotNull(o.session.sky.takeIf { it.isNotBlank() }, o.session.tempC?.let { "${it.toInt()} °C" }, o.session.windKmh?.let { "vent ${it.toInt()} km/h" })
                        if (meta.isNotEmpty()) Text(meta.joinToString(" · "), fontSize = 12.sp, color = muted)
                        if (o.catches.isEmpty()) {
                            Text("Sortie sans prise", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                        } else {
                            o.catches.forEach { c ->
                                val line = listOfNotNull(c.species, c.lengthCm?.let { "${if (it % 1.0 == 0.0) it.toInt() else it} cm" }, c.released?.let { if (it) "relâchée" else "gardée" }, c.place.takeIf { it.isNotBlank() })
                                Text(line.joinToString(" · "), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
            2 -> {
                if (st.lures.isEmpty()) Text("Aucun leurre utilisé à ce spot pour l'instant.", color = muted)
                st.lures.forEach { l ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)) {
                            l.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(l.title, fontWeight = FontWeight.Bold)
                            Text(listOf(l.sub, "${l.catches} prise(s)", fmtDuration(l.millis)).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 12.sp, color = muted)
                            Text(fmtRate(l.perHour), fontSize = 13.sp, color = if (l.perHour != null) Green else muted)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Commencer à pêcher ici", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Kpi(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(CardBg).padding(16.dp)) {
        Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold)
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
