package com.toutie.fishing.feature.home.presentation

import android.Manifest
import android.app.Activity.RESULT_OK
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.filled.Phishing
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import com.toutie.fishing.core.common.component.FishPullToRefresh
import com.toutie.fishing.core.common.theme.ToutieFishingTheme
import com.toutie.fishing.core.common.theme.spacing
import com.toutie.fishing.core.common.util.getReadableLocation
import com.toutie.fishing.core.firebase.firestore.domain.model.Logbook
import com.toutie.fishing.feature.home.presentation.component.HomeStats
import com.toutie.fishing.feature.home.presentation.component.OpenMeteoCredit
import com.toutie.fishing.feature.home.presentation.component.RecentCatches
import com.toutie.fishing.feature.home.presentation.component.ViewAllRecentCatches
import com.toutie.fishing.feature.home.presentation.component.WeatherCard
import com.toutie.fishing.feature.logbook.common.mapper.toToDetailState
import com.toutie.fishing.feature.logbook.common.state.ToDetailState
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    snackbarHostState: SnackbarHostState,
    onNavigateToDetail: (ToDetailState) -> Unit,
    onStartFishing: (Long?) -> Unit,
    onCityChange: (String?) -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    val activeSession by viewModel.activeSession.collectAsState()
    val weatherState by viewModel.weatherState.collectAsState()
    val scoreState by viewModel.scoreState.collectAsState()
    val logbooksState by viewModel.logbooksState.collectAsState()
    val catchesVm = androidx.hilt.navigation.compose.hiltViewModel<HomeCatchesViewModel>()
    val sessionCatches by catchesVm.catches.collectAsState()
    val allSessions by catchesVm.sessions.collectAsState()
    val allLosses by catchesVm.losses.collectAsState()
    val pullToRefreshState =
        com.github.fengdai.compose.pulltorefresh.rememberPullToRefreshState(
            isRefreshing = state.isLoading
        )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isLocationEnabled by viewModel.isLocationEnabled.collectAsState()
    val locationRequestLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult()
        ) { activityResult ->
            if (activityResult.resultCode == RESULT_OK) {
                // User has enabled location
                Timber.d("Localisation activée")
                viewModel.onEvent(HomeEvent.GetWeather)
            } else {
                if (!isLocationEnabled) {
                    // If the user cancels, still make a check and then give a snackbar
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val result =
                            snackbarHostState.showSnackbar(
                                message = "La localisation est nécessaire pour la météo",
                                actionLabel = "Activer",
                                duration = SnackbarDuration.Long,
                            )
                        when (result) {
                            SnackbarResult.ActionPerformed -> {
                                val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                context.startActivity(intent)
                            }

                            SnackbarResult.Dismissed -> {
                                Timber.d("Snackbar dismissed")
                            }
                        }
                    }
                }
            }
        }

    // Permission de position (runtime Android): sans elle, ni la météo ni le score ne peuvent se calculer.
    fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    var locationPermissionGranted by rememberSaveable { mutableStateOf(hasLocationPermission()) }
    val locationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            locationPermissionGranted = hasLocationPermission()
            if (locationPermissionGranted) {
                viewModel.onEvent(HomeEvent.GetWeather)
            } else {
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result =
                        snackbarHostState.showSnackbar(
                            message = "La position est nécessaire pour la météo et le score de pêche",
                            actionLabel = "Réglages",
                            duration = SnackbarDuration.Long,
                        )
                    if (result == SnackbarResult.ActionPerformed) {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:" + context.packageName).toUri())
                        )
                    }
                }
            }
        }
    LaunchedEffect(Unit) {
        if (!locationPermissionGranted) {
            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    // Retour des réglages de l'appli après avoir accordé la permission à la main: on recharge la météo.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME && !locationPermissionGranted && hasLocationPermission()) {
                    locationPermissionGranted = true
                    viewModel.onEvent(HomeEvent.GetWeather)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(key1 = isLocationEnabled, key2 = locationPermissionGranted) {
        if (!isLocationEnabled && locationPermissionGranted) {
            try {
                viewModel.onEvent(
                    HomeEvent.EnableLocationRequest(context = context) {
                        locationRequestLauncher.launch(it)
                    }
                )
            } catch (e: Exception) {
                Timber.e(e)
            }
        }
    }

    LaunchedEffect(key1 = Unit) {
        viewModel.eventFlow.collectLatest { event ->
            when (event) {
                is HomeViewModel.UIEvent.ShowSnackbar -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(message = event.message)
                }
            }
        }
    }

    val city = androidx.compose.runtime.remember(weatherState.lat, weatherState.lon) { getReadableLocation(weatherState.lat, weatherState.lon, context) }
    LaunchedEffect(city) { onCityChange(city) }

    FishPullToRefresh(
        state = pullToRefreshState,
        onRefresh = { viewModel.onEvent(HomeEvent.PullToRefresh) },
    ) {
        HomeContent(
            weatherState = weatherState,
            scoreState = scoreState,
            context = context,
            city = city,
            logbooksState = logbooksState,
            sessionCatches = sessionCatches,
            sessions = allSessions,
            losses = allLosses,
            onCatchClick = {
                it?.let { logbook ->
                    onNavigateToDetail(logbook.toToDetailState(isInEditMode = false))
                }
            },
            hasActiveSession = activeSession != null,
            onStartFishing = { onStartFishing(activeSession?.id) },
        )
    }
}

