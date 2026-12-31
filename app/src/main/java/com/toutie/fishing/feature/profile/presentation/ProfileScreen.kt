package com.toutie.fishing.feature.profile.presentation

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phishing
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import com.toutie.fishing.BuildConfig
import com.toutie.fishing.R
import com.toutie.fishing.core.common.component.FishFullscreenLoading
import com.toutie.fishing.core.common.theme.ToutieFishingTheme
import com.toutie.fishing.core.common.theme.spacing
import com.toutie.fishing.core.common.util.findActivity
import com.toutie.fishing.feature.paywall.presentation.PaywallBottomSheet
import com.toutie.fishing.feature.profile.domain.model.UserData
import com.toutie.fishing.feature.profile.presentation.component.ProfileMoreOptionBottomSheet
import com.toutie.fishing.feature.profile.presentation.component.ProfileTop
import com.toutie.fishing.feature.profile.presentation.component.SettingsSection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = hiltViewModel(),
    snackbarHostState: SnackbarHostState,
    onAboutClick: () -> Unit,
    onEquipmentClick: () -> Unit = {},
    onStatsClick: () -> Unit = {},
    onSpotsClick: () -> Unit = {},
    onBackupClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val profileMoreOptionBottomSheetState = rememberModalBottomSheetState()
    val paywallSheetState = rememberModalBottomSheetState()

    val scope = rememberCoroutineScope()

    val exportDataLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip")
        ) { uri ->
            if (uri != null) {
                viewModel.onEvent(ProfileEvent.ExportData(context, uri))
            }
        }

    LaunchedEffect(key1 = true) {
        viewModel.eventFlow.collectLatest { event ->
            when (event) {
                is ProfileViewModel.UIEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(message = event.message)
                }
            }
        }
    }

    ProfileContent(
        state = state,
        userData = state.userData,
        catches = state.catches,
        visits = state.visits,
        onEvent = { event ->
            when (event) {
                ProfileEvent.SignOut -> {
                    scope
                        .launch { profileMoreOptionBottomSheetState.hide() }
                        .invokeOnCompletion {
                            if (!profileMoreOptionBottomSheetState.isVisible) {
                                viewModel.onEvent(ProfileEvent.ShowMoreOption(false))
                            }
                        }
                }

                else -> Unit
            }
            viewModel.onEvent(event)
        },
        isLoading = state.isLoading || state.isExporting,
        showProfileMoreOptionBottomSheet = state.showProfileMoreOptionBottomSheet,
        profileMoreOptionBottomSheetState = profileMoreOptionBottomSheetState,
        appVersion = context.getString(R.string.version, BuildConfig.VERSION_NAME),
        onAboutClick = onAboutClick,
        onEquipmentClick = onEquipmentClick,
        onStatsClick = onStatsClick,
        onSpotsClick = onSpotsClick,
        onBackupClick = onBackupClick,
        onSettingsClick = onSettingsClick,
        planValue =
            if (state.isPlus) "ToutieFishing"
            else "Aucune limite",
        onExportDataClick = {
            val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            exportDataLauncher.launch("fishlog_export_$dateStamp.zip")
        },
        onPlanClick = {
            if (state.isPlus) {
                val intent =
                    Intent(
                        Intent.ACTION_VIEW,
                        "https://play.google.com/store/account/subscriptions?sku=fisch_plus_monthly&package=${context.packageName}"
                            .toUri(),
                    )
                context.startActivity(intent)
            } else {
                viewModel.onEvent(ProfileEvent.ShowPaywall(true))
            }
        },
    )

    if (state.showPaywallSheet) {
        PaywallBottomSheet(
            onDismissRequest = { viewModel.onEvent(ProfileEvent.ShowPaywall(false)) },
            sheetState = paywallSheetState,
            priceLabel = state.plusPriceLabel,
            onSubscribeClick = {
                context.findActivity()?.let { activity ->
                    viewModel.onEvent(ProfileEvent.SubscribeToPlus(activity))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileContent(
    state: ProfileState,
    userData: UserData?,
    catches: Int?,
    visits: Int?,
    isLoading: Boolean,
    showProfileMoreOptionBottomSheet: Boolean,
    profileMoreOptionBottomSheetState: SheetState,
    onEvent: (ProfileEvent) -> Unit,
    appVersion: String,
    onAboutClick: () -> Unit,
    onEquipmentClick: () -> Unit = {},
    onStatsClick: () -> Unit = {},
    onSpotsClick: () -> Unit = {},
    onBackupClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    planValue: String,
    onPlanClick: () -> Unit,
    onExportDataClick: () -> Unit,
) {
    if (showProfileMoreOptionBottomSheet) {
        ProfileMoreOptionBottomSheet(
            onDismissRequest = { onEvent(ProfileEvent.ShowMoreOption(false)) },
            sheetState = profileMoreOptionBottomSheetState,
            onSignOutClick = { onEvent(ProfileEvent.SignOut) },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.Start,
        ) {
            val toastContext = LocalContext.current
            val soon = {
                android.widget.Toast.makeText(toastContext, "Bientôt disponible", android.widget.Toast.LENGTH_SHORT).show()
            }
            Text(
                text = "Mon profil",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 24.dp, top = 24.dp, bottom = 12.dp),
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 24.dp),
                thickness = 2.dp,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(12.dp))
            ProfileMenuRow(Icons.Filled.BarChart, "Mes statistiques", onStatsClick)
            ProfileMenuRow(Icons.Filled.Phishing, "Mon équipement", onEquipmentClick)
            ProfileMenuRow(Icons.Filled.LocationOn, "Mes spots", onSpotsClick)
            ProfileMenuRow(Icons.Filled.Save, "Sauvegarde", onBackupClick)
            Spacer(Modifier.height(24.dp))
            ProfileMenuRow(Icons.Filled.Settings, "Paramètres", onSettingsClick)
        }
        if (isLoading) {
            FishFullscreenLoading()
        }
    }
}

@Composable
private fun ProfileMenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(text = label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview
@Composable
private fun ProfileContentPreview() {
    ToutieFishingTheme {
        Box(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
            ProfileContent(
                state = ProfileState(),
                userData =
                    UserData(
                        userId = "123",
                        userName = "John Doe",
                        email = "johndoe@gmail.com",
                        profilePictureUrl = "https://randomuser",
                    ),
                catches = null,
                visits = null,
                isLoading = false,
                showProfileMoreOptionBottomSheet = false,
                profileMoreOptionBottomSheetState = rememberModalBottomSheetState(),
                onEvent = {},
                appVersion = "Version 2.0.0",
                onAboutClick = {},
                planValue = "Aucune limite",
                onPlanClick = {},
                onExportDataClick = {},
            )
        }
    }
}
