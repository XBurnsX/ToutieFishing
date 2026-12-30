package com.toutie.fishing.feature.score

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val GaugeRed = Color(0xFFFF3B30)
private val GaugeOrange = Color(0xFFFF9500)
private val GaugeYellow = Color(0xFFFFD60A)
private val GaugeGreen = Color(0xFF34C759)

fun ScoreBand.color(): Color =
    when (this) {
        ScoreBand.BAD -> GaugeRed
        ScoreBand.WEAK -> GaugeOrange
        ScoreBand.OK -> GaugeYellow
        ScoreBand.GOOD -> GaugeGreen
    }

@Composable
fun ScoreCard(result: ScoreResult?, isLoading: Boolean, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = modifier.fillMaxWidth().clickable { expanded = !expanded },
        shape = RoundedCornerShape(24.dp),
        colors =
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Bon moment pour pêcher? — truite mouchetée",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (result == null) {
                Text(
                    if (isLoading) "Calcul en cours…" else "Score indisponible (position ou réseau)",
                    modifier = Modifier.padding(vertical = 24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
                return@Column
            }
            val now = result.now
            Gauge(score = now.total, modifier = Modifier.padding(top = 8.dp))
            Text(
                "Eau ≈ ${now.waterTempC.roundToInt()} °C (estimée)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (expanded) {
                val p = now.parts
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    PartRow("Lumière", p.light, 25)
                    PartRow("Vent / rafales", p.wind, 20)
                    PartRow("Pluie", p.rain, 15)
                    PartRow("Pression", p.pressure, 20)
                    PartRow("Eau (estimée)", p.water, 20)
                }
                Text(
                    "Prochaines heures",
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(
                    modifier = Modifier.padding(top = 6.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    result.upcoming
                        .filterIndexed { i, _ -> i % 3 == 2 }
                        .take(5)
                        .forEach { h ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${h.total}",
                                    color = ScoreBand.of(h.total).color(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                )
                                Text(
                                    "+${result.upcoming.indexOf(h) + 1} h",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                }
            } else {
                Text(
                    "Touche pour voir le détail",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun PartRow(label: String, value: Int, max: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text("$value / $max", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

/** Demi-cadran 0–100: rouge 0–29, orange 30–49, jaune 50–69, vert 70–100. */
@Composable
fun Gauge(score: Int, modifier: Modifier = Modifier) {
    val band = ScoreBand.of(score)
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
            val stroke = 26.dp.toPx()
            val diameter =
                minOf(size.width - stroke, 2f * (size.height - 12.dp.toPx() - stroke / 2f))
            val topLeft = Offset((size.width - diameter) / 2f, stroke / 2f)
            val arcSize = Size(diameter, diameter)
            val gap = 1.5f
            fun arc(from: Int, to: Int, color: Color) {
                drawArc(
                    color = color,
                    startAngle = 180f + from * 1.8f + gap,
                    sweepAngle = (to - from) * 1.8f - 2 * gap,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Butt),
                )
            }
            arc(0, 30, GaugeRed)
            arc(30, 50, GaugeOrange)
            arc(50, 70, GaugeYellow)
            arc(70, 100, GaugeGreen)

            val cx = size.width / 2f
            val cy = topLeft.y + diameter / 2f
            val angle = Math.toRadians((180.0 + score.coerceIn(0, 100) * 1.8))
            val len = diameter / 2f - stroke - 4.dp.toPx()
            drawLine(
                color = Color.White,
                start = Offset(cx, cy),
                end = Offset(cx + (len * cos(angle)).toFloat(), cy + (len * sin(angle)).toFloat()),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy))
        }
        Text("$score", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = band.color())
        Text(band.label, style = MaterialTheme.typography.titleMedium, color = band.color())
    }
}
