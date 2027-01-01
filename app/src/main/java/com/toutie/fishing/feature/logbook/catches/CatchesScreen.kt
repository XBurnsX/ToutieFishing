package com.toutie.fishing.feature.logbook.catches

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import com.toutie.fishing.core.common.component.FishAlertDialog
import com.toutie.fishing.core.common.theme.ToutieFishingTheme
import com.toutie.fishing.core.firebase.firestore.domain.model.Logbook
import com.toutie.fishing.feature.logbook.catches.component.CatchesList
import com.toutie.fishing.feature.logbook.catches.component.FilterOptionsBottomSheet
import com.toutie.fishing.feature.logbook.catches.component.SortOptionsBottomSheet
import com.toutie.fishing.feature.logbook.common.component.MoreOptionBottomSheet
import com.toutie.fishing.feature.logbook.common.mapper.toToDetailState
import com.toutie.fishing.feature.logbook.common.state.ToDetailState
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatchesScreen(
    viewModel: CatchesViewModel = hiltViewModel(),
    snackbarHostState: SnackbarHostState,
    listState: LazyListState,
    onNavigateToDetail: (ToDetailState) -> Unit,
    onCountChange: (Int) -> Unit = {},
) {
    val scope = rememberCoroutineScope()

    val isLoading by viewModel.isLoading.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val logbooks by viewModel.filteredLogbooks.collectAsState()
    val sessionVm: com.toutie.fishing.feature.session.SessionCatchesViewModel = hiltViewModel()
    val sessionRowsAll by sessionVm.rows.collectAsState()

    val moreOptionBottomSheetState = rememberModalBottomSheetState()
    var showMoreOptionBottomSheet by rememberSaveable { mutableStateOf(false) }

    var openAlertDialog by rememberSaveable { mutableStateOf(false) }

    val sortOptionsBottomSheetState = rememberModalBottomSheetState()
    var showSortOptionsBottomSheet by rememberSaveable { mutableStateOf(false) }
    val selectedSortOption by viewModel.sortOption.collectAsState()

    val filterOptionsBottomSheetState = rememberModalBottomSheetState()
    var showFilterOptionsBottomSheet by rememberSaveable { mutableStateOf(false) }
    val selectedFilterState by viewModel.filterState.collectAsState()
    val oldBaits by viewModel.availableBaits.collectAsState()
    val availableBaits = (oldBaits + sessionRowsAll.mapNotNull { it.lureName.trim().takeIf { n -> n.isNotEmpty() } }).distinct().sorted()

    // Même recherche, mêmes filtres et même tri que pour l'ancien journal.
    val sessionRows =
        remember(sessionRowsAll, searchQuery, selectedFilterState, selectedSortOption) {
            val q = searchQuery.trim().lowercase()
            sessionRowsAll
                .filter { r ->
                    q.isEmpty() ||
                        listOf(r.species, r.spotName, r.place, r.lureName, r.note).any { q in it.lowercase() }
                }
                .filter { r ->
                    when (selectedFilterState.releaseFilter) {
                        ReleaseFilter.ALL -> true
                        ReleaseFilter.RELEASED -> r.released == true
                        ReleaseFilter.KEPT -> r.released == false
                    }
                }
                .filter { r -> selectedFilterState.selectedBaits.isEmpty() || r.lureName.trim() in selectedFilterState.selectedBaits }
                .let { l ->
                    when (selectedSortOption) {
                        SortBy.LATEST -> l.sortedByDescending { it.at }
                        SortBy.OLDEST -> l.sortedBy { it.at }
                        SortBy.FISH_NAME -> l.sortedBy { it.species }
                        SortBy.LOCATION -> l.sortedBy { it.spotName }
                    }
                }
        }

    LaunchedEffect(key1 = Unit) {
        viewModel.eventFlow.collectLatest { event ->
            when (event) {
                is CatchesViewModel.UIEvent.ShowSnackbar -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(message = event.message)
                }
            }
        }
    }

    CatchesContent(
        isLoading = isLoading,
        query = searchQuery,
        logbooks = logbooks,
        sessionRows = sessionRowsAll,
        onCountChange = onCountChange,
        listState = listState,
        onEvent = { event ->
            when (event) {
                CatchesEvent.SortIconClick -> {
                    showSortOptionsBottomSheet = true
                }

                is CatchesEvent.SortCatches -> {
                    scope
                        .launch { sortOptionsBottomSheetState.hide() }
                        .invokeOnCompletion {
                            if (!sortOptionsBottomSheetState.isVisible) {
                                showSortOptionsBottomSheet = false
                            }
                        }
                }

                CatchesEvent.FilterIconClick -> {
                    showFilterOptionsBottomSheet = true
                }

                is CatchesEvent.FilterCatches -> {
                    scope
                        .launch { filterOptionsBottomSheetState.hide() }
                        .invokeOnCompletion {
                            if (!filterOptionsBottomSheetState.isVisible) {
                                showFilterOptionsBottomSheet = false
                            }
                        }
                }

                is CatchesEvent.MoreOption -> {
                    showMoreOptionBottomSheet = true
                }

                CatchesEvent.DeleteLogbook -> openAlertDialog = false

                CatchesEvent.EditLogbook -> {
                    scope
                        .launch { moreOptionBottomSheetState.hide() }
                        .invokeOnCompletion {
                            if (!moreOptionBottomSheetState.isVisible) {
                                showMoreOptionBottomSheet = false
                            }
                        }
                    onNavigateToDetail(
                        viewModel.logbookOnMore.value!!.toToDetailState(isInEditMode = true)
                    )
                }

                else -> Unit
            }
            viewModel.onEvent(event)
        },
        onItemClick = {
            it?.let { logbook -> onNavigateToDetail(logbook.toToDetailState(isInEditMode = false)) }
        },
        showMoreOptionBottomSheet = showMoreOptionBottomSheet,
        moreOptionBottomSheetState = moreOptionBottomSheetState,
        onMoreOptionBottomSheetDismissRequest = { showMoreOptionBottomSheet = false },
        openAlertDialog = openAlertDialog,
        onDismissRequest = { openAlertDialog = false },
        onDeleteClick = {
            openAlertDialog = true
            scope
                .launch { moreOptionBottomSheetState.hide() }
                .invokeOnCompletion {
                    if (!moreOptionBottomSheetState.isVisible) {
                        showMoreOptionBottomSheet = false
                    }
                }
        },
        showSortOptionsBottomSheet = showSortOptionsBottomSheet,
        sortOptionsBottomSheetState = sortOptionsBottomSheetState,
        onSortOptionsBottomSheetDismissRequest = { showSortOptionsBottomSheet = false },
        selectedSortOption = selectedSortOption,
        showFilterOptionsBottomSheet = showFilterOptionsBottomSheet,
        filterOptionsBottomSheetState = filterOptionsBottomSheetState,
        onFilterOptionsBottomSheetDismissRequest = { showFilterOptionsBottomSheet = false },
        selectedFilterState = selectedFilterState,
        availableBaits = availableBaits,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatchesContent(
    modifier: Modifier = Modifier,
    isLoading: Boolean,
    query: String,
    logbooks: List<Logbook?>?,
    sessionRows: List<com.toutie.fishing.feature.session.CatchRow> = emptyList(),
    onCountChange: (Int) -> Unit = {},
    listState: LazyListState,
    onEvent: (CatchesEvent) -> Unit,
    onItemClick: (logbook: Logbook?) -> Unit,
    showMoreOptionBottomSheet: Boolean,
    moreOptionBottomSheetState: SheetState,
    openAlertDialog: Boolean,
    onDismissRequest: () -> Unit,
    onDeleteClick: () -> Unit,
    onMoreOptionBottomSheetDismissRequest: () -> Unit,
    showSortOptionsBottomSheet: Boolean,
    sortOptionsBottomSheetState: SheetState,
    onSortOptionsBottomSheetDismissRequest: () -> Unit,
    selectedSortOption: SortBy,
    showFilterOptionsBottomSheet: Boolean,
    filterOptionsBottomSheetState: SheetState,
    onFilterOptionsBottomSheetDismissRequest: () -> Unit,
    selectedFilterState: FilterState,
    availableBaits: List<String>,
) {

    if (openAlertDialog) {
        FishAlertDialog(
            onDismissRequest = onDismissRequest,
            onConfirmation = { onEvent(CatchesEvent.DeleteLogbook) },
            isDestructiveType = true,
            dialogTitle = "Supprimer la prise",
            dialogText =
                "Impossible de revenir en arrière. Supprimer cette prise?",
            confirmText = "Supprimer",
            dismissText = "Annuler",
            icon = Icons.Outlined.DeleteForever,
        )
    }

    if (showMoreOptionBottomSheet) {
        MoreOptionBottomSheet(
            onDismissRequest = onMoreOptionBottomSheetDismissRequest,
            sheetState = moreOptionBottomSheetState,
            onEditClick = { onEvent(CatchesEvent.EditLogbook) },
            onDeleteClick = onDeleteClick,
        )
    }
    if (showSortOptionsBottomSheet) {
        SortOptionsBottomSheet(
            onDismissRequest = onSortOptionsBottomSheetDismissRequest,
            sheetState = sortOptionsBottomSheetState,
            selectedSortOption = selectedSortOption,
            onSortOptionClick = { onEvent(CatchesEvent.SortCatches(it)) },
        )
    }
    if (showFilterOptionsBottomSheet) {
        FilterOptionsBottomSheet(
            onDismissRequest = onFilterOptionsBottomSheetDismissRequest,
            sheetState = filterOptionsBottomSheetState,
            filterState = selectedFilterState,
            availableBaits = availableBaits,
            onApply = { onEvent(CatchesEvent.FilterCatches(it)) },
        )
    }

    CatchesList(
        modifier = Modifier.fillMaxWidth().then(modifier),
        listState = listState,
        query = query,
        onQueryChange = { onEvent(CatchesEvent.UpdateSearchQuery(it)) },
        onSort = { onEvent(CatchesEvent.SortIconClick) },
        onFilter = { onEvent(CatchesEvent.FilterIconClick) },
        isFilterActive = selectedFilterState.isActive,
        logbooks = logbooks,
        isLoading = isLoading,
        onItemClick = onItemClick,
        onMoreClick = { onEvent(CatchesEvent.MoreOption(it!!)) },
        sessionRows = sessionRows,
        onCountChange = onCountChange,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CatchesContentPreview() {
    ToutieFishingTheme {
        Surface {
            CatchesContent(
                isLoading = false,
                query = "",
                logbooks = null,
                listState = rememberLazyListState(),
                onEvent = {},
                onItemClick = {},
                showMoreOptionBottomSheet = false,
                moreOptionBottomSheetState = rememberModalBottomSheetState(),
                onMoreOptionBottomSheetDismissRequest = {},
                onSortOptionsBottomSheetDismissRequest = {},
                showSortOptionsBottomSheet = false,
                sortOptionsBottomSheetState = rememberModalBottomSheetState(),
                selectedSortOption = SortBy.LATEST,
                showFilterOptionsBottomSheet = false,
                filterOptionsBottomSheetState = rememberModalBottomSheetState(),
                onFilterOptionsBottomSheetDismissRequest = {},
                selectedFilterState = FilterState(),
                availableBaits = emptyList(),
                openAlertDialog = false,
                onDismissRequest = {},
                onDeleteClick = {},
            )
        }
    }
}
