package com.toutie.fishing.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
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

private val LucideFishIcon get() = com.toutie.fishing.feature.home.presentation.component.LucideFish
private val Red = Color(0xFFE53935)
private val Green = Color(0xFF3DDC84)
private val CardBg = Color(0xFF171719)
private val Edge = Color(0xFF303033)
private val Accent = Color(0xFFFF6560)
private val Mut = Color(0xFFBCBCC2)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(viewModel: StatsViewModel = hiltViewModel()) {
    val period by viewModel.period.collectAsState()
    val species by viewModel.species.collectAsState()
    val data by viewModel.data.collectAsState()
    val sol by viewModel.sol.collectAsState()
    val d = data
    val muted = Mut
    var tab by rememberSaveable { mutableStateOf(0) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 15.dp, vertical = 4.dp)) {
        val periods = StatsPeriod.entries
        val speciesOptions = listOf("Toutes les espèces") + (d?.speciesAvailable ?: emptyList())
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            com.toutie.fishing.feature.logbook.catches.component.PrisesSelect(
                periods.map { periodText(it) }, periods.indexOf(period).coerceAtLeast(0), { viewModel.setPeriod(periods[it]) }, Modifier.weight(1f),
            )
            com.toutie.fishing.feature.logbook.catches.component.PrisesSelect(
                speciesOptions, speciesOptions.indexOf(species ?: "Toutes les espèces").coerceAtLeast(0),
                { viewModel.setSpecies(if (it == 0) null else speciesOptions[it]) }, Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 16.dp).drawBehind {
            drawLine(Edge, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height), 1.dp.toPx())
        }) {
            listOf("Bilan", "Horaires", "Leurres", "Conditions").forEachIndexed { i, t ->
                val on = tab == i
                Text(
                    t, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (on) Accent else Color(0xFFB9B9BF), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).clickable { tab = i }.padding(top = 13.dp, bottom = 11.dp).drawBehind {
                        if (on) drawLine(Color(0xFFF33B35), androidx.compose.ui.geometry.Offset(0f, size.height + 11.dp.toPx()), androidx.compose.ui.geometry.Offset(size.width, size.height + 11.dp.toPx()), 3.dp.toPx())
                    },
                )
            }
        }

        if (d == null || d.outings == 0) {
            Text(
                "Aucune session dans cette période. Les statistiques se remplissent avec tes sessions de pêche: temps de chaque leurre, prises, spots, météo.",
                color = muted,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@Column
        }

        when (tab) {
            0 -> BilanTab(d, periodRange(period))
            1 -> HorairesTab(d)
            2 -> LeursTab(d)
            else -> ConditionsTab(d)
        }

        SolButton(sol, viewModel::analyze)
        Spacer(Modifier.height(24.dp))
    }
}

private fun rateShort(r: Double?): String = r?.let { String.format(Locale.FRENCH, "%.1f/h", it) } ?: "—"

private fun plural(n: Int, one: String, many: String) = "$n ${if (n > 1) many else one}"

