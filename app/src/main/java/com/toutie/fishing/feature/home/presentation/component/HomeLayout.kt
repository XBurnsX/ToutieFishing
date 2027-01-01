package com.toutie.fishing.feature.home.presentation.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.SetMeal
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.toutie.fishing.core.Units
import com.toutie.fishing.core.firebase.firestore.domain.model.Logbook
import com.toutie.fishing.core.local.db.LureLossEntity
import com.toutie.fishing.core.local.db.SessionCatchEntity
import com.toutie.fishing.core.local.db.SessionEntity
import com.toutie.fishing.feature.home.domain.model.Weather
import com.toutie.fishing.feature.home.presentation.util.getWeatherIcon
import com.toutie.fishing.feature.score.ScoreBand
import com.toutie.fishing.feature.score.ScoreDetails
import com.toutie.fishing.feature.score.ScoreResult
import com.toutie.fishing.feature.score.color
import com.toutie.fishing.feature.stats.StatGroup
import com.toutie.fishing.feature.stats.fishingMs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Hameçon barré d'un X (le dessin de la maquette): leurre perdu. */
private val LostLureIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("LostLure", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            pathData =
                androidx.compose.ui.graphics.vector.PathParser()
                    .parsePathString("M14 4a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M16 6v9a6 6 0 0 1-12 0v-3l4 4m11-6 4 4m0-4-4 4")
                    .toNodes(),
            fill = null,
            stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
        .build()
}

/** Icône poisson de la maquette (contour, style lucide). */
internal val LucideFish: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    val b = androidx.compose.ui.graphics.vector.ImageVector.Builder("Fish", 24.dp, 24.dp, 24f, 24f)
    listOf(
            "M6.5 12c.94-3.46 4.94-6 8.5-6 3.56 0 6.06 2.54 7 6-.94 3.47-3.44 6-7 6s-7.56-2.53-8.5-6Z",
            "M18 12v.5",
            "M16 17.93a9.77 9.77 0 0 1 0-11.86",
            "M7 10.67C7 8 5.58 5.97 2.73 5.5c-1 1.5-1 5 .23 6.5-1.24 1.5-1.24 5-.23 6.5C5.58 18.03 7 16 7 13.33",
            "M10.46 7.26C10.2 5.88 9.17 4.24 8 3h5.8a2 2 0 0 1 1.98 1.67l.23 1.4",
            "m16.01 17.93-.23 1.4A2 2 0 0 1 13.8 21H9.5a5.96 5.96 0 0 0 1.49-3.98",
        )
        .forEach { d ->
            b.addPath(
                pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
            )
        }
    b.build()
}

private val PanelBg = Color(0xFF171717)
private val Muted = Color(0xFFBBBBBB)
private val AccentRed = Color(0xFFE53834)

/** Cadran compact: demi-cercle rouge/orange/jaune/vert, aiguille, score au centre. */
@Composable
private fun MiniGauge(score: Int, modifier: Modifier = Modifier) {
    val band = ScoreBand.of(score)
    Box(modifier.aspectRatio(166f / 106f), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(166f / 106f)) {
            val stroke = size.width * 13f / 166f
            val diameter = size.width - stroke
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            val gap = 1.5f
            fun arc(from: Int, to: Int, c: Color) =
                drawArc(c, 180f + from * 1.8f + gap, (to - from) * 1.8f - 2 * gap, false, topLeft, Size(diameter, diameter), style = Stroke(stroke, cap = StrokeCap.Butt))
            arc(0, 30, ScoreBand.BAD.color())
            arc(30, 50, ScoreBand.WEAK.color())
            arc(50, 70, ScoreBand.OK.color())
            arc(70, 100, ScoreBand.GOOD.color())
            val cx = size.width / 2f
            val cy = topLeft.y + diameter / 2f
            val a = Math.toRadians(180.0 + score.coerceIn(0, 100) * 1.8)
            val inner = diameter / 2f - stroke - 2f
            val outer = diameter / 2f + stroke / 2f
            drawLine(Color.White, Offset(cx + (inner * cos(a)).toFloat(), cy + (inner * sin(a)).toFloat()), Offset(cx + (outer * cos(a)).toFloat(), cy + (outer * sin(a)).toFloat()), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$score", fontSize = 38.sp, fontWeight = FontWeight.Bold, color = band.color())
            Text("sur 100", fontSize = 11.sp, color = Muted)
        }
    }
}