@Composable
fun HomeContent(
    modifier: Modifier = Modifier,
    context: Context,
    weatherState: WeatherState,
    scoreState: ScoreUiState,
    city: String?,
    logbooksState: LogbooksState,
    sessionCatches: List<com.toutie.fishing.core.local.db.SessionCatchEntity> = emptyList(),
    sessions: List<com.toutie.fishing.core.local.db.SessionEntity> = emptyList(),
    losses: List<com.toutie.fishing.core.local.db.LureLossEntity> = emptyList(),
    onCatchClick: (logbook: Logbook?) -> Unit,
    hasActiveSession: Boolean = false,
    onStartFishing: () -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = MaterialTheme.spacing.small)
                .then(modifier)
    ) {
        androidx.compose.material3.Button(
            onClick = onStartFishing,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            modifier =
                Modifier.padding(horizontal = MaterialTheme.spacing.medium)
                    .fillMaxWidth()
                    .height(56.dp),
        ) {
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Outlined.PlayArrow,
                contentDescription = null,
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(horizontal = 5.dp))
            androidx.compose.material3.Text(
                if (hasActiveSession) "Reprendre la session" else "Commencer à pêcher",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(horizontal = 5.dp))
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
            )
        }
        Spacer(modifier = Modifier.height(13.dp))
        com.toutie.fishing.feature.home.presentation.component.HomePanel(
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium),
            result = scoreState.result,
            scoreLoading = scoreState.isLoading,
            weather = weatherState.weather,
            city = city,
        )
        Spacer(modifier = Modifier.height(20.dp))
        com.toutie.fishing.feature.home.presentation.component.HomeFishing(
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium),
            logbooks = logbooksState.logbooks,
            catches = sessionCatches,
            sessions = sessions,
            losses = losses,
        )
        Spacer(modifier = Modifier.height(12.dp))
        com.toutie.fishing.feature.home.presentation.component.HomeRecent(
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.medium),
            logbooks = logbooksState.logbooks,
            catches = sessionCatches,
            onCatchClick = onCatchClick,
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacing.large))
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeContentPreview() {
    ToutieFishingTheme {
        Surface {
            HomeContent(
                weatherState = WeatherState(),
                scoreState = ScoreUiState(),
                city = "Tokyo",
                context = LocalContext.current,
                onCatchClick = {},
                onStartFishing = {},
                logbooksState =
                    LogbooksState(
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
                            )
                    ),
            )
        }
    }
}
