package com.toutie.fishing.feature.stats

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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import java.io.File
import java.util.Locale

private val Red = Color(0xFFE53935)
private val Green = Color(0xFF3DDC84)
private val CardBg = Color(0xFF16171C)
private val Edge = Color(0xFF2A2C33)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(viewModel: StatsViewModel = hiltViewModel()) {
    val period by viewModel.period.collectAsState()
    val species by viewModel.species.collectAsState()
    val data by viewModel.data.collectAsState()
    val sol by viewModel.sol.collectAsState()
    val d = data
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatsPeriod.entries.forEach { p ->
                FilterChip(selected = p == period, onClick = { viewModel.setPeriod(p) }, label = { Text(p.label) })
            }
        }
        Spacer(Modifier.height(10.dp))
        var open by remember { mutableStateOf(false) }
        Box {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).border(1.dp, Edge, RoundedCornerShape(24.dp))
                    .clickable { open = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(species ?: "Toutes les espèces", Modifier.weight(1f))
                Icon(Icons.Filled.ExpandMore, null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("Toutes les espèces") }, onClick = { viewModel.setSpecies(null); open = false })
                (d?.speciesAvailable ?: emptyList()).forEach { s ->
                    DropdownMenuItem(text = { Text(s) }, onClick = { viewModel.setSpecies(s); open = false })
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (d == null || d.outings == 0) {
            Text(
                "Aucune session dans cette période. Les statistiques se remplissent avec tes sessions de pêche: temps de chaque leurre, prises, spots, météo.",
                color = muted,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@Column
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Kpi("${d.fish}", "Poissons capturés", Modifier.weight(1f))
            Kpi("${d.outings}", "Sorties de pêche", Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Kpi(fmtDuration(d.millis), "Temps de pêche", Modifier.weight(1f))
            Kpi("${d.outingsWithCatch}", "Sorties avec prises", Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        val extra =
            listOfNotNull(
                "Sortie moyenne ${fmtDuration(d.avgSessionMs)}",
                "${d.outings - d.outingsWithCatch} sortie(s) sans prise",
                d.avgCm?.let { "Longueur moyenne ${com.toutie.fishing.core.Units.fmtIn(it)}" },
                d.avgLb?.let { String.format(Locale.FRENCH, "Poids moyen %.1f lb", it) },
            )
        Text(extra.joinToString(" · "), fontSize = 12.sp, color = muted)

        if (d.months.isNotEmpty()) {
            Title("Prises par mois")
            Bars(d.months.map { it.first to it.second.toDouble() }, highlightTop = false)
        }

        if (d.records.isNotEmpty()) {
            Title("Mes records")
            d.records.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.EmojiEvents, null, tint = Color(0xFFFFC107), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.species, fontWeight = FontWeight.Bold)
                        Text("${r.count} prise(s)", fontSize = 12.sp, color = muted)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(r.maxCm?.let { com.toutie.fishing.core.Units.fmtIn(it) } ?: "—", fontWeight = FontWeight.Bold)
                        Text(r.maxLb?.let { "${trim(it)} lb" } ?: "—", fontSize = 12.sp, color = muted)
                    }
                }
            }
        }

        if (d.lures.isNotEmpty()) {
            Title("Mes leurres")
            Text("Classés par prises par heure d'usage. Moins de 15 min d'usage: pas de taux.", fontSize = 12.sp, color = muted)
            Spacer(Modifier.height(8.dp))
            d.lures.forEach { l ->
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

        if (d.seasons.isNotEmpty()) {
            Title("Saison par saison")
            Text("Une saison va du 1er avril au 31 mars.", fontSize = 12.sp, color = muted)
            Spacer(Modifier.height(8.dp))
            d.seasons.forEachIndexed { i, se ->
                val prev = d.seasons.getOrNull(i + 1)
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Saison ${se.year}", fontWeight = FontWeight.Bold)
                        Text(fmtRate(se.perHour), color = if (se.perHour != null) Green else muted)
                    }
                    Text(
                        "${se.outings} sortie(s) · ${se.catches} prise(s) · ${fmtDuration(se.millis)}",
                        fontSize = 12.sp, color = muted,
                    )
                    Text(
                        "Gardés: ${se.kept}" + if (se.keptLb > 0) " · ${trim(se.keptLb)} lb" else "",
                        fontSize = 12.sp, color = muted,
                    )
                    if (prev != null && se.perHour != null && prev.perHour != null) {
                        val diff = se.perHour!! - prev.perHour!!
                        Text(
                            "Par rapport à ${prev.year}: ${if (diff >= 0) "+" else "−"}${trim(kotlin.math.abs(diff))} prises/h",
                            fontSize = 12.sp, color = if (diff >= 0) Green else muted,
                        )
                    } else if (prev != null) {
                        Text("Par rapport à ${prev.year}: données insuffisantes", fontSize = 12.sp, color = muted)
                    }
                }
            }
        }

        if (d.spots.isNotEmpty()) {
            Title("Mes spots")
            d.spots.forEach { GroupRow(it) }
        }
        if (d.skies.isNotEmpty()) {
            Title("Selon le ciel")
            d.skies.forEach { GroupRow(it) }
        }
        if (d.firstCatch.waits.isNotEmpty() || d.firstCatch.noCatch > 0) {
            val f = d.firstCatch
            Title("Avant la première prise")
            Text("Temps de pêche avant la première prise de chaque sortie, pauses retirées.", fontSize = 12.sp, color = muted)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp)) {
                if (f.waits.isNotEmpty()) {
                    Text("Habituellement: ${fmtDuration(f.medianMs!!)}", fontWeight = FontWeight.Bold)
                    Text("Moyenne ${fmtDuration(f.avgMs!!)} · meilleure ${fmtDuration(f.bestMs!!)} · sur ${f.waits.size} sortie(s)", fontSize = 12.sp, color = muted)
                }
                Text(
                    "${f.noCatch} sortie(s) sans aucune prise" + if (f.skipped > 0) " · ${f.skipped} ignorée(s) (pauses non enregistrées)" else "",
                    fontSize = 12.sp, color = muted,
                )
            }
        }
        if (d.lossStats.total > 0 || d.lossStats.rebuy.isNotEmpty()) {
            val ls = d.lossStats
            Title("Pertes et rachats")
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp)) {
                if (ls.total > 0) {
                    Text("${ls.total} leurre(s) perdu(s) sur la période", fontWeight = FontWeight.Bold)
                    ls.bySpot.take(3).forEach { (n, k) -> Text("Spot · $n: $k perdu(s)", fontSize = 13.sp) }
                    ls.byLure.take(3).forEach { (n, k) -> Text("Leurre · $n: $k perdu(s)", fontSize = 13.sp) }
                } else {
                    Text("Aucun leurre perdu sur la période", fontWeight = FontWeight.Bold)
                }
                if (ls.rebuy.isNotEmpty()) {
                    Text("À envisager de racheter:", fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 8.dp))
                    ls.rebuy.take(5).forEach { r ->
                        Text(
                            "${r.title} · " + (if (r.stock == 0) "plus en stock" else "il t'en reste ${r.stock}") +
                                " · ${r.catches} prise(s)" + if (r.lostEver > 0) " · ${r.lostEver} perdu(s) en tout" else "",
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        if (d.fails.done > 0) {
            val f = d.fails
            Title("Sorties sans prise")
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp)) {
                Text("${f.empty} sortie(s) sur ${f.done} sans aucune prise (${(f.empty * 100.0 / f.done).toInt()} %)", fontWeight = FontWeight.Bold)
                if (f.worst.isNotEmpty()) {
                    Text("Là où ça arrive le plus (2 sorties ou plus):", fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 6.dp))
                    f.worst.forEach { (cat, g) ->
                        Text("$cat · ${g.name}: ${g.emptyOutings} sur ${g.doneOutings} sans prise", fontSize = 13.sp)
                    }
                } else {
                    Text("Pas assez de sorties pour voir un motif.", fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (d.combos.isNotEmpty()) {
            Title("Canne + leurre")
            Text("Classées par prises par heure. Moins de 15 min d'usage: pas de taux.", fontSize = 12.sp, color = muted)
            Spacer(Modifier.height(8.dp))
            d.combos.forEach { GroupRow(it) }
        }
        if (d.temps.isNotEmpty()) {
            Title("Selon la température")
            d.temps.forEach { GroupRow(it) }
        }
        if (d.winds.isNotEmpty()) {
            Title("Selon le vent")
            d.winds.forEach { GroupRow(it) }
        }
        if (d.pressures.isNotEmpty()) {
            Title("Selon la pression")
            d.pressures.forEach { GroupRow(it) }
        }
        if (d.rods.isNotEmpty()) {
            Title("Mes cannes")
            d.rods.forEach { GroupRow(it) }
        }
        if (d.fish > 0) {
            Title("Selon l'heure")
            var hourMode by rememberSaveable { mutableStateOf(0) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                FilterChip(selected = hourMode == 0, onClick = { hourMode = 0 }, label = { Text("Nombre de prises") })
                FilterChip(selected = hourMode == 1, onClick = { hourMode = 1 }, label = { Text("Prises/h") })
            }
            if (hourMode == 0) {
                Bars(d.hours.map { "${it.first}h" to it.second.toDouble() }, highlightTop = true)
            } else {
                // Rendement réel: prises ÷ temps réellement pêché dans la tranche (pauses retirées). Sous 15 min: pas de barre.
                val rates = d.hourRates.associate { it.hour to it.perHour }
                Bars(
                    (0..22 step 2).map { h -> "${h}h" to (rates[h] ?: 0.0) },
                    highlightTop = true,
                    fmt = { String.format(java.util.Locale.FRENCH, "%.1f", it) },
                )
            }
        }
        if (d.fish > 0) {
            Title("Récolte (poissons gardés)")
            val h = d.harvest
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp)) {
                Text("${h.kept} gardé(s)", fontWeight = FontWeight.Bold)
                Text(
                    if (h.weighed > 0) String.format(java.util.Locale.FRENCH, "%.1f lb · %d pesé(s) sur %d", h.weightLb, h.weighed, h.kept)
                    else "Aucun poids noté sur les poissons gardés",
                    fontSize = 12.sp,
                    color = muted,
                )
                h.perOuting?.let { Text(String.format(java.util.Locale.FRENCH, "%.1f gardé(s) par sortie", it), fontSize = 12.sp, color = muted) }
                if (d.release.unknown > 0) Text("Les prises sans statut « gardée » cochée ne sont pas comptées.", fontSize = 12.sp, color = muted)
            }
            h.bySpecies.takeIf { it.size > 1 }?.forEach { sp ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).padding(horizontal = 4.dp)) {
                    Text(sp.name, modifier = Modifier.weight(1f))
                    Text("${sp.kept} gardé(s)" + if (sp.weighed > 0) String.format(java.util.Locale.FRENCH, " · %.1f lb", sp.weightLb) else "", fontSize = 12.sp, color = muted)
                }
            }
            if (h.bySpot.isNotEmpty()) {
                Text("Spots les plus productifs pour la récolte", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
                h.bySpot.take(5).forEach { sp ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).padding(horizontal = 4.dp)) {
                        Text(sp.name, modifier = Modifier.weight(1f))
                        Text("${sp.kept} gardé(s)" + if (sp.weighed > 0) String.format(java.util.Locale.FRENCH, " · %.1f lb", sp.weightLb) else "", fontSize = 12.sp, color = muted)
                    }
                }
            }
            Title("Remise à l'eau")
            val r = d.release
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp)) {
                Text(r.percent?.let { "$it % remises à l'eau" } ?: "Statut non renseigné", fontWeight = FontWeight.Bold)
                Text("${r.released} relâchée(s) · ${r.kept} gardée(s) · ${r.unknown} non renseignée(s)", fontSize = 12.sp, color = muted)
                if (r.unknown > 0) Text("Les prises non renseignées ne comptent pas dans le pourcentage.", fontSize = 12.sp, color = muted)
            }
            if (d.releaseBySpecies.size > 1) {
                d.releaseBySpecies.forEach { sp ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).padding(horizontal = 4.dp)) {
                        Text(sp.species, modifier = Modifier.weight(1f))
                        Text((sp.percent?.let { "$it %" } ?: "—") + " · ${sp.released}/${sp.known}", fontSize = 12.sp, color = muted)
                    }
                }
            }
        }
        if (d.hourRates.isNotEmpty()) {
            Title("Détail du rendement par tranche")
            Text(
                "Prises par heure de pêche réelle (pauses retirées). En dessous de 15 min dans une tranche, pas de taux.",
                fontSize = 12.sp,
                color = muted,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            val best = d.hourRates.mapNotNull { r -> r.perHour?.let { r to it } }.maxByOrNull { it.second }?.first
            d.hourRates.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${r.hour} h – ${r.hour + 2} h" + if (r == best) "  ★" else "", fontWeight = FontWeight.Bold)
                        Text("${r.catches} prise(s) · ${fmtDuration(r.millis)} de pêche", fontSize = 12.sp, color = muted)
                    }
                    Text(fmtRate(r.perHour), fontSize = 12.sp, color = if (r.perHour != null) Green else muted)
                }
            }
            if (d.hourSessionsSkipped > 0) {
                Text(
                    "${d.hourSessionsSkipped} sortie(s) faites avant l'enregistrement des pauses ne sont pas comptées ici.",
                    fontSize = 12.sp,
                    color = muted,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).border(1.dp, Edge, RoundedCornerShape(16.dp)).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, null, tint = Red, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Analyse de mes résultats par Sol", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Sol lit tes vrais résultats (pas la théorie) et tient compte du nombre de sorties et du temps de pêche avant de conclure.",
                fontSize = 12.sp,
                color = muted,
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = viewModel::analyze, enabled = !sol.loading, modifier = Modifier.fillMaxWidth()) {
                if (sol.loading) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Sol analyse…")
                } else {
                    Text("Analyser mes statistiques")
                }
            }
            sol.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            sol.result?.let { r ->
                Spacer(Modifier.height(12.dp))
                if (r.summary.isNotBlank()) Text(r.summary, fontSize = 14.sp)
                r.findings.forEach { f ->
                    Column(Modifier.padding(top = 8.dp)) {
                        Text(f.text, fontSize = 13.sp)
                        if (f.reliability.isNotBlank()) Text("Fiabilité: ${f.reliability}", fontSize = 11.sp, color = muted)
                    }
                }
                if (r.toTry.isNotEmpty()) {
                    Text("À essayer", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                    r.toTry.forEach { Text("• $it", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
                }
                if (r.limits.isNotBlank()) Text(r.limits, fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 12.dp))
                Text("Estimation de l'IA à partir de tes données, pas une certitude.", fontSize = 11.sp, color = muted, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

private fun trim(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.FRENCH, "%.1f", v)

@Composable
private fun Title(t: String) {
    Spacer(Modifier.height(20.dp))
    Text(t, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Kpi(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(CardBg).padding(16.dp)) {
        Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GroupRow(g: StatGroup) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(CardBg).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(g.name, fontWeight = FontWeight.Bold)
            Text("${g.outings} sortie(s) · ${g.catches} prise(s) · ${fmtDuration(g.millis)}" + if (g.emptyOutings > 0) " · ${g.emptyOutings} sans prise" else "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(fmtRate(g.perHour), fontSize = 12.sp, color = if (g.perHour != null) Green else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Bars(items: List<Pair<String, Double>>, highlightTop: Boolean, fmt: (Double) -> String = { it.toInt().toString() }) {
    val max = (items.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1e-9)
    Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        items.forEach { (label, n) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Text(if (n > 0) fmt(n) else "", fontSize = 11.sp)
                val h = if (n <= 0.0) 2.dp else (96.dp * (n / max).toFloat()).coerceAtLeast(6.dp)
                val strong = !highlightTop || n * 2 >= max
                Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(6.dp)).background(if (strong) Red else Red.copy(alpha = 0.35f)))
                Spacer(Modifier.height(4.dp))
                Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