/** Panneau: score de pêche (touche pour le détail) + météo (touche pour les prévisions) + vent/pression/précip./humidité. */
@Composable
fun HomePanel(
    result: ScoreResult?,
    scoreLoading: Boolean,
    weather: Weather?,
    city: String?,
    modifier: Modifier = Modifier,
) {
    var scoreOpen by rememberSaveable { mutableStateOf(false) }
    var weatherOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(PanelBg)) {
        Column(Modifier.fillMaxWidth().clickable { scoreOpen = !scoreOpen }.padding(horizontal = 14.dp, vertical = 16.dp)) {
            if (result == null) {
                Text(if (scoreLoading) "Calcul du score en cours…" else "Score indisponible (position ou réseau)", color = Muted, modifier = Modifier.padding(vertical = 14.dp))
            } else {
                val now = result.now
                val band = ScoreBand.of(now.total)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    MiniGauge(now.total, Modifier.weight(0.44f))
                    Column(Modifier.weight(0.56f)) {
                        Text("Score de pêche", fontSize = 12.sp, color = Muted)
                        Text("Truite mouchetée", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp, bottom = 5.dp))
                        Text(band.label, color = band.color(), fontWeight = FontWeight.SemiBold)
                        Text("Eau estimée à ${now.waterTempC.roundToInt()} °C", fontSize = 12.sp, color = Muted)
                    }
                }
                if (scoreOpen) {
                    Text(
                        "Le score concerne la truite mouchetée${city?.let { " à $it" } ?: ""}. La température de l'eau est une estimation.",
                        fontSize = 13.sp,
                        color = Color(0xFFCACACA),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    ScoreDetails(result)
                }
            }
        }

        val cur = weather?.current
        val max = weather?.daily?.temperature2mMax?.firstOrNull()
        val min = weather?.daily?.temperature2mMin?.firstOrNull()
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Color(0xFF9E0920), Color(0xFF720014))))
                .clickable { weatherOpen = !weatherOpen }
                .padding(horizontal = 15.dp, vertical = 13.dp)
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (cur?.weatherCode != null) {
                        Icon(painterResource(getWeatherIcon(cur.weatherCode, cur.isDay ?: true)), cur.weatherCode.description, Modifier.size(26.dp))
                    }
                    Text(cur?.temperature2m?.roundToInt()?.let { "$it °C" } ?: "N/A", fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                    Text(cur?.weatherCode?.description ?: "", fontSize = 14.sp)
                    Spacer(Modifier.weight(1f))
                    if (max != null && min != null) {
                        Text("↑ ${max.roundToInt()}°   ↓ ${min.roundToInt()}°", fontSize = 12.sp, color = Color(0xFFFFDADE))
                    }
                    Icon(if (weatherOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, Modifier.size(20.dp))
                }
                if (weatherOpen) {
                    val date = SimpleDateFormat("d MMMM", Locale.CANADA_FRENCH).format(Date())
                    Text(
                        listOfNotNull(city, date).joinToString(" · ") +
                            if (max != null && min != null) "\nTempérature de l'air de ${min.roundToInt()} °C à ${max.roundToInt()} °C." else "",
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                    )
                    WeatherHourlyForecast(hourly = weather?.hourly)
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Color(0x38FFFFFF))
                    WeatherDailyForecast(daily = weather?.daily)
                }
                HorizontalDivider(Modifier.padding(top = 11.dp), color = Color(0x38FFFFFF))
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Metric("Vent", cur?.windSpeed10m?.roundToInt()?.let { "$it km/h" } ?: "N/A")
                    Metric("Pression", cur?.pressureMsl?.roundToInt()?.let { "$it hPa" } ?: "N/A")
                    Metric("Précip.", cur?.precipitation?.let { "${trim(it)} mm" } ?: "N/A")
                    Metric("Humidité", cur?.relativeHumidity2m?.let { "$it %" } ?: "N/A")
                }
            }
        }
    }
}

private fun trim(d: Double): String = if (d % 1.0 == 0.0) d.toInt().toString() else String.format(Locale.FRENCH, "%.1f", d)

@Composable
private fun Metric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 12.sp, color = Color(0xFFFFDADE))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp))
    }
}

