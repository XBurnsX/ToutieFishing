package com.toutie.fishing.feature.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.feature.equipment.SPECIES
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Corrige ou supprime une prise de session déjà enregistrée. La position sur la carte reste celle d'origine. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditCatchDialog(
    row: CatchRow,
    lures: List<EquipmentEntity>,
    onSave: (species: String, lengthCm: Double?, weightLb: Double?, released: Boolean?, place: String, note: String, lureId: Long?, at: Long) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.FRENCH)
    val timeFmt = SimpleDateFormat("HH:mm", Locale.FRENCH)
    var species by rememberSaveable { mutableStateOf(row.species) }
    val initialLength = row.lengthCm?.let { com.toutie.fishing.core.Units.inField(it) }.orEmpty()
    var length by rememberSaveable { mutableStateOf(initialLength) }
    var weight by rememberSaveable { mutableStateOf(row.weightLb?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }.orEmpty()) }
    var released by rememberSaveable { mutableStateOf(row.released) }
    var place by rememberSaveable { mutableStateOf(row.place) }
    var note by rememberSaveable { mutableStateOf(row.note) }
    var lureId by rememberSaveable { mutableStateOf(row.lureId) }
    var date by rememberSaveable { mutableStateOf(dateFmt.format(Date(row.at))) }
    var time by rememberSaveable { mutableStateOf(timeFmt.format(Date(row.at))) }
    var lureMenu by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val parsedAt = runCatching { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRENCH).apply { isLenient = false }.parse("$date $time")?.time }.getOrNull()
    val speciesOptions = (listOf(row.species) + SPECIES).distinct()
    val lureLabel = lures.firstOrNull { it.id == lureId }?.let { lureTitle(it) } ?: row.lureName.takeIf { it.isNotBlank() && lureId == row.lureId } ?: "Aucun"

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer cette prise?") },
            text = { Text("La prise sera effacée pour de bon et les statistiques seront recalculées.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("Supprimer", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifier la prise") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Espèce", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    speciesOptions.forEach { sp -> FilterChip(selected = species == sp, onClick = { species = sp }, label = { Text(sp) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(length, { length = it }, label = { Text("Longueur (po)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(weight, { weight = it }, label = { Text("Poids (lb)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Gardée ou relâchée?", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = released == true, onClick = { released = if (released == true) null else true }, label = { Text("Relâchée") })
                    FilterChip(selected = released == false, onClick = { released = if (released == false) null else false }, label = { Text("Gardée") })
                }
                Text("Leurre", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(onClick = { lureMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(lureLabel) }
                DropdownMenu(expanded = lureMenu, onDismissRequest = { lureMenu = false }) {
                    DropdownMenuItem(text = { Text("Aucun") }, onClick = { lureId = null; lureMenu = false })
                    lures.forEach { l -> DropdownMenuItem(text = { Text(lureTitle(l)) }, onClick = { lureId = l.id; lureMenu = false }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(date, { date = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(time, { time = it }, label = { Text("Heure") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                if (parsedAt == null) Text("Date ou heure invalide (jj/mm/aaaa et hh:mm).", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(place, { place = it }, label = { Text("Endroit") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(top = 4.dp)) { Text("Supprimer la prise", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsedAt != null && species.isNotBlank(),
                onClick = {
                    onSave(
                        species,
                        // Si le champ n'a pas bougé, on garde la valeur d'origine (pas de dérive d'arrondi).
                        if (length == initialLength) row.lengthCm else length.replace(',', '.').toDoubleOrNull()?.let { com.toutie.fishing.core.Units.inToCm(it) },
                        weight.replace(',', '.').toDoubleOrNull(),
                        released,
                        place.trim(),
                        note.trim(),
                        lureId,
                        parsedAt ?: row.at,
                    )
                },
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
