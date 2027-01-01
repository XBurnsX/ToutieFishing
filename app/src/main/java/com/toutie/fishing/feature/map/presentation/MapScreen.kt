package com.toutie.fishing.feature.map.presentation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.google.android.gms.maps.model.LatLng
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MapsComposeExperimentalApi
import com.google.maps.android.compose.clustering.Clustering
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberMarkerState
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.toutie.fishing.R
import com.toutie.fishing.core.local.db.SpotEntity
import com.toutie.fishing.feature.spots.SpotEditor
import com.toutie.fishing.feature.spots.SpotViewModel
import com.toutie.fishing.core.common.theme.spacing
import com.toutie.fishing.feature.logbook.catches.component.FilterOptionsBottomSheet
import com.toutie.fishing.feature.logbook.catches.component.FishSearchBar
import com.toutie.fishing.feature.logbook.common.mapper.toToDetailState
import com.toutie.fishing.feature.logbook.common.state.ToDetailState
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber

private const val MY_LOCATION_ZOOM = 14f
private const val BOUNDS_PADDING_PX = 150

@OptIn(MapsComposeExperimentalApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    viewModel: MapViewModel = hiltViewModel(),
    snackbarHostState: SnackbarHostState,
    onNavigateToDetail: (ToDetailState) -> Unit,
) {
    val pins by viewModel.filteredPins.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedFilterState by viewModel.filterState.collectAsState()
    val availableBaits by viewModel.availableBaits.collectAsState()

    val spotViewModel: SpotViewModel = hiltViewModel()
    val spots by spotViewModel.spots.collectAsState()
    var newSpotAt by remember { mutableStateOf<LatLng?>(null) }
    var selectedSpot by remember { mutableStateOf<SpotEntity?>(null) }
    var spotMenu by remember { mutableStateOf<SpotEntity?>(null) }
    var catchSpot by remember { mutableStateOf<SpotEntity?>(null) }
    val catchesVm: com.toutie.fishing.feature.session.SessionCatchesViewModel = hiltViewModel()
    val allCatches by catchesVm.rows.collectAsState()
    val otherCatches by catchesVm.others.collectAsState()
    var otherToDelete by remember { mutableStateOf<com.toutie.fishing.core.local.db.SessionCatchEntity?>(null) }
    val dotDensity = LocalContext.current.resources.displayMetrics.density
    val spotCatches = catchSpot?.let { sp -> allCatches.filter { it.spotId == sp.id && it.lat != null && it.lng != null } }.orEmpty()

    val scope = rememberCoroutineScope()

    val filterOptionsBottomSheetState = rememberModalBottomSheetState()
    var showFilterOptionsBottomSheet by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val mapPrefs = remember { context.getSharedPreferences("map_state", android.content.Context.MODE_PRIVATE) }
    val hasSavedCamera = remember { mapPrefs.contains("lat") }
    val cameraPositionState =
        rememberCameraPositionState {
            if (mapPrefs.contains("lat")) {
                position =
                    com.google.android.gms.maps.model.CameraPosition.fromLatLngZoom(
                        LatLng(
                            mapPrefs.getFloat("lat", 0f).toDouble(),
                            mapPrefs.getFloat("lng", 0f).toDouble(),
                        ),
                        mapPrefs.getFloat("zoom", MY_LOCATION_ZOOM),
                    )
            }
        }

    // Sauvegarde la position de la carte quand elle s'arrete de bouger.
    LaunchedEffect(cameraPositionState.isMoving) {
        if (!cameraPositionState.isMoving) {
            val pos = cameraPositionState.position
            if (pos.zoom > 3f) {
                mapPrefs.edit()
                    .putFloat("lat", pos.target.latitude.toFloat())
                    .putFloat("lng", pos.target.longitude.toFloat())
                    .putFloat("zoom", pos.zoom)
                    .apply()
            }
        }
    }

    fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

    var hasLocationPermission by rememberSaveable { mutableStateOf(hasLocationPermission()) }

    val requestLocationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            permissions ->
            hasLocationPermission =
                (permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false) ||
                    (permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false)
            if (hasLocationPermission) {
                viewModel.onEvent(MapEvent.RecenterToMyLocation)
            }
        }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocationPermission = hasLocationPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val properties =
        MapProperties(
            mapType = com.google.maps.android.compose.MapType.SATELLITE,
            isMyLocationEnabled = hasLocationPermission,
        )
    val uiSettings =
        MapUiSettings(
            zoomControlsEnabled = false,
            myLocationButtonEnabled = false,
            mapToolbarEnabled = false,
        )

    // Ouvre la carte directement sur la position de l'utilisateur (pas la vue du monde entier).
    LaunchedEffect(key1 = hasLocationPermission) {
        if (hasLocationPermission && !hasSavedCamera) viewModel.onEvent(MapEvent.RecenterToMyLocation)
    }

    LaunchedEffect(key1 = Unit) {
        viewModel.eventFlow.collectLatest { event ->
            when (event) {
                is MapViewModel.UIEvent.ShowSnackbar -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(message = event.message)
                }

                is MapViewModel.UIEvent.CenterCamera -> {
                    cameraPositionState.animate(
                        update = CameraUpdateFactory.newLatLngZoom(event.latLng, MY_LOCATION_ZOOM),
                        durationMs = 500,
                    )
                }
            }
        }
    }

    LaunchedEffect(key1 = pins) {
        if (pins.isEmpty()) return@LaunchedEffect

        if (pins.size == 1) {
            Timber.d("Camera position: ${pins.first().mapItem.latLong}")
            cameraPositionState.animate(
                update =
                    CameraUpdateFactory.newLatLngZoom(
                        pins.first().mapItem.latLong!!,
                        MY_LOCATION_ZOOM,
                    ),
                durationMs = 500,
            )
            return@LaunchedEffect
        }

        val bounds =
            LatLngBounds.Builder()
                .apply { pins.forEach { pin -> pin.mapItem.latLong?.let { include(it) } } }
                .build()

        cameraPositionState.animate(
            update = CameraUpdateFactory.newLatLngBounds(bounds, BOUNDS_PADDING_PX),
            durationMs = 500,
        )
    }

    if (showFilterOptionsBottomSheet) {
        FilterOptionsBottomSheet(
            onDismissRequest = { showFilterOptionsBottomSheet = false },
            sheetState = filterOptionsBottomSheetState,
            filterState = selectedFilterState,
            availableBaits = availableBaits,
            onApply = { filterState ->
                viewModel.onEvent(MapEvent.FilterMaps(filterState))
                scope
                    .launch { filterOptionsBottomSheetState.hide() }
                    .invokeOnCompletion {
                        if (!filterOptionsBottomSheetState.isVisible) {
                            showFilterOptionsBottomSheet = false
                        }
                    }
            },
        )
    }

    spotMenu?.let { sp ->
        val n = allCatches.count { it.spotId == sp.id && it.lat != null && it.lng != null }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { spotMenu = null },
            title = { androidx.compose.material3.Text(sp.name) },
            text = {
                androidx.compose.material3.Text(
                    if (n == 0) "Aucune prise placée sur la carte pour ce spot."
                    else "$n prise(s) placée(s) sur la carte pour ce spot."
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        catchSpot = sp
                        spotMenu = null
                    }
                ) {
                    androidx.compose.material3.Text("Voir les prises sur la carte")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        selectedSpot = sp
                        spotMenu = null
                    }
                ) {
                    androidx.compose.material3.Text("Fiche du spot")
                }
            },
        )
    }

    LaunchedEffect(catchSpot, spotCatches.size) {
        val sp = catchSpot ?: return@LaunchedEffect
        val pts = spotCatches.map { LatLng(it.lat!!, it.lng!!) } + LatLng(sp.lat, sp.lng)
        if (pts.size == 1) {
            cameraPositionState.animate(com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(pts[0], 17f))
        } else {
            val b = com.google.android.gms.maps.model.LatLngBounds.builder()
            pts.forEach { b.include(it) }
            runCatching { cameraPositionState.animate(com.google.android.gms.maps.CameraUpdateFactory.newLatLngBounds(b.build(), 160)) }
                .onFailure { cameraPositionState.animate(com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(LatLng(sp.lat, sp.lng), 17f)) }
        }
    }

    if (newSpotAt != null || selectedSpot != null) {
        SpotEditor(
            viewModel = spotViewModel,
            spot = selectedSpot,
            at = newSpotAt,
            onClose = {
                newSpotAt = null
                selectedSpot = null
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = properties,
            uiSettings = uiSettings,
            onMapLongClick = { latLng -> newSpotAt = latLng },
        ) {
            spots.forEach { spot ->
                // remember(id, lat, lng): sans ça, un spot ajouté en tête de liste héritait de la position du spot précédent.
                val spotState = remember(spot.id, spot.lat, spot.lng) { com.google.maps.android.compose.MarkerState(LatLng(spot.lat, spot.lng)) }
                // Appui long sur le pin puis glisser: à la fin du geste, la nouvelle position est enregistrée.
                androidx.compose.runtime.LaunchedEffect(spotState.dragState) {
                    val p = spotState.position
                    if (spotState.dragState == com.google.maps.android.compose.DragState.END &&
                        (kotlin.math.abs(p.latitude - spot.lat) > 1e-7 || kotlin.math.abs(p.longitude - spot.lng) > 1e-7)
                    ) {
                        spotViewModel.move(spot, p.latitude, p.longitude)
                    }
                }
                Marker(
                    state = spotState,
                    draggable = true,
                    title = spot.name,
                    snippet = spot.waterType,
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE),
                    zIndex = com.toutie.fishing.feature.map.Z_SPOT,
                    onClick = {
                        spotMenu = spot
                        true
                    },
                )
            }
            val dot = remember { com.toutie.fishing.feature.map.catchDot(dotDensity) }
            spotCatches.forEach { c ->
                Marker(
                    state = remember(c.id, c.lat, c.lng) { com.google.maps.android.compose.MarkerState(LatLng(c.lat!!, c.lng!!)) },
                    title = c.species,
                    snippet = listOfNotNull(c.lengthCm?.let { com.toutie.fishing.core.Units.fmtIn(it) }, c.lureName.takeIf { it.isNotBlank() }, c.place.takeIf { it.isNotBlank() }).joinToString(" · "),
                    icon = dot,
                    anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f),
                    zIndex = com.toutie.fishing.feature.map.Z_CATCH,
                )
            }
            val purple = remember { com.toutie.fishing.feature.map.otherDot(dotDensity) }
            otherCatches.filter { it.lat != null && it.lng != null }.forEach { c ->
                Marker(
                    state = remember(c.id, c.lat, c.lng) { com.google.maps.android.compose.MarkerState(LatLng(c.lat!!, c.lng!!)) },
                    title = c.species,
                    snippet = listOfNotNull(
                        "Prise de " + c.otherName.ifBlank { "quelqu'un d'autre" },
                        c.otherLure.takeIf { it.isNotBlank() },
                        c.lengthCm?.let { com.toutie.fishing.core.Units.fmtIn(it) },
                        c.place.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    icon = purple,
                    anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f),
                    zIndex = com.toutie.fishing.feature.map.Z_CATCH,
                    onInfoWindowLongClick = { otherToDelete = c },
                )
            }
            Clustering(
                items = pins,
                onClusterItemClick = { pin ->
                    onNavigateToDetail(pin.logbook.toToDetailState(isInEditMode = false))
                    true
                },
            )
        }

        otherToDelete?.let { c ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { otherToDelete = null },
                title = { androidx.compose.material3.Text("Retirer cette épingle ?") },
                text = { androidx.compose.material3.Text("${c.species} · prise de ${c.otherName.ifBlank { "quelqu'un d'autre" }}. Elle disparaît de la carte.") },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { catchesVm.deleteCatch(c.id); otherToDelete = null }) { androidx.compose.material3.Text("Retirer") } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { otherToDelete = null }) { androidx.compose.material3.Text("Garder") } },
            )
        }

        FishSearchBar(
            modifier =
                Modifier.fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(
                        horizontal = MaterialTheme.spacing.medium,
                        vertical = MaterialTheme.spacing.small,
                    ),
            query = searchQuery,
            onQueryChange = { viewModel.onEvent(MapEvent.UpdateSearchQuery(it)) },
            onFilter = { showFilterOptionsBottomSheet = true },
            isFilterActive = selectedFilterState.isActive,
        )

        catchSpot?.let { sp ->
            androidx.compose.material3.Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(start = MaterialTheme.spacing.medium, bottom = MaterialTheme.spacing.medium).fillMaxWidth(0.68f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                onClick = { catchSpot = null },
            ) {
                androidx.compose.material3.Text(
                    "${sp.name}: ${spotCatches.size} prise(s)\nToucher pour masquer",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (spots.isEmpty()) {
            androidx.compose.material3.Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(MaterialTheme.spacing.medium),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            ) {
                androidx.compose.material3.Text(
                    "Appuie longtemps sur la carte pour ajouter un spot",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        FloatingActionButton(
            modifier = Modifier.align(Alignment.BottomEnd).padding(MaterialTheme.spacing.medium),
            onClick = {
                if (hasLocationPermission) {
                    viewModel.onEvent(MapEvent.RecenterToMyLocation)
                } else {
                    requestLocationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        )
                    )
                }
            },
        ) {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = "Centrer sur ma position",
            )
        }
    }
}