/** « Ma pêche »: période au choix + prises, prises/h, leurres perdus, poids total. */
@Composable
fun HomeFishing(
    logbooks: List<Logbook?>?,
    catches: List<SessionCatchEntity>,
    sessions: List<SessionEntity>,
    losses: List<LureLossEntity>,
    modifier: Modifier = Modifier,
) {
    var range by rememberSaveable { mutableStateOf(TimeRange.THIS_WEEK) }
    var menu by rememberSaveable { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val cutoff = rangeCutoff(range)
    val old = logbooks.filterByRange(range)?.filterNotNull().orEmpty()
    val mine = catches.filter { it.at >= cutoff }
    val total = old.sumOf { it.jumlahIkan ?: 0 } + mine.size
    // Prises/h: seulement les sorties de la période et leurs prises (le « + » n'a pas de durée).
    val periodSessions = sessions.filter { it.startedAt >= cutoff }
    val ids = periodSessions.map { it.id }.toSet()
    val rate =
        StatGroup("", periodSessions.size, catches.count { it.sessionId in ids }, periodSessions.sumOf { fishingMs(it, now) }).perHour
    val lost = losses.count { it.at >= cutoff }
    // L'ancien journal garde ses poids en kg; tout est affiché en livres.
    val lb = old.sumOf { (it.beratIkan ?: 0.0) * 2.20462262 } + mine.sumOf { it.weightLb ?: 0.0 }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Ma pêche", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box {
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF241314))
                        .clickable { menu = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(range.label, fontSize = 13.sp, color = Color(0xFFFFBFBD), fontWeight = FontWeight.Medium)
                    Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(18.dp), tint = Color(0xFFFFBFBD))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    TimeRange.entries.forEach { r ->
                        DropdownMenuItem(text = { Text(r.label) }, onClick = { range = r; menu = false })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatBox("$total", "Prises", Modifier.weight(1f), Icons.Outlined.SetMeal, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
            StatBox(rate?.let { String.format(Locale.FRENCH, "%.1f", it) } ?: "–", "Prises/h", Modifier.weight(1f), Icons.Outlined.Timer, Color(0xFF303030), Color(0xFFEEEEEE))
            StatBox("$lost", "Leurres perdus", Modifier.weight(1f), LostLureIcon, Color(0xFF481515), Color(0xFFFFCECA), alert = true)
            StatBox(if (lb > 0) "${lbText(lb)} lb" else "–", "Poids total", Modifier.weight(1f), Icons.Outlined.MonitorWeight, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

private fun lbText(v: Double): String = if (v == v.roundToInt().toDouble()) v.roundToInt().toString() else String.format(Locale.FRENCH, "%.1f", v)

@Composable
private fun StatBox(
    value: String,
    label: String,
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBg: Color,
    iconTint: Color,
    alert: Boolean = false,
) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF1D1D1D)).padding(top = 8.dp, bottom = 10.dp, start = 2.dp, end = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(iconBg), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp), tint = iconTint)
        }
        Spacer(Modifier.size(5.dp))
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = if (alert && value != "0") Color(0xFFFFCECA) else Color(0xFFEEEEEE))
        Text(label, fontSize = 11.sp, color = Color(0xFFD0D0D0), maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    }
}

private data class RecentRow(val name: String, val at: Long, val size: String, val logbook: Logbook?, val photo: String = "")

/** Dernières prises en liste verticale: les 3 plus récentes, « Tout voir » allonge la liste sur place (jusqu'à 30), « Réduire » revient. */
@Composable
fun HomeRecent(
    logbooks: List<Logbook?>?,
    catches: List<SessionCatchEntity>,
    onCatchClick: (Logbook?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var full by rememberSaveable { mutableStateOf(false) }
    val rows =
        (catches.map { c ->
                RecentRow(
                    c.species.ifBlank { "Poisson" },
                    c.at,
                    c.lengthCm?.let { Units.fmtIn(it) } ?: c.weightLb?.let { "${lbText(it)} lb" } ?: "",
                    null,
                    c.photo,
                )
            } +
                logbooks.orEmpty().filterNotNull().mapNotNull { l ->
                    val at = l.waktuPenangkapan?.toDate()?.time ?: return@mapNotNull null
                    RecentRow(
                        l.jenisIkan.orEmpty().ifBlank { "Poisson" },
                        at,
                        l.panjangIkan?.let { Units.fmtIn(it) } ?: l.beratIkan?.let { "${lbText(it * 2.20462262)} lb" } ?: "",
                        l,
                        l.fotoIkan.orEmpty().takeIf { it.startsWith("http") }.orEmpty(),
                    )
                })
            .sortedByDescending { it.at }
            .take(if (full) 30 else 3)
    val fmt = SimpleDateFormat("d MMM · HH 'h' mm", Locale.CANADA_FRENCH)
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Dernières prises", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = { full = !full }) { Text(if (full) "Réduire" else "Tout voir", fontSize = 13.sp, color = Color(0xFFFF6962)) }
        }
        if (rows.isEmpty()) {
            Text("Aucune prise récente", color = Muted, modifier = Modifier.padding(vertical = 12.dp))
        }
        rows.forEachIndexed { i, r ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable(enabled = r.logbook != null) { onCatchClick(r.logbook) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(43.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF32171B)),
                    contentAlignment = Alignment.Center,
                ) {
                    val photoOk = r.photo.isNotBlank() && (r.photo.startsWith("http") || java.io.File(r.photo).exists())
                    if (photoOk) {
                        coil.compose.AsyncImage(
                            model = if (r.photo.startsWith("http")) r.photo else java.io.File(r.photo),
                            contentDescription = "Photo de la prise",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        Icon(LucideFish, null, Modifier.size(26.dp), tint = Color(0xFFFF7C75))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(r.name, fontWeight = FontWeight.SemiBold)
                    Text(fmt.format(Date(r.at)), fontSize = 12.sp, color = Muted)
                }
                Text(r.size, fontWeight = FontWeight.SemiBold)
            }
            if (i < rows.lastIndex) HorizontalDivider(color = Color(0xFF252525))
        }
    }
}
