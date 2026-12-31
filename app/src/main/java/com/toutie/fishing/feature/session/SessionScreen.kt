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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionScreen(viewModel: SessionViewModel = hiltViewModel(), onStarted: (Long) -> Unit) {
    val ui by viewModel.ui.collectAsState()
    val active by viewModel.activeSession.collectAsState()

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            active?.let { a ->
                Card(
                    onClick = { onStarted(a.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                ) {
                    Text(
                        "Une session est en cours (${a.spotName}). Touche pour la reprendre.",
                        modifier = Modifier.padding(14.dp),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            SectionLabel("Où pêches-tu?")
            if (ui.spots.isEmpty()) {
                Text(
                    "Aucun spot pour l'instant. Tu peux commencer sans spot, ou appuyer longtemps sur la carte pour en ajouter un.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = ui.selectedSpot == null, onClick = { viewModel.selectSpot(null) }, label = { Text("Sans spot") })
                    ui.spots.forEach { s ->
                        FilterChip(selected = ui.selectedSpot?.id == s.id, onClick = { viewModel.selectSpot(s) }, label = { Text(s.name) })
                    }
                }
            }
            ui.selectedSpot?.let { s ->
                val info = listOf(s.waterType, s.species.replace(",", ", "), s.structure).filter { it.isNotBlank() }.joinToString(" · ")
                if (info.isNotBlank()) {
                    Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel("Espèce recherchée")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SPECIES.forEach { sp ->
                    FilterChip(selected = sp in ui.targetSpecies, onClick = { viewModel.toggleSpecies(sp) }, label = { Text(sp) })
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel("Quelle canne?")
            if (ui.rods.isEmpty()) {
                Text(
                    "Aucune canne dans ton équipement. Ajoutes-en une pour écarter les leurres trop lourds.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = ui.selectedRod == null, onClick = { viewModel.selectRod(null) }, label = { Text("Pas de canne") })
                    ui.rods.forEach { r ->
                        FilterChip(
                            selected = ui.selectedRod?.id == r.id,
                            onClick = { viewModel.selectRod(r.id) },
                            label = { Text(lureTitle(r)) },
                        )
                    }
                }
                ui.selectedRod?.let { r ->
                    val sp = runCatching { org.json.JSONObject(r.specs) }.getOrNull()
                    val mn = sp?.optString("leurre_min_oz").orEmpty()
                    val mx = sp?.optString("leurre_max_oz").orEmpty()
                    val line =
                        listOfNotNull(
                            sp?.optString("puissance")?.takeIf { it.isNotBlank() },
                            sp?.optString("action")?.takeIf { it.isNotBlank() },
                            if (mn.isNotBlank() || mx.isNotBlank()) "leurres ${mn.ifBlank { "?" }} à ${mx.ifBlank { "?" }} oz" else null,
                        )
                    Text(
                        if (line.isEmpty()) "Cette canne n'a pas de caractéristiques: aucun leurre n'est écarté." else line.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel("Conditions du jour")
            Text(
                "Tu peux les changer sans modifier la fiche du spot.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text("Courant", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CURRENT_LEVELS.forEach { c ->
                    FilterChip(selected = ui.current == c, onClick = { viewModel.setCurrent(if (ui.current == c) null else c) }, label = { Text(c) })
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Clarté de l'eau", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CLARITY_LEVELS.forEach { c ->
                    FilterChip(selected = ui.clarity == c, onClick = { viewModel.setClarity(if (ui.clarity == c) null else c) }, label = { Text(c) })
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel("Météo")
            val cur = ui.weather?.current
            if (cur == null) {
                Text(
                    "Météo non chargée. Ouvre l'Accueil avec la localisation activée.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val parts =
                    listOfNotNull(
                        cur.temperature2m?.let { "${it.toInt()} °C" },
                        cur.weatherCode?.description,
                        cur.windSpeed10m?.let { "Vent ${it.toInt()} km/h" },
                        cur.pressureMsl?.let { "${it.toInt()} hPa" },
                    )
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("Suggestions (facultatif)")
            Text(
                "Touche un leurre pour le choisir comme leurre de départ. Tu peux aussi démarrer tout de suite sans rien choisir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            when {
                ui.lureCount == 0 ->
                    Text("Ton coffre est vide. Ajoute des leurres dans Profil, Mon équipement.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ui.suggestions.isEmpty() ->
                    Text("Tes leurres n'ont pas encore été analysés par l'IA.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    ui.suggestions.forEach { (r, label) ->
                        LureCard(
                            r = r,
                            label = label,
                            chosen = ui.startLureId == r.lure.id,
                            solNote = ui.coffre?.lures?.get(r.lure.id)?.note,
                            onClick = { viewModel.chooseLure(r.lure.id) },
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    if (ui.excluded > 0) {
                        Text(
                            "${ui.excluded} leurre(s) écarté(s): trop lourds ou trop légers pour cette canne.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "Estimation faite à partir des analyses de l'IA et de la météo, pas un résultat mesuré.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Button(
                onClick = { viewModel.start(onStarted) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(58.dp),
            ) {
                Text("Commencer à pêcher", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LureCard(r: RankedLure, label: String, chosen: Boolean, solNote: String?, onClick: () -> Unit) {
    val color = if (r.score >= 70) Green else if (r.score >= 40) Amber else Red
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier =
            Modifier.fillMaxWidth()
                .then(if (chosen) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)) {
                r.lure.photoPath?.let { AsyncImage(File(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(lureTitle(r.lure), fontWeight = FontWeight.Bold)
                lureSub(r.lure).takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${r.score}/100 — $label", color = color, fontWeight = FontWeight.SemiBold)
                if (chosen) Text("Leurre de départ", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                if (r.reasons.isNotEmpty()) {
                    Text(r.reasons.joinToString(". "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val how = listOf(r.speed, r.technique).filter { it.isNotBlank() }.joinToString(" · ")
                if (how.isNotBlank()) Text(how, style = MaterialTheme.typography.bodySmall)
                if (!solNote.isNullOrBlank()) {
                    Text("Sol: $solNote", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
}
