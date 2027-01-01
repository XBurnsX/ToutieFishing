package com.toutie.fishing.feature.equipment

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.toutie.fishing.core.local.db.EquipmentEntity
import java.io.File

private val CardShape = RoundedCornerShape(20.dp)

@Composable
private fun cardColors() =
    CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

private val TileBg = Color(0xFF171719)
private val IcoBg = Color(0xFF391617)
private val IcoFg = Color(0xFFFF564E)
private val SoftGrey = Color(0xFFBDBDC2)
private val RedBtn = Color(0xFFDC332F)

/** Écran 1: Analyse de Sol + les 6 catégories. */
@Composable
fun EquipmentScreen(
    viewModel: EquipmentViewModel = hiltViewModel(),
    onCategoryClick: (EquipmentCategory) -> Unit,
) {
    val items by viewModel.items.collectAsState()
    val profile by viewModel.profile.collectAsState()
    val scanning by viewModel.scanning.collectAsState()
    val scanError by viewModel.scanError.collectAsState()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
            Column {
                SolCoffreCard(
                    profile = profile,
                    items = items,
                    outdated = profile != null && profile?.signature != viewModel.signature(items),
                    scanning = scanning,
                    error = scanError,
                    onScan = { viewModel.scan() },
                )
                Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 21.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Mon coffre", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(if (items.size > 1) "${items.size} articles" else "${items.size} article", fontSize = 12.sp, color = SoftGrey)
                }
            }
        }
        items(EquipmentCategory.entries.toList()) { cat ->
            val count = items.count { it.category == cat.name }
            Box(
                Modifier.fillMaxWidth().heightIn(min = 112.dp).clip(RoundedCornerShape(17.dp)).background(TileBg).clickable { onCategoryClick(cat) }.padding(14.dp),
            ) {
                Icon(Icons.Filled.ChevronRight, null, tint = Color(0xFFA5A5AA), modifier = Modifier.align(Alignment.TopEnd))
                Column {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(IcoBg), contentAlignment = Alignment.Center) {
                        Icon(cat.icon, null, tint = IcoFg, modifier = Modifier.size(21.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(cat.label, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(if (count == 0) "Aucun" else if (count == 1) "1 article" else "$count articles", fontSize = 12.sp, color = SoftGrey)
                }
            }
        }
    }
}

@Composable
private fun SolCoffreCard(
    profile: CoffreProfile?,
    items: List<EquipmentEntity>,
    outdated: Boolean,
    scanning: Boolean,
    error: String?,
    onScan: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF281313), TileBg, TileBg), start = androidx.compose.ui.geometry.Offset(0f, 0f), end = androidx.compose.ui.geometry.Offset(1000f, 500f)))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(IcoBg), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.AutoAwesome, null, tint = IcoFg, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column {
                Text("Analyse de Toutie", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                val date = profile?.let { java.text.SimpleDateFormat("d MMM 'à' HH 'h' mm", java.util.Locale.FRENCH).format(java.util.Date(it.generatedAt)) }
                Text(
                    if (profile == null) "Pas encore analysé" else "$date · ${profile.itemCount} article${if (profile.itemCount > 1) "s" else ""} analysé${if (profile.itemCount > 1) "s" else ""}",
                    fontSize = 12.sp, color = SoftGrey,
                )
            }
        }
        Text(
            when {
                profile == null -> "Toutie passe en revue tes leurres, ta canne et ton moulinet, et s'en souvient pour tes suggestions."
                outdated -> "Ton coffre a changé depuis la dernière analyse."
                else -> "Toutie connaît ton coffre à jour."
            },
            fontSize = 13.sp, color = Color(0xFFE1DCDC), modifier = Modifier.padding(vertical = 12.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            if (profile != null) {
                Box(
                    Modifier.weight(1f).heightIn(min = 43.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF303033)).clickable { open = !open },
                    contentAlignment = Alignment.Center,
                ) { Text(if (open) "Replier" else "Voir l'analyse", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
            Box(
                Modifier.weight(1f).heightIn(min = 43.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (!scanning && items.isNotEmpty()) RedBtn else RedBtn.copy(alpha = 0.4f))
                    .clickable(enabled = !scanning && items.isNotEmpty()) { onScan() },
                contentAlignment = Alignment.Center,
            ) {
                if (scanning) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text(if (profile == null) "Analyser mon coffre" else "Mettre à jour", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
        if (items.isEmpty()) Text("Ajoute au moins un article d'abord.", fontSize = 12.sp, color = SoftGrey, modifier = Modifier.padding(top = 6.dp))
        if (open && profile != null) {
            HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 12.dp), color = Color(0x21FFFFFF))
            fun nameOf(id: Long?) =
                items.firstOrNull { it.id == id }?.let { listOf(it.brand, it.name).filter { s -> s.isNotBlank() }.joinToString(" ") }
            Text(if (outdated) "Analyse précédente" else "Analyse", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (profile.summary.isNotBlank()) Text(profile.summary, fontSize = 13.sp, color = Color(0xFFE1DCDC), modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            val setups = profile.setups.filter { nameOf(it.rodId) != null || it.note.isNotBlank() }
            if (setups.isNotEmpty()) {
                Text("Canne et moulinet", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                setups.forEach { st ->
                    val title = listOfNotNull(nameOf(st.rodId), nameOf(st.reelId)).joinToString(" · ").ifBlank { "Ensemble" }
                    Text(listOf(title, st.note).filter { it.isNotBlank() }.joinToString(". "), fontSize = 13.sp, color = Color(0xFFE1DCDC), modifier = Modifier.padding(top = 4.dp))
                    if (st.tooHeavy.isNotEmpty()) {
                        Text("Hors limites de cette canne: " + st.tooHeavy.mapNotNull { nameOf(it) }.joinToString(", "), fontSize = 12.sp, color = SoftGrey, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (profile.gaps.isNotEmpty()) {
                Text("Ce qui manque", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(profile.gaps.joinToString(" "), fontSize = 13.sp, color = Color(0xFFE1DCDC), modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Écran 2: liste d'une catégorie avec filtres par sous-catégorie. */
@Composable
fun EquipmentCategoryScreen(
    category: EquipmentCategory,
    viewModel: EquipmentViewModel = hiltViewModel(),
    onItemClick: (Long) -> Unit,
    onAddClick: () -> Unit,
) {
    val all by viewModel.items.collectAsState()
    val items = all.filter { it.category == category.name }
    val isLures = category == EquipmentCategory.LEURRES
    fun keyOf(e: EquipmentEntity): String = gearGroupKey(category, e)
    // Seulement les groupes que tu as vraiment, triés dans l'ordre logique de la catégorie.
    val chips = items.map { keyOf(it) }.distinct().sortedBy { gearGroupOrder(category, it) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var collapsedKey by rememberSaveable { mutableStateOf("") }
    val collapsed = collapsedKey.split("|").filter { it.isNotBlank() }.toSet()
    val shown =
        (if (selected == null) items else items.filter { keyOf(it) == selected })
            .sortedBy { category == EquipmentCategory.LEURRES && it.quantity <= 0 } // épuisés à la fin

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    GearChip("Tous", selected == null) { selected = null }
                }
                items(chips) { sub ->
                    GearChip(if (isLures) lureLabels(sub).second else sub, selected == sub) { selected = if (selected == sub) null else sub }
                }
            }
            if (shown.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(category.icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (items.isEmpty()) "Rien dans ${category.label.lowercase()} pour l'instant"
                        else "Aucun article dans ce filtre",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Touche le bouton + pour en ajouter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val groups = shown.groupBy { keyOf(it) }.toList().sortedBy { gearGroupOrder(category, it.first) }
                val allKeys = groups.map { it.first }
                val allFolded = allKeys.isNotEmpty() && allKeys.all { it in collapsed }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${items.size} modèle${if (items.size > 1) "s" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { collapsedKey = if (allFolded) "" else allKeys.joinToString("|") }) {
                        Text(if (allFolded) "Tout déplier" else "Tout replier", fontWeight = FontWeight.SemiBold)
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    groups.forEach { (sub, list) ->
                        val folded = sub in collapsed
                        item(key = "h_$sub", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            Column {
                                HorizontalDivider(Modifier.padding(top = 4.dp, bottom = 6.dp), color = Color(0xFF252525))
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            collapsedKey = (if (folded) collapsed - sub else collapsed + sub).joinToString("|")
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        (if (isLures) lureLabels(sub).first else sub).ifBlank { "Autres" },
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "${list.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier =
                                            Modifier.padding(start = 8.dp)
                                                .background(Color(0xFF272727), RoundedCornerShape(7.dp))
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Icon(
                                        if (folded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                                        contentDescription = if (folded) "Déplier" else "Replier",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (!folded) items(list, key = { it.id }) { item -> ItemCard(item, category) { onItemClick(item.id) } }
                    }
                }
            }
        }
        androidx.compose.material3.Button(
            onClick = onAddClick,
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFDF3531), contentColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 50.dp),
        ) {
            Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Ajouter", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun GearChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label, fontSize = 12.sp, color = if (selected) Color(0xFFFFD5D2) else Color.White,
        modifier = Modifier.clip(RoundedCornerShape(9.dp))
            .background(if (selected) Color(0xFF451817) else Color.Transparent)
            .border(1.dp, if (selected) Color(0xFF7C2926) else Color(0xFF575757), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
    )
}

@Composable
private fun ItemCard(item: EquipmentEntity, category: EquipmentCategory, onClick: () -> Unit) {
    val lure = category == EquipmentCategory.LEURRES
    val soldOut = lure && item.quantity <= 0
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Color(0xFF161616)).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.27f).background(if (lure) Color.White else Color(0xFF242426)),
            contentAlignment = Alignment.Center,
        ) {
            if (item.photoPath != null) {
                AsyncImage(
                    model = File(item.photoPath), contentDescription = item.name, contentScale = if (lure) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (lure) 8.dp else 0.dp).alpha(if (soldOut) 0.6f else 1f),
                )
            } else {
                Icon(category.icon, null, Modifier.size(40.dp), tint = Color(0xFF8A8A8F))
            }
            if (lure) {
                Text(
                    if (soldOut) "Épuisé" else "×${item.quantity}", fontSize = 11.sp, color = Color.White,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                        .background(if (soldOut) Color(0xFF962521) else Color(0xFF292929), RoundedCornerShape(7.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                )
            }
            if (item.favorite) {
                Icon(Icons.Filled.Favorite, null, Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp), tint = Color(0xFFFF564E))
            }
        }
        Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 9.dp, bottom = 11.dp)) {
            Text(item.name.ifBlank { item.brand }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub =
                listOfNotNull(
                        item.brand.takeIf { it.isNotBlank() && item.name.isNotBlank() },
                        item.color.takeIf { it.isNotBlank() },
                        item.weightG?.let { "${trimNumber(it)} g" },
                    )
                    .joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(sub, fontSize = 12.sp, color = Color(0xFFBDBDBD), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

private fun trimNumber(d: Double): String = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString().replace('.', ',')

/** Titre de section et libellé court du filtre pour chaque type de leurre. */
internal fun lureLabels(sub: String): Pair<String, String> =
    when (sub) {
        "Cuillère tournante" -> "Cuillères tournantes" to "Tournantes"
        "Cuillère ondulante" -> "Cuillères ondulantes" to "Ondulantes"
        "Poisson nageur" -> "Poissons nageurs" to "Nageurs"
        "Crankbait" -> "Crankbaits" to "Crankbaits"
        "Jerkbait" -> "Jerkbaits" to "Jerkbaits"
        "Spinnerbait" -> "Spinnerbaits" to "Spinnerbaits"
        "Jig" -> "Jigs" to "Jigs"
        "Surface" -> "Leurres de surface" to "Surface"
        "Souple" -> "Leurres souples" to "Souples"
        else -> sub to sub
    }

/** Ondulantes puis tournantes, ensuite l'ordre de la liste; les types ajoutés à la main à la fin. */
/** Clé de regroupement: type de leurre; puissance pour les cannes; sinon la sous-catégorie. */
private fun gearGroupKey(category: EquipmentCategory, e: EquipmentEntity): String =
    when (category) {
        EquipmentCategory.CANNES ->
            runCatching { org.json.JSONObject(e.specs).optString("puissance") }.getOrNull().orEmpty().ifBlank { "Puissance non indiquée" }
        else -> e.subcategory.ifBlank { "Autres" }
    }

private val RodPowers = listOf("Ultra léger", "Léger", "Moyen-léger", "Moyen", "Moyen-lourd", "Lourd")

private fun gearGroupOrder(category: EquipmentCategory, key: String): Int =
    when (category) {
        EquipmentCategory.LEURRES -> lureOrder(key)
        EquipmentCategory.CANNES -> RodPowers.indexOf(key).let { if (it < 0) 99 else it }
        else -> category.subcategories.indexOf(key).let { if (it < 0) 99 else it }
    }

private fun lureOrder(sub: String): Int =
    when (sub) {
        "Cuillère ondulante" -> 0
        "Cuillère tournante" -> 1
        else -> 2 + EquipmentCategory.LEURRES.subcategories.indexOf(sub).let { if (it < 0) 99 else it }
    }

/** Barre de score colorée (vert / ambre / rouge), comme la maquette. */
@Composable
fun ScoreBar(label: String, value: Int, labelWidth: Int = 110) {
    val color =
        when {
            value >= 70 -> Color(0xFF3DA66B)
            value >= 40 -> Color(0xFFD9A441)
            else -> Color(0xFFD9625A)
        }
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.size(width = labelWidth.dp, height = 20.dp), maxLines = 1)
        Box(
            Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF2A2A2A))
        ) {
            Box(Modifier.fillMaxWidth(value / 100f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        }
        Text(
            "$value%",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 10.dp).size(width = 40.dp, height = 18.dp),
        )
    }
}

@Composable
fun AnalysisSections(conditionsJson: String, speciesJson: String) {
    val condObj = runCatching { org.json.JSONObject(conditionsJson) }.getOrNull()
    // La clé « courant » (ancienne) n'est affichée que si la fiche n'a pas les trois niveaux de courant.
    val cond = parseScores(conditionsJson, CONDITION_KEYS.filter { (k, _) -> k != "courant" || condObj?.has("courant_moyen") != true })
    val spec = parseScores(speciesJson, SPECIES.map { it to it })
    if (cond.isNotEmpty() && cond.any { it.second > 0 }) {
        Text("Conditions favorables", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        cond.forEach { (l, v) -> ScoreBar(l, v, 150) }
        Spacer(Modifier.height(16.dp))
    }
    if (spec.isNotEmpty() && spec.any { it.second > 0 }) {
        Text("Compatibilité par espèce", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        spec.forEach { (l, v) -> ScoreBar(l, v, 130) }
        Spacer(Modifier.height(6.dp))
        Text(
            "Estimation de l'IA, pas une probabilité de capture.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Utilisation recommandée (vitesse, technique, plans d'eau, luminosité, profondeur, pourquoi). */
@Composable
fun AdviceSection(adviceJson: String) {
    if (adviceJson.isBlank()) return
    val o = try { org.json.JSONObject(adviceJson) } catch (e: Exception) { return }
    fun txt(k: String): String {
        val v = o.opt(k)
        return when (v) {
            is org.json.JSONArray -> (0 until v.length()).joinToString(", ") { v.optString(it) }
            null -> ""
            else -> v.toString()
        }.trim().let { if (it.equals("null", true)) "" else it }
    }
    // « technique » (ancienne clé) = technique principale: on n'affiche pas les deux.
    val rows =
        (ADVICE_KEYS + FICHE_DISPLAY_KEYS)
            .filter { (k, _) -> !(k == "technique" && o.has("technique_principale")) }
            .map { (k, label) -> label to txt(k) }
            .filter { it.second.isNotBlank() && !it.second.equals("Inconnu", true) }
    if (rows.isEmpty()) return
    Text("Utilisation recommandée", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
    rows.forEach { (label, value) -> InfoRow(label, value) }
    o.optJSONObject("montage")?.let { m ->
        val parts =
            listOf(
                "Hameçon" to listOf(m.optString("hamecon_type"), m.optString("hamecon_taille")).filter { it.isNotBlank() }.joinToString(" "),
                "Lestage" to m.optString("lestage"),
                "Animations" to (m.optJSONArray("animations")?.let { a -> (0 until a.length()).joinToString(", ") { a.optString(it) } } ?: ""),
            ).filter { it.second.isNotBlank() }
        if (parts.isNotEmpty()) {
            InfoRow("Montage", if (m.optBoolean("montage_supplementaire", false)) "Montage supplémentaire requis" else "Aucun montage supplémentaire")
            parts.forEach { (l, v) -> InfoRow(l, v) }
        }
    }
    val sink = o.optJSONObject("descente_pi_par_s")
    if (sink != null && sink.optDouble("max", 0.0) > 0) {
        val lo = sink.optDouble("min", 0.0)
        val hi = sink.optDouble("max", 0.0)
        fun f(x: Double) = String.format(java.util.Locale.CANADA_FRENCH, "%.1f", x).removeSuffix(",0")
        Spacer(Modifier.height(10.dp))
        Text("Tableau de descente (eau calme)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        listOf(0, 1, 2, 3, 4, 6, 8).forEach { sec ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(if (sec == 0) "Ramener tout de suite" else "Attendre $sec s", modifier = Modifier.weight(1f))
                Text(if (sec == 0) "Surface" else "${f(lo * sec)} à ${f(hi * sec)} pi", fontWeight = FontWeight.Bold)
            }
        }
        Text(
            (if (sink.optBoolean("approximative", true)) "Estimation approximative de l'IA" else "Vitesse documentée") +
                " (${f(lo)} à ${f(hi)} pi/s), pas une vitesse mesurée. Le courant et le fil changent le résultat.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    val rate = o.optInt("descente_cm_s", 0)
    if (rate > 0 && sink == null) {
        Spacer(Modifier.height(10.dp))
        Text("Tableau de descente (eau calme)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        listOf(0, 1, 2, 3, 4, 6, 8).forEach { sec ->
            val cm = rate * sec
            val depth =
                when {
                    sec == 0 -> "Surface"
                    cm < 100 -> "$cm cm"
                    else -> String.format(java.util.Locale.CANADA_FRENCH, "%.1f m", cm / 100.0)
                }
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(
                    if (sec == 0) "Ramener tout de suite" else "Attendre $sec s",
                    modifier = Modifier.weight(1f),
                )
                Text(depth, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Estimation de l'IA à $rate cm/s, pas une vitesse mesurée. Le courant et le fil changent le résultat.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    Spacer(Modifier.height(10.dp))
}

/** Écran 4: fiche d'un article. */
@Composable
fun EquipmentDetailScreen(
    viewModel: EquipmentDetailViewModel = hiltViewModel(),
    onDeleted: () -> Unit,
) {
    val item by viewModel.item.collectAsState()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val it = item ?: return
    val category = EquipmentCategory.fromKey(it.category)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.3f).clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            if (it.photoPath != null) {
                AsyncImage(File(it.photoPath), it.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(category.icon, null, Modifier.align(Alignment.Center).size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(it.name.ifBlank { "Sans nom" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (it.brand.isNotBlank()) {
                    Text(it.brand, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = { viewModel.toggleFavorite() }) {
                Icon(
                    if (it.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    "Favori",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (category == EquipmentCategory.LEURRES) {
            Spacer(Modifier.height(12.dp))
            Card(shape = CardShape, colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Quantité", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { viewModel.changeQuantity(-1) }, enabled = it.quantity > 0) {
                            Icon(Icons.Filled.Remove, "Moins")
                        }
                        Text(
                            "${it.quantity}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                        FilledTonalIconButton(onClick = { viewModel.changeQuantity(1) }) {
                            Icon(Icons.Filled.Add, "Plus")
                        }
                    }
                    if (it.quantity == 0) {
                        Text(
                            "Épuisé: il reste dans ton coffre pour le racheter, mais il n'est plus proposé en session.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    if (it.lostCount > 0) {
                        Text(
                            "Perdus en pêche: ${it.lostCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(shape = CardShape, colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Identification", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                InfoRow("Catégorie", category.label)
                InfoRow("Type", it.subcategory)
                InfoRow("Couleur", it.color)
                InfoRow("Poids", it.weightG?.let { w -> "${trimNumber(w)} g" } ?: "")
                InfoRow("Profondeur", it.depth)
            }
        }
        SPEC_FIELDS[category]?.let { fields ->
            val sp = runCatching { org.json.JSONObject(it.specs) }.getOrNull()
            if (sp != null && sp.length() > 0) {
                Spacer(Modifier.height(12.dp))
                Card(shape = CardShape, colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Caractéristiques", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        fields.forEach { f -> InfoRow(f.label, sp.optString(f.key)) }
                    }
                }
            }
        }
        if (it.advice.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Card(shape = CardShape, colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) { AdviceSection(it.advice) }
            }
        }
        if (it.conditions.isNotBlank() || it.species.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Card(shape = CardShape, colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) { AnalysisSections(it.conditions, it.species) }
            }
        }
        if (it.notes.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Card(shape = CardShape, colors = cardColors(), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Notes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(it.notes)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.size(8.dp))
            Text("Supprimer", color = MaterialTheme.colorScheme.error)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer cet article?") },
            text = { Text("S'il n'a jamais servi en session, la photo et la fiche seront effacées pour de bon. S'il a déjà servi, il quitte ton coffre mais son historique reste dans tes statistiques.") },
            confirmButton = { TextButton(onClick = { viewModel.delete(onDeleted) }) { Text("Supprimer") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    if (value.isBlank()) return
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
