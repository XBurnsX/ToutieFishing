package com.toutie.fishing.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.toutie.fishing.feature.equipment.SPECIES
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(val settings: AppSettings) : ViewModel()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBackupClick: () -> Unit, onSolEfficacyClick: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val species by viewModel.settings.defaultSpecies.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("Espèce par défaut", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(
            "Cochée d'office quand tu démarres une session sans spot, ou sur un spot qui n'a pas d'espèces notées. Tu peux toujours la changer au départ.",
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SPECIES.forEach { sp -> FilterChip(selected = species == sp, onClick = { viewModel.settings.setDefaultSpecies(sp) }, label = { Text(sp) }) }
        }

        Text("Unités", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 28.dp))
        Text(
            "Longueur des prises en pouces, poids des prises en livres, poids des leurres en grammes. Ces unités sont fixes.",
            modifier = Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text("Sol", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 28.dp))
        Text(
            "Est-ce que les suggestions de Sol marchent vraiment pour toi",
            modifier = Modifier.fillMaxWidth().clickable(onClick = onSolEfficacyClick).padding(vertical = 14.dp),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )

        Text("Données", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 28.dp))
        Text(
            "Sauvegarde et restauration complètes",
            modifier = Modifier.fillMaxWidth().clickable(onClick = onBackupClick).padding(vertical = 14.dp),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
