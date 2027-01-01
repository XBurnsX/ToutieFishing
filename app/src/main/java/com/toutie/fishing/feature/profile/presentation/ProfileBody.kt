package com.toutie.fishing.feature.profile.presentation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val CardBg = Color(0xFF171719)
private val Red = Color(0xFFFF605B)

@Composable
fun ProfileBody(
    onEquipmentClick: () -> Unit,
    onStatsClick: () -> Unit,
    onSpotsClick: () -> Unit,
    onBackupClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val vm: ProfileSummaryViewModel = hiltViewModel()
    val sum by vm.summary.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("profile", android.content.Context.MODE_PRIVATE) }
    var coverPath by remember { mutableStateOf(prefs.getString("cover", "").orEmpty()) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                scope.launch(Dispatchers.IO) {
                    com.toutie.fishing.feature.equipment.loadScaledBitmap(context, uri, 1600)?.let { bmp ->
                        val path = com.toutie.fishing.feature.equipment.saveJpeg(context, bmp)
                        File(coverPath).takeIf { coverPath.isNotBlank() }?.delete()
                        prefs.edit().putString("cover", path).apply()
                        coverPath = path
                    }
                }
            }
        }
    val hasCover = coverPath.isNotBlank() && File(coverPath).exists()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 15.dp, vertical = 4.dp)) {
        Box(
            Modifier.fillMaxWidth().height(145.dp).clip(RoundedCornerShape(topStart = 19.dp, topEnd = 19.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF3A0A12), Color(0xFF161616)))),
        ) {
            if (hasCover) AsyncImage(model = File(coverPath), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF161616)), startY = 120f)))
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 17.dp, vertical = 14.dp)) {
                Text(sum.seasonTitle, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(sum.seasonRange, fontSize = 12.sp, color = Color(0xFFEEEEEE))
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(12.dp).size(40.dp).clip(CircleShape).background(Color(0xBB000000)).clickable { picker.launch("image/*") },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.PhotoCamera, "Changer la photo de couverture", tint = Color.White, modifier = Modifier.size(20.dp)) }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 19.dp, bottomEnd = 19.dp)).background(Color(0xFF161616)).padding(top = 9.dp, bottom = 17.dp),
        ) {
            val time = com.toutie.fishing.feature.stats.hhmmss(sum.fishingMs)
            val lb = if (sum.weightLb <= 0) "0 lb" else (if (sum.weightLb % 1.0 == 0.0) sum.weightLb.toInt().toString() else String.format(Locale.FRENCH, "%.1f", sum.weightLb)) + " lb"
            Number("${sum.catches}", "Prises", Modifier.weight(1f), first = true)
            Number(time, "Temps pêché", Modifier.weight(1f))
            Number(lb, "Poids total", Modifier.weight(1f))
        }
        Header("Ma pêche")
        Group {
            val rate = sum.perHour?.let { String.format(Locale.FRENCH, "%.1f", it) + " prise/h" } ?: "Pas encore de taux"
            ProfileRow(Icons.Outlined.BarChart, "Mes statistiques", "$rate · ${sum.lost} leurre${if (sum.lost > 1) "s" else ""} perdu${if (sum.lost > 1) "s" else ""} cette saison", onStatsClick, first = true)
            ProfileRow(Icons.Outlined.BusinessCenter, "Mon équipement", sum.lureTypes.joinToString(" · ").ifBlank { "Aucun leurre pour l'instant" }, onEquipmentClick)
            ProfileRow(Icons.Outlined.LocationOn, "Mes spots", sum.spotNames.joinToString(" · ").ifBlank { "Aucun spot pour l'instant" }, onSpotsClick)
        }
        Header("Données et préférences")
        Group {
            ProfileRow(Icons.Outlined.Save, "Sauvegarde", "Créer une copie de mes données ou restaurer une sauvegarde.", onBackupClick, first = true)
            ProfileRow(Icons.Outlined.Settings, "Paramètres", "Espèce par défaut · Unités · Toutie · Données", onSettingsClick)
        }
        Box(Modifier.height(16.dp))
    }
}

@Composable
private fun Number(value: String, label: String, modifier: Modifier, first: Boolean = false) {
    Column(
        modifier.then(
            if (first) Modifier
            else Modifier.drawBehind { drawLine(Color(0xFF383838), androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(0f, size.height), 1.dp.toPx()) }
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(label, fontSize = 12.sp, color = Color(0xFFC8C8C8))
    }
}

@Composable
private fun Header(text: String) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 10.dp))
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardBg).padding(horizontal = 14.dp)) { content() }
}

/** Ligne de la maquette: un appui ouvre directement la page; le résumé reste visible sous le titre. */
@Composable
private fun ProfileRow(icon: ImageVector, label: String, summary: String, onOpen: () -> Unit, first: Boolean = false) {
    if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF303033)))
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 12.dp).height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(37.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF391719)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Red, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color(0xFFF7F7F7))
            Text(summary, color = Color(0xFFA9A9AE), fontSize = 12.sp, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
        }
        Text("›", fontSize = 24.sp, color = Color(0xFFAAAAAA))
    }
}
