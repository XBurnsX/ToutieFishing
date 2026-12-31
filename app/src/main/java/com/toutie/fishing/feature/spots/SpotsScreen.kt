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
private val Edge = Color(0xFF2A2C33)
private val Green = Color(0xFF3DDC84)

internal fun firstPhoto(photos: String): String? = photos.split("|").firstOrNull { it.isNotBlank() }

internal fun fmtDay(ms: Long): String = SimpleDateFormat("d MMMM", Locale.FRENCH).format(Date(ms))

internal fun rate(r: Double?): String = r?.let { String.format(Locale.FRENCH, "%.1f/h", it) } ?: "—"

@Composable
fun SpotsScreen(viewModel: SpotsViewModel = hiltViewModel(), onOpen: (Long) -> Unit) {
    val rows by viewModel.rows.collectAsState()
    val query by viewModel.query.collectAsState()
    val sort by viewModel.sort.collectAsState()
    val spots by viewModel.totalSpots.collectAsState()
    val visits by viewModel.totalVisits.collectAsState()
    val catches by viewModel.totalCatches.collectAsState()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var menu by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Total("$spots", "Spots", Modifier.weight(1f))
                Total("$visits", "Visites", Modifier.weight(1f))
                Total("$catches", "Prises", Modifier.weight(1f))
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = { Text("Rechercher un spot...") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Box {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).border(1.dp, Edge, RoundedCornerShape(24.dp))
                        .clickable { menu = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(sort.label, Modifier.weight(1f))
                    Icon(Icons.Filled.ExpandMore, null)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    SpotSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { viewModel.sort.value = s; menu = false })
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            item {
                Text(
                    "Aucun spot. Appuie longtemps sur la carte pour en ajouter un.",
                    color = muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
        }
        items(rows, key = { it.spot.id }) { r ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardBg).clickable { onOpen(r.spot.id) }) {
                Box(Modifier.fillMaxWidth().height(170.dp).background(Color(0xFF22242B))) {
                    firstPhoto(r.spot.photos)?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.spot.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Icon(
                            if (r.spot.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            "Favori",
                            tint = if (r.spot.favorite) Color(0xFFFFC107) else muted,
                            modifier = Modifier.size(24.dp).clickable { viewModel.toggleFavorite(r.spot) },
                        )
                    }
                    val sub = listOf(r.spot.waterType, r.spot.species.split(",").filter { it.isNotBlank() }.joinToString(", ")).filter { it.isNotBlank() }
                    if (sub.isNotEmpty()) Text(sub.joinToString(" · "), fontSize = 12.sp, color = muted)
                    Spacer(Modifier.height(10.dp))
                    Row {
                        Cell("${r.visits}", "Visites", Modifier.weight(1f))
                        Cell("${r.catches}", "Prises", Modifier.weight(1f))
                        Cell(rate(r.perHour), "Rendement", Modifier.weight(1f), valueColor = if (r.perHour != null) Green else muted)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        r.lastVisit?.let { "Dernière visite : ${fmtDay(it)} · ${fmtDuration(r.millis)} de pêche" } ?: "Jamais visité avec une session",
                        fontSize = 12.sp,
                        color = muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun Total(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(CardBg).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Cell(value: String, label: String, modifier: Modifier, valueColor: Color = Color.Unspecified) {
    Column(modifier) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = valueColor)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
