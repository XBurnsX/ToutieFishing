package com.toutie.fishing.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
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

private val LucideFishIcon get() = com.toutie.fishing.feature.home.presentation.component.LucideFish
private val BoxBg = Color(0xFF171719)
private val IconBg = Color(0xFF391719)
private val IconFg = Color(0xFFFF645E)
private val Soft = Color(0xFFBABAC2)

@Composable
private fun IconBox(icon: ImageVector) {
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(IconBg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = IconFg, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun UnitRow(label: String, value: String, first: Boolean = false) {
    if (!first) HorizontalDivider(color = Color(0xFF303034))
    Row(Modifier.fillMaxWidth().heightIn(min = 43.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.sp, color = Color(0xFFDDDDE1), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, sub: String, first: Boolean, onClick: () -> Unit) {
    if (!first) HorizontalDivider(color = Color(0xFF303034))
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBox(icon)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(sub, fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 3.dp))
        }
        Icon(Icons.Filled.ChevronRight, null, tint = Color(0xFFAAAAAA))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBackupClick: () -> Unit, onSolEfficacyClick: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val species by viewModel.settings.defaultSpecies.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(BoxBg).padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBox(LucideFishIcon)
                Spacer(Modifier.width(11.dp))
                Text("Espèce par défaut", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "Présélectionnée si tu pars sans spot ou si ton spot ne précise aucune espèce. Tu peux la changer au départ.",
                fontSize = 13.sp, color = Color(0xFFC4C4CC), modifier = Modifier.padding(top = 10.dp, bottom = 14.dp),
            )
            val rows = SPECIES.chunked(2)
            rows.forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { sp ->
                        val on = species == sp
                        Row(
                            Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (on) Color(0xFF401818) else Color.Transparent)
                                .border(1.dp, if (on) Color(0xFFE04740) else Color(0xFF454549), RoundedCornerShape(12.dp))
                                .clickable { viewModel.settings.setDefaultSpecies(sp) }.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(15.dp).clip(CircleShape).border(if (on) 4.dp else 1.dp, if (on) Color(0xFFFF5750) else Color(0xFF777777), CircleShape),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(sp, fontSize = 13.sp, color = if (on) Color(0xFFFFE3DF) else Color.White, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(BoxBg).padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                IconBox(Icons.Outlined.Straighten)
                Spacer(Modifier.width(11.dp))
                Text("Unités", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Fixes", fontSize = 12.sp, color = Soft)
            }
            UnitRow("Longueur des prises", "Pouces · po", first = true)
            UnitRow("Poids des prises", "Livres · lb")
            UnitRow("Poids des leurres", "Grammes · g")
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(BoxBg).padding(horizontal = 14.dp)) {
            LinkRow(Icons.Outlined.AutoAwesome, "Suggestions de Toutie", "Voir leur efficacité en session", true, onSolEfficacyClick)
            LinkRow(Icons.Outlined.Save, "Sauvegarde et restauration", "Gérer toutes mes données", false, onBackupClick)
        }
    }
}
