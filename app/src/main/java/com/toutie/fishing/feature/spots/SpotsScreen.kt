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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.toutie.fishing.feature.stats.fmtDuration
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CardBg = Color(0xFF16171C)
internal val LucideFishSpots get() = com.toutie.fishing.feature.home.presentation.component.LucideFish
private val Edge = Color(0xFF2A2C33)
private val Green = Color(0xFF3DDC84)

internal fun firstPhoto(photos: String): String? = photos.split("|").firstOrNull { it.isNotBlank() }

internal fun fmtDay(ms: Long): String = SimpleDateFormat("d MMMM", Locale.FRENCH).format(Date(ms))

internal fun rate(r: Double?): String = r?.let { String.format(Locale.FRENCH, "%.1f/h", it) } ?: "—"

private val Tile = Color(0xFF18181C)
private val Soft = Color(0xFFBBBCC4)
private val RedIc = Color(0xFFFF5550)

@Composable
fun SpotsScreen(viewModel: SpotsViewModel = hiltViewModel(), onOpen: (Long) -> Unit) {
    val rows by viewModel.rows.collectAsState()
    val query by viewModel.query.collectAsState()
    val sort by viewModel.sort.collectAsState()
    val spots by viewModel.totalSpots.collectAsState()
    val visits by viewModel.totalVisits.collectAsState()
    val catches by viewModel.totalCatches.collectAsState()
    var menu by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Total(Icons.Outlined.LocationOn, "$spots", if (spots > 1) "Spots" else "Spot", Modifier.weight(1f))
                Total(Icons.Outlined.CalendarMonth, "$visits", if (visits > 1) "Visites" else "Visite", Modifier.weight(1f))
                Total(LucideFishSpots, "$catches", if (catches > 1) "Prises" else "Prise", Modifier.weight(1f))
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 3.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFF19191C)).heightIn(min = 49.dp).padding(start = 13.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = Color(0xFFC2C2C8), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(9.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Rechercher un spot", color = Color(0xFF8A8A90), fontSize = 14.sp)
                    androidx.compose.foundation.text.BasicTextField(
                        value = query, onValueChange = { viewModel.query.value = it }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White), modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box {
                    Row(
                        Modifier.clickable { menu = true }.padding(start = 9.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(1.dp).height(24.dp).background(Color(0xFF424245)))
                        Spacer(Modifier.width(8.dp))
                        Text(sort.label, fontSize = 12.sp, color = Color(0xFFEEEEEE), maxLines = 1)
                        Icon(Icons.Filled.ExpandMore, null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        SpotSort.entries.forEach { sv ->
                            DropdownMenuItem(text = { Text(sv.label) }, onClick = { viewModel.sort.value = sv; menu = false })
                        }
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            item {
                Text(
                    if (query.isNotBlank()) "Aucun spot trouvé." else "Aucun spot. Appuie longtemps sur la carte pour en ajouter un.",
                    color = Soft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
        }
        items(rows, key = { it.spot.id }) { r ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(Color(0xFF17171B)).clickable { onOpen(r.spot.id) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(2.08f).background(Color(0xFF22242B))) {
                    firstPhoto(r.spot.photos)?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(11.dp).size(39.dp).clip(CircleShape).background(Color(0xBB000000))
                            .clickable { viewModel.toggleFavorite(r.spot) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (r.spot.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder, "Favori",
                            tint = if (r.spot.favorite) Color(0xFFFFCD54) else Color.White, modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(Modifier.padding(start = 15.dp, end = 15.dp, top = 13.dp, bottom = 15.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.spot.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Icon(Icons.Filled.ChevronRight, null, tint = Soft)
                    }
                    val sub = listOf(r.spot.waterType, r.spot.species.split(",").filter { it.isNotBlank() }.joinToString(", ")).filter { it.isNotBlank() }
                    if (sub.isNotEmpty()) Text(sub.joinToString(" · "), fontSize = 12.sp, color = Soft)
                    Column(Modifier.padding(vertical = 12.dp)) {
                        HorizontalDivider(color = Color(0xFF303036))
                        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Cell("${r.visits}", if (r.visits > 1) "Visites" else "Visite")
                            Cell("${r.catches}", if (r.catches > 1) "Prises" else "Prise")
                            Cell(rate(r.perHour), "Rendement", valueColor = if (r.perHour != null) Green else Color.Unspecified)
                        }
                        HorizontalDivider(color = Color(0xFF303036))
                    }
                    Text(
                        r.lastVisit?.let { "Dernière visite · ${fmtDay(it)} · ${fmtDuration(r.millis)} de pêche" } ?: "Jamais visité avec une session",
                        fontSize = 12.sp, color = Soft,
                    )
                }
            }
        }
    }
}

@Composable
private fun Total(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Tile).padding(vertical = 12.dp, horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = RedIc, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(5.dp))
        Text(value, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = Soft)
    }
}

@Composable
private fun Cell(value: String, label: String, valueColor: Color = Color.Unspecified) {
    Column {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = valueColor)
        Text(label, fontSize = 12.sp, color = Soft)
    }
}
