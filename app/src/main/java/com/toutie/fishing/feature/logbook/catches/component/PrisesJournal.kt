package com.toutie.fishing.feature.logbook.catches.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Anchor
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.toutie.fishing.feature.home.presentation.component.LucideFish
import com.toutie.fishing.feature.session.CatchRow
import java.io.File

private val CardBg = Color(0xFF171719)
private val BarBg = Color(0xFF1C1C1E)
private val Accent = Color(0xFFFF7770)

/** Barre de recherche de la maquette: loupe, champ, bouton filtres, bouton tri par date. */
@Composable
fun PrisesSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    filtersOpen: Boolean,
    onToggleFilters: () -> Unit,
    ascending: Boolean,
    onToggleSort: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(27.dp)).background(BarBg).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Outlined.Search, null, tint = Color(0xFFDDDDDD), modifier = Modifier.size(22.dp))
        Box(Modifier.weight(1f).padding(vertical = 10.dp, horizontal = 3.dp)) {
            if (query.isEmpty()) Text("Chercher une prise", color = Color(0xFF9A9A9E), fontSize = 16.sp)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(if (filtersOpen) Color(0xFF481719) else Color.Transparent).clickable(onClick = onToggleFilters),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Tune, "Filtres", tint = if (filtersOpen) Accent else Color(0xFFDDDDDD)) }
        Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onToggleSort), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Outlined.Sort, "Inverser l'ordre des dates", tint = Color(0xFFDDDDDD), modifier = Modifier.rotate(if (ascending) 180f else 0f))
        }
    }
}

/** Liste déroulante grise de la maquette (Statut, Photos). */
@Composable
fun PrisesSelect(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Text(
            options[selected],
            color = Color.White,
            fontSize = 14.sp,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF272729)).clickable { open = true }.padding(9.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { onSelect(i); open = false }) }
        }
    }
}

@Composable
fun PrisesDayHeader(title: String, count: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, top = 19.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color(0xFFEAEAEA), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text("$count prise${if (count > 1) "s" else ""}", color = Color(0xFFAAAAAA), fontSize = 14.sp)
    }
}

/** Carte d'une prise, comme la maquette: vignette, nom + heure, mesure + statut, leurre, détail qui se déplie. */
@Composable
fun PrisesCard(
    c: CatchRow,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val time = remember(c.at) { java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRENCH).format(java.util.Date(c.at)) }
    val isLog = c.id < 0
    val isUrl = c.photo.startsWith("http")
    val hasPhoto = c.photo.isNotBlank() && (isUrl || File(c.photo).exists())
    val photoModel: Any = if (isUrl) c.photo else File(c.photo)
    Column(modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(17.dp)).background(CardBg)) {
        Row(Modifier.padding(11.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(66.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF341719)).clickable { if (hasPhoto || isLog) onToggle() else onPickPhoto() },
                contentAlignment = Alignment.Center,
            ) {
                if (hasPhoto) {
                    AsyncImage(model = photoModel, contentDescription = "Photo de la prise", contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                } else {
                    Icon(LucideFish, null, tint = Accent, modifier = Modifier.size(29.dp))
                    if (!isLog) Box(
                        Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp).size(25.dp).clip(CircleShape).background(Color(0xFF171719)).padding(2.dp).clip(CircleShape).background(Color(0xFFBA1623)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.PhotoCamera, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
                }
            }
            Column(Modifier.weight(1f).clickable(onClick = onToggle), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(c.species, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFFF7F7F7), modifier = Modifier.weight(1f))
                    Text(time, fontSize = 12.sp, color = Color(0xFFB6B6BC))
                }
                val measure =
                    listOfNotNull(
                        c.lengthCm?.let { com.toutie.fishing.core.Units.fmtIn(it) },
                        c.weightLb?.let { w -> (if (w % 1.0 == 0.0) w.toInt().toString() else "%.1f".format(java.util.Locale.FRENCH, w)) + " lb" },
                        c.released?.let { if (it) "Relâchée" else "Gardée" },
                    )
                if (measure.isNotEmpty()) Text(measure.joinToString(" · "), fontSize = 13.sp, color = Color(0xFFEEEEEE))
                if (c.lureName.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Outlined.Anchor, null, tint = Color(0xFFB6B6BC), modifier = Modifier.size(14.dp))
                        Text(c.lureName, fontSize = 12.sp, color = Color(0xFFB6B6BC), maxLines = 1)
                    }
                }
            }
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth().padding(top = 0.dp)) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF323234)))
                Column(Modifier.padding(horizontal = 13.dp, vertical = 12.dp)) {
                    if (hasPhoto) {
                        AsyncImage(
                            model = photoModel,
                            contentDescription = "Photo de la prise",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0A0A0A)),
                        )
                        Box(Modifier.height(10.dp))
                    }
                    val where = listOf(c.spotName.ifBlank { "Sans spot" }, c.place).filter { it.isNotBlank() }.joinToString(" · ")
                    Text(where, color = Color(0xFFCCCCCC), fontSize = 13.sp)
                    if (c.note.isNotBlank()) Text(c.note, color = Color(0xFFCCCCCC), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!isLog) PrisesAction(if (hasPhoto) "Remplacer la photo" else "Ajouter une photo", onPickPhoto)
                        if (hasPhoto && !isLog) PrisesAction("Retirer la photo", onRemovePhoto)
                        PrisesAction("Modifier", onEdit)
                        PrisesAction("Replier", onToggle)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrisesAction(text: String, onClick: () -> Unit) {
    Text(text, color = Color(0xFFFF7973), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onClick).padding(vertical = 8.dp))
}