@Composable
private fun BilanTab(d: StatsData, periodLabel: String) {
    val ratio = if (d.outings > 0) d.outingsWithCatch.toFloat() / d.outings else 0f
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(listOf(Color(0xFF291214), CardBg), start = androidx.compose.ui.geometry.Offset(0f, 0f), end = androidx.compose.ui.geometry.Offset(900f, 300f))).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(100.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val w = 11.dp.toPx()
                val inset = w / 2
                val sz = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
                drawArc(Color(0xFF403034), 0f, 360f, false, androidx.compose.ui.geometry.Offset(inset, inset), sz, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                drawArc(Color(0xFFFF4A43), -90f, 360f * ratio, false, androidx.compose.ui.geometry.Offset(inset, inset), sz, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${Math.round(ratio * 100)} %", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Réussite", fontSize = 11.sp, color = Mut)
            }
        }
        Spacer(Modifier.width(18.dp))
        Column {
            Text(periodLabel, fontSize = 12.sp, color = Mut)
            Text("${plural(d.outingsWithCatch, "sortie", "sorties")} sur ${d.outings} avec prise", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 3.dp))
            Text("${plural(d.harvest.kept, "gardée", "gardées")} · ${plural(d.release.released, "relâchée", "relâchées")}", fontSize = 12.sp, color = Mut)
        }
    }
    Spacer(Modifier.height(10.dp))
    val perHour = if (d.millis > 0) d.fish * 3_600_000.0 / d.millis else null
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Kpi(LucideFishIcon, "${d.fish}", "Prises", Modifier.weight(1f))
        Kpi(Icons.Outlined.Schedule, fmtDuration(d.millis), "Temps pêché", Modifier.weight(1f))
        Kpi(Icons.Outlined.Speed, perHour?.let { String.format(Locale.FRENCH, "%.1f", it) } ?: "–", "Prises/h", Modifier.weight(1f))
    }

    if (d.records.isNotEmpty()) {
        Title("Mes records")
        Panel {
            d.records.forEachIndexed { i, r ->
                Item(
                    r.species, plural(r.count, "prise", "prises"), r.maxCm?.let { com.toutie.fishing.core.Units.fmtIn(it) } ?: "—",
                    r.maxLb?.let { "${trim(it)} lb" } ?: "Non mesuré", first = i == 0,
                    lead = { Icon(Icons.Filled.EmojiEvents, null, tint = Color(0xFFFFC558), modifier = Modifier.size(18.dp)) },
                )
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    if (d.fish > 0) {
        Fold("Récolte et remise à l'eau") {
            val h = d.harvest
            val r = d.release
            Item(
                "Poissons gardés", if (h.weighed > 0) plural(h.weighed, "poisson pesé", "poissons pesés") else "Poids inconnu", "${h.kept}",
                if (h.weighed > 0) String.format(Locale.FRENCH, "%.1f lb mesurée", h.weightLb) else "", first = true,
            )
            val rel = d.releaseBySpecies.filter { it.released > 0 }.joinToString(", ") { "${it.released} ${it.species.lowercase()}" }
            Item("Relâchés", rel.ifBlank { "Aucun" }, r.percent?.let { "$it %" } ?: "—")
            if (d.avgCm != null || d.avgLb != null) {
                Item("Mesures moyennes", "Prises mesurées", d.avgCm?.let { com.toutie.fishing.core.Units.fmtIn(it) } ?: "—", d.avgLb?.let { String.format(Locale.FRENCH, "%.1f lb", it) } ?: "")
            }
        }
    }
    Fold("Détail des sorties") {
        Item("Durée moyenne", "Pauses exclues", fmtDuration(d.avgSessionMs), first = true)
        Item("Sans prise", "Sur ${d.outings} sorties", "${d.outings - d.outingsWithCatch}")
        d.firstCatch.medianMs?.let { m -> Item("Première prise", "Délai médian", fmtDuration(m)) }
        d.fails.worst.firstOrNull()?.let { (cat, g) -> Item(g.name.let { if (cat == "Ciel") "Sous ${it.lowercase()}" else it }, "Sorties sans prise", "${g.emptyOutings} sur ${g.doneOutings}") }
    }
    Fold("Mois et saisons") {
        d.months.forEachIndexed { i, (m, n) ->
            Item(m, if (d.months.size == 1) "Seul mois enregistré" else "", plural(n, "prise", "prises"), first = i == 0)
        }
        d.seasons.forEachIndexed { i, se ->
            Item("Saison ${se.year}–${(se.year + 1) % 100}", "${plural(se.outings, "sortie", "sorties")} · ${fmtDuration(se.millis)}", rateShort(se.perHour), first = d.months.isEmpty() && i == 0)
        }
    }
}

@Composable
private fun HorairesTab(d: StatsData) {
    var hourMode by rememberSaveable { mutableStateOf(0) }
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            listOf("Prises", "Prises/h").forEachIndexed { i, t ->
                Text(
                    t, fontSize = 13.sp, color = if (hourMode == i) Color(0xFFFFD6D6) else Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (hourMode == i) Color(0xFF501E20) else Color(0xFF242426)).clickable { hourMode = i }.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        if (hourMode == 0) {
            Bars(d.hours.map { "${it.first}h" to it.second.toDouble() }, highlightTop = false)
        } else {
            val rates = d.hourRates.associate { it.hour to it.perHour }
            Bars((0..22 step 2).map { h -> "${h}h" to (rates[h] ?: 0.0) }, highlightTop = false, fmt = { String.format(Locale.FRENCH, "%.1f", it) })
        }
        Text("Heure de début · Tranches de 2 h", fontSize = 12.sp, color = Mut, modifier = Modifier.padding(top = 8.dp))
    }
    Title("Temps de pêche réel")
    Panel {
        d.hourRates.forEachIndexed { i, r ->
            Item("${r.hour} h – ${r.hour + 2} h", "${plural(r.catches, "prise", "prises")} · ${fmtDuration(r.millis)}", rateShort(r.perHour), first = i == 0)
        }
    }
    Text("Le rendement apparaît dès 15 min de pêche, pauses exclues.", fontSize = 12.sp, color = Mut, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
}

@Composable
private fun LeursTab(d: StatsData) {
    Title("Leurres · prises/h")
    Panel {
        d.lures.forEachIndexed { i, l ->
            Item(
                l.name.ifBlank { l.title }, listOf(l.brand, l.sub).filter { it.isNotBlank() }.joinToString(" · "),
                rateShort(l.perHour), "${plural(l.catches, "prise", "prises")} · ${fmtDuration(l.millis)}", first = i == 0,
                lead = l.photoPath?.let { path ->
                    {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(11.dp)).background(Color.White)) {
                            AsyncImage(File(path), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                    }
                },
            )
        }
    }
    Text("— Rendement affiché dès 15 min d'utilisation", fontSize = 12.sp, color = Mut, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
    if (d.lureSpecies.isNotEmpty()) {
        Title("Prises par espèce")
        Panel { d.lureSpecies.forEachIndexed { i, r -> Item(r.species, r.label, plural(r.count, "prise", "prises"), first = i == 0) } }
    }
    Spacer(Modifier.height(14.dp))
    val ls = d.lossStats
    Fold("Pertes et rachats") {
        Item("Pertes sur la période", "Tous les leurres", "${ls.total}", first = true)
        ls.rebuy.take(5).forEach { r -> Item(r.title, "À surveiller", if (r.stock == 0) "plus en stock" else "${r.stock} restant${if (r.stock > 1) "s" else ""}") }
    }
}

@Composable
private fun GroupsOf(list: List<StatGroup>) {
    list.forEachIndexed { i, g ->
        Item(
            g.name, "${plural(g.outings, "sortie", "sorties")} · ${fmtDuration(g.millis)}", rateShort(g.perHour),
            if (g.perHour == null) "Moins de 15 min" else "", first = i == 0,
        )
    }
}

@Composable
private fun ConditionsTab(d: StatsData) {
    Title("Mes spots")
    Panel {
        d.spots.forEachIndexed { i, g ->
            Item(g.name, "${plural(g.catches, "prise", "prises")} · ${fmtDuration(g.millis)}", rateShort(g.perHour), if (g.perHour == null) "Moins de 15 min" else "", first = i == 0)
        }
    }
    Title("Météo · prises/h")
    Panel { GroupsOf(d.skies) }
    Spacer(Modifier.height(10.dp))
    Fold("Température") { GroupsOf(d.temps) }
    Fold("Vent") { GroupsOf(d.winds) }
    Fold("Pression") { GroupsOf(d.pressures) }
}

@Composable
private fun SolButton(sol: SolStatsUi, onAnalyze: () -> Unit) {
    Button(
        onClick = onAnalyze, enabled = !sol.loading, modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFDC302E), contentColor = Color.White),
        shape = RoundedCornerShape(14.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 13.dp),
    ) {
        if (sol.loading) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Toutie analyse…", fontWeight = FontWeight.SemiBold)
        } else {
            Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Analyser avec Toutie", fontWeight = FontWeight.SemiBold)
        }
    }
    sol.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(12.dp, 12.dp)) }
    sol.result?.let { r ->
        Column(Modifier.padding(horizontal = 4.dp, vertical = 12.dp)) {
            if (r.summary.isNotBlank()) Text(r.summary, fontSize = 13.sp, color = Color(0xFFDDDDDD))
            r.findings.forEach { f -> Text(f.text, fontSize = 13.sp, color = Color(0xFFDDDDDD), modifier = Modifier.padding(top = 6.dp)) }
            if (r.toTry.isNotEmpty()) r.toTry.forEach { Text("• $it", fontSize = 13.sp, color = Color(0xFFDDDDDD), modifier = Modifier.padding(top = 4.dp)) }
            if (r.limits.isNotBlank()) Text(r.limits, fontSize = 12.sp, color = Mut, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun trim(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.FRENCH, "%.1f", v)


@Composable
private fun Title(t: String) {
    Text(t, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 1.dp, top = 19.dp, bottom = 11.dp))
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(CardBg).padding(14.dp), content = content)
}

@Composable
private fun Fold(title: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(17.dp)).background(CardBg).padding(14.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("›", fontSize = 20.sp, color = Color(0xFFAAAAAA), modifier = Modifier.rotate(if (open) 90f else 0f))
        }
        if (open) {
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun Item(
    title: String, sub: String, right: String, rightSub: String = "", first: Boolean = false,
    rightColor: Color = Color.White, lead: (@Composable () -> Unit)? = null,
) {
    if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(Edge))
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { lead(); Spacer(Modifier.width(9.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = Mut, modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.width(9.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(right, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = rightColor)
            if (rightSub.isNotBlank()) Text(rightSub, fontSize = 12.sp, color = Mut)
        }
    }
}

@Composable
private fun GroupItem(g: StatGroup, first: Boolean) {
    Item(
        g.name,
        "${g.outings} sortie(s) · ${g.catches} prise(s) · ${fmtDuration(g.millis)}" + if (g.emptyOutings > 0) " · ${g.emptyOutings} sans prise" else "",
        fmtRate(g.perHour), first = first, rightColor = if (g.perHour != null) Green else Mut,
    )
}

@Composable
private fun Kpi(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(CardBg).padding(vertical = 12.dp, horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Color(0xFFFF625C), modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(5.dp))
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = Mut)
    }
}

private fun seasonShort(): String {
    val y = java.util.Calendar.getInstance().apply { timeInMillis = seasonStart(System.currentTimeMillis()) }.get(java.util.Calendar.YEAR)
    return "$y–${(y + 1) % 100}"
}

private fun periodText(p: StatsPeriod) = if (p == StatsPeriod.SEASON) "Saison ${seasonShort()}" else p.label

private fun periodRange(p: StatsPeriod): String {
    val y = java.util.Calendar.getInstance().apply { timeInMillis = seasonStart(System.currentTimeMillis()) }.get(java.util.Calendar.YEAR)
    return when (p) {
        StatsPeriod.SEASON -> "Du 1er avril $y au 31 mars ${y + 1}"
        StatsPeriod.DAYS30 -> "Les 30 derniers jours"
        StatsPeriod.ALL -> "Historique"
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
                Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(6.dp)).background(if (strong) Color(0xFFFF514A) else Color(0xFFFF514A).copy(alpha = 0.35f)))
                Spacer(Modifier.height(4.dp))
                Text(label, fontSize = 10.sp, color = Mut, maxLines = 1)
            }
        }
    }
}
