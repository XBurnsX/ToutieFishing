package com.toutie.fishing.feature.logbook.catches.component

import android.content.res.Configuration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SetMeal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.toutie.fishing.core.common.component.FishLoading
import com.toutie.fishing.core.common.theme.ToutieFishingTheme
import com.toutie.fishing.core.common.theme.spacing
import com.toutie.fishing.core.firebase.firestore.domain.model.Logbook

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CatchesList(
    modifier: Modifier = Modifier,
    listState: LazyListState,
    query: String,
    onQueryChange: (String) -> Unit,
    onSort: () -> Unit,
    onFilter: () -> Unit,
    isFilterActive: Boolean,
    logbooks: List<Logbook?>?,
    isLoading: Boolean,
    onItemClick: (logbook: Logbook?) -> Unit,
    sessionRows: List<com.toutie.fishing.feature.session.CatchRow> = emptyList(),
    onCountChange: (Int) -> Unit = {},
    onMoreClick: (logbook: Logbook?) -> Unit,
) {
    val catchesVm: com.toutie.fishing.feature.session.SessionCatchesViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val editableLures by catchesVm.lures.collectAsState()
    var editingId by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    sessionRows.firstOrNull { it.id == editingId }?.let { row ->
        com.toutie.fishing.feature.session.EditCatchDialog(
            row = row,
            lures = editableLures,
            onSave = { sp, len, w, rel, place, note, lureId, at ->
                catchesVm.saveEdit(row.id, sp, len, w, rel, place, note, lureId, at)
                editingId = null
            },
            onDelete = { catchesVm.deleteCatch(row.id); editingId = null },
            onDismiss = { editingId = null },
        )
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var filtersOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var ascending by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var statusIdx by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(0) }
    var photoIdx by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(0) }
    var lureIdx by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(0) }
    var openId by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    var pickFor by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    val picker =
        androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
            val id = pickFor
            pickFor = null
            if (uri != null && id != null) {
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    com.toutie.fishing.feature.equipment.loadScaledBitmap(context, uri)?.let { bmp ->
                        val path = com.toutie.fishing.feature.equipment.saveJpeg(context, bmp)
                        catchesVm.setPhoto(id, path)
                        openId = id
                    }
                }
            }
        }
    val logPairs =
        remember(logbooks) {
            logbooks.orEmpty().filterNotNull().mapIndexedNotNull { i, l ->
                val at = l.waktuPenangkapan?.toDate()?.time ?: return@mapIndexedNotNull null
                com.toutie.fishing.feature.session.CatchRow(
                    id = -(i + 1).toLong(), at = at, species = l.jenisIkan.orEmpty().ifBlank { "Poisson" },
                    lengthCm = l.panjangIkan, weightLb = l.beratIkan?.let { it * 2.20462262 }, released = l.dilepaskan,
                    place = l.tempatPenangkapan.orEmpty(), note = l.catatan.orEmpty(), lat = null, lng = null, spotId = null,
                    spotName = "", lureName = l.umpan.orEmpty(), photo = l.fotoIkan.orEmpty(),
                ) to l
            }
        }
    val logById = remember(logPairs) { logPairs.associate { it.first.id to it.second } }
    val allRows = remember(sessionRows, logPairs) { sessionRows + logPairs.map { it.first } }
    val lureNames = remember(allRows) { allRows.map { it.lureName.trim() }.filter { it.isNotEmpty() }.distinct().sorted() }
    val norm = { s: String -> java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "") }
    val shownRows =
        remember(allRows, query, statusIdx, photoIdx, lureIdx, ascending, lureNames) {
            val q = norm(query.trim())
            allRows
                .filter { r ->
                    q.isEmpty() ||
                        norm(listOf(r.species, r.spotName, r.place, r.lureName, r.note, r.lengthCm?.let { com.toutie.fishing.core.Units.fmtIn(it) }.orEmpty()).joinToString(" ")).contains(q)
                }
                .filter { r -> statusIdx == 0 || (statusIdx == 1 && r.released == false) || (statusIdx == 2 && r.released == true) }
                .filter { r -> val has = r.photo.isNotBlank(); photoIdx == 0 || (photoIdx == 1 && has) || (photoIdx == 2 && !has) }
                .filter { r -> lureIdx == 0 || r.lureName.trim() == lureNames.getOrNull(lureIdx - 1) }
                .let { l -> if (ascending) l.sortedBy { it.at } else l.sortedByDescending { it.at } }
        }
    LaunchedEffect(shownRows.size) { onCountChange(shownRows.size) }
    val dayFmt = remember { java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.FRENCH) }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(top = 56.dp)) {
                FishLoading(modifier = Modifier.align(Alignment.Center))
            }
        }

        if (!isLoading && logbooks.isNullOrEmpty() && sessionRows.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = 56.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Outlined.SetMeal,
                    contentDescription = null,
                    modifier = Modifier.size(50.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                )
                Spacer(modifier = Modifier.height(MaterialTheme.spacing.small))
                Text(
                    text = "Aucune prise pour le moment",
                    style =
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().then(modifier),
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(Modifier.padding(horizontal = 13.dp).padding(top = 8.dp)) {
                    PrisesSearchBar(
                        query = query,
                        onQueryChange = onQueryChange,
                        filtersOpen = filtersOpen,
                        onToggleFilters = { filtersOpen = !filtersOpen },
                        ascending = ascending,
                        onToggleSort = { ascending = !ascending },
                    )
                    if (filtersOpen) {
                        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrisesSelect(listOf("Toutes les prises", "Gardées", "Relâchées"), statusIdx, { statusIdx = it }, Modifier.weight(1f))
                            PrisesSelect(listOf("Toutes les photos", "Avec photo", "Sans photo"), photoIdx, { photoIdx = it }, Modifier.weight(1f))
                        }
                        if (lureNames.isNotEmpty()) {
                            PrisesSelect(listOf("Tous les leurres") + lureNames, lureIdx.coerceAtMost(lureNames.size), { lureIdx = it }, Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                    }
                }
            }
            var lastDay = ""
            shownRows.forEachIndexed { _, r ->
                val day = dayFmt.format(java.util.Date(r.at))
                if (day != lastDay) {
                    lastDay = day
                    val n = shownRows.count { dayFmt.format(java.util.Date(it.at)) == day }
                    item(key = "d$day") { PrisesDayHeader(day, n, Modifier.padding(horizontal = 13.dp)) }
                }
                item(key = "s${r.id}") {
                    PrisesCard(
                        c = r,
                        expanded = openId == r.id,
                        onToggle = { openId = if (openId == r.id) null else r.id },
                        onPickPhoto = { pickFor = r.id; picker.launch("image/*") },
                        onRemovePhoto = { catchesVm.setPhoto(r.id, ""); openId = r.id },
                        onEdit = { if (r.id < 0) onItemClick(logById[r.id]) else editingId = r.id },
                        modifier = Modifier.padding(horizontal = 13.dp),
                    )
                }
            }
            if (shownRows.isEmpty() && allRows.isNotEmpty()) {
                item { Text("Aucune prise trouvée", color = Color(0xFFCCCCCC), modifier = Modifier.padding(vertical = 26.dp)) }
            }
            if (false) {
                item {}
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CatchesListPreview() {
    ToutieFishingTheme {
        Surface {
            Column(modifier = Modifier.fillMaxSize()) {
                CatchesList(
                    listState = rememberLazyListState(),
                    query = "",
                    onQueryChange = {},
                    onSort = {},
                    onFilter = {},
                    isFilterActive = false,
                    logbooks =
                        listOf(
                            Logbook(
                                id = "1",
                                email = "tes@gmail.com",
                                jenisIkan = "Ikan Hiu",
                                jumlahIkan = 10,
                                tempatPenangkapan = "Florida",
                                waktuPenangkapan = null,
                                fotoIkan =
                                    "https://www.fisheries.noaa.gov/s3//2023-06/750x500-Great-White-iStock.jpg",
                                catatan = null,
                            ),
                            Logbook(
                                id = "2",
                                email = "tes@gmail.com",
                                jenisIkan = "Gurita",
                                jumlahIkan = 10,
                                tempatPenangkapan = "Laut Pasifik",
                                waktuPenangkapan = null,
                                fotoIkan =
                                    "https://www.aquariumofpacific.org/images/made_new/email_images-godzilla_in_new_exhibit_600_q85.jpg",
                                catatan = null,
                            ),
                            Logbook(
                                id = "1",
                                email = "tes@gmail.com",
                                jenisIkan = "Piranha",
                                jumlahIkan = 10,
                                tempatPenangkapan = "Amazon",
                                waktuPenangkapan = null,
                                fotoIkan =
                                    "https://www.balisafarimarinepark.com/wp-content/uploads/2022/02/foto-ikan-piranha-600x401.jpg?p=27780",
                                catatan = null,
                            ),
                            Logbook(
                                id = "1",
                                email = "tes@gmail.com",
                                jenisIkan = "Ikan Mas",
                                jumlahIkan = 10,
                                tempatPenangkapan = "Sungai Deli",
                                waktuPenangkapan = null,
                                fotoIkan =
                                    "https://awsimages.detik.net.id/community/media/visual/2021/07/15/ikan-mas-raksasa.jpeg?w=1200",
                                catatan = null,
                            ),
                            Logbook(
                                id = "1",
                                email = "tes@gmail.com",
                                jenisIkan = "Ikan Mas",
                                jumlahIkan = 10,
                                tempatPenangkapan = null,
                                waktuPenangkapan = null,
                                fotoIkan =
                                    "https://awsimages.detik.net.id/community/media/visual/2021/07/15/ikan-mas-raksasa.jpeg?w=1200",
                                catatan = null,
                            ),
                        ),
                    isLoading = false,
                    onItemClick = {},
                ) {}
            }
        }
    }
}
