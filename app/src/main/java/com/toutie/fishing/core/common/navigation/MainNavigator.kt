package com.toutie.fishing.core.common.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.Phishing
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Anchor
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.toutie.fishing.feature.equipment.EquipmentAddScreen
import com.toutie.fishing.feature.equipment.EquipmentCategory
import com.toutie.fishing.feature.equipment.EquipmentCategoryScreen
import com.toutie.fishing.feature.equipment.EquipmentDetailScreen
import com.toutie.fishing.feature.equipment.EquipmentScreen
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.toutie.fishing.R
import com.toutie.fishing.core.common.component.BottomNavigationItem
import com.toutie.fishing.core.common.component.FishAlertDialog
import com.toutie.fishing.core.common.component.FishBottomNavigation
import com.toutie.fishing.core.common.component.FishTopAppBar
import com.toutie.fishing.core.common.navigation.SavedStateKey.TO_DETAIL_STATE
import com.toutie.fishing.core.common.util.scaleInAndOutAnimationComposable
import com.toutie.fishing.core.common.util.slideContainerAnimationComposable
import com.toutie.fishing.core.common.util.slideHorizontallyAnimationComposable
import com.toutie.fishing.feature.about.AboutScreen
import com.toutie.fishing.feature.home.presentation.HomeScreen
import com.toutie.fishing.feature.logbook.add_catch.presentation.AddCatchScreen
import com.toutie.fishing.feature.logbook.catch_detail.CatchDetailEvent
import com.toutie.fishing.feature.logbook.catch_detail.CatchDetailScreen
import com.toutie.fishing.feature.logbook.catch_detail.CatchDetailViewModel
import com.toutie.fishing.feature.logbook.catches.CatchesScreen
import com.toutie.fishing.feature.logbook.common.state.ToDetailState
import com.toutie.fishing.feature.map.presentation.MapScreen
import com.toutie.fishing.feature.profile.presentation.ProfileEvent
import com.toutie.fishing.feature.profile.presentation.ProfileScreen
import com.toutie.fishing.feature.profile.presentation.ProfileViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainNavigator() {

    val bottomNavigationItems = remember {
        listOf(
            BottomNavigationItem(
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                text = "Accueil",
            ),
            BottomNavigationItem(
                selectedIcon = Icons.Filled.Map,
                unselectedIcon = Icons.Outlined.Map,
                text = "Carte",
            ),
            BottomNavigationItem(selectedIcon = null, unselectedIcon = null, text = null),
            BottomNavigationItem(
                selectedIcon = Icons.Filled.Anchor,
                unselectedIcon = Icons.Outlined.Anchor,
                text = "Prises",
            ),
            BottomNavigationItem(
                selectedIcon = Icons.Filled.Person,
                unselectedIcon = Icons.Outlined.Person,
                text = "Profil",
            ),
        )
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    var selectedItem by rememberSaveable { mutableIntStateOf(0) }
    selectedItem =
        when (currentRoute) {
            Route.HomeScreen.route -> 0
            Route.MapScreen.route -> 1
            Route.CatchesScreen.route -> 3
            Route.ProfileScreen.route,
            Route.StatsScreen.route,
            Route.BackupScreen.route,
            Route.SettingsScreen.route,
            Route.SolEfficacyScreen.route,
            Route.SpotsScreen.route,
            Route.SpotDetailScreen.route,
            Route.EquipmentScreen.route,
            Route.EquipmentCategoryScreen.route,
            Route.EquipmentAddScreen.route,
            Route.EquipmentDetailScreen.route -> 4
            else -> 0
        }

    var isBottomBarVisible by rememberSaveable { mutableStateOf(true) }

    isBottomBarVisible =
        when (currentRoute) {
            Route.CatchDetailScreen.route -> false
            Route.AddCatchScreen.route -> false
            Route.AboutScreen.route -> false
            Route.EquipmentAddScreen.route -> false
            Route.EquipmentDetailScreen.route -> false
            else -> true
        }

    var isTopAppBarElevated by remember { mutableStateOf(false) }

    isTopAppBarElevated =
        when (currentRoute) {
            Route.ProfileScreen.route -> true
            Route.MapScreen.route -> true
            else -> false
        }

    var scaffoldViewState by remember { mutableStateOf(ScaffoldViewState()) }

    val snackbarHostState = remember { SnackbarHostState() }

    val scrollBehavior: TopAppBarScrollBehavior =
        TopAppBarDefaults.pinnedScrollBehavior(canScroll = { false })

    val scope = rememberCoroutineScope()

    val catchesListState = rememberLazyListState()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            FishTopAppBar(
                title = scaffoldViewState.topAppBarTitle,
                navigationIcon = scaffoldViewState.navigationIcon,
                onBackClick = scaffoldViewState.onBackClick,
                onActionClick = scaffoldViewState.onActionClick,
                trailingText = scaffoldViewState.topAppBarTrailingText,
                trailingPin = scaffoldViewState.topAppBarTrailingPin,
                scrollBehavior = scrollBehavior,
                containerColor = null,
            )
        },
        bottomBar = {
            if (isBottomBarVisible) {
                FishBottomNavigation(
                    items = bottomNavigationItems,
                    selected = selectedItem,
                    onItemClick = { index ->
                        when (index) {
                            0 -> navigateToTab(navController, Route.HomeScreen.route)
                            1 -> navigateToTab(navController, Route.MapScreen.route)

                            3 -> {
                                navigateToTab(navController, Route.CatchesScreen.route)
                                if (currentRoute == Route.CatchesScreen.route) {
                                    scope.launch { catchesListState.animateScrollToItem(0) }
                                }
                            }
                            4 -> navigateToTab(navController, Route.ProfileScreen.route)
                        }
                    },
                ) {
                    navController.navigate(Route.AddCatchScreen.route)
                }
            }
        },
    ) { contentPadding ->
        NavHost(
            navController = navController,
            startDestination = Route.HomeScreen.route,
            modifier = Modifier.padding(contentPadding),
        ) {
            composable(route = Route.HomeScreen.route) {
                var homeCity by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(key1 = homeCity) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Accueil",
                            navigationIcon = R.drawable.ic_launcher_foreground,
                            onBackClick = null,
                            topAppBarTrailingText = homeCity,
                            topAppBarTrailingPin = true,
                        )
                }
                HomeScreen(
                    onCityChange = { homeCity = it },
                    snackbarHostState = snackbarHostState,
                    onStartFishing = { activeId ->
                        navController.navigate(if (activeId != null) "activeSession/$activeId" else Route.SessionScreen.route)
                    },
                    onNavigateToDetail = { toDetailState ->
                        navigateToDetail(navController, toDetailState)
                    },
                )
            }
            slideContainerAnimationComposable(route = Route.CatchesScreen.route) {
                var catchesCount by remember { mutableStateOf<Int?>(null) }
                LaunchedEffect(key1 = catchesCount) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Prises",
                            navigationIcon = null,
                            onBackClick = null,
                            topAppBarTrailingText = catchesCount?.let { "$it prise${if (it == 1) "" else "s"}" },
                        )
                }
                CatchesScreen(
                    onCountChange = { catchesCount = it },
                    snackbarHostState = snackbarHostState,
                    listState = catchesListState,
                    onNavigateToDetail = { toDetailState ->
                        navigateToDetail(navController, toDetailState)
                    },
                )
            }
            scaleInAndOutAnimationComposable(route = Route.AddCatchScreen.route) {
                val focusManager = LocalFocusManager.current

                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Ajouter une prise",
                            navigationIcon = null,
                            onBackClick = {
                                if (navController.canGoBack) {
                                    focusManager.clearFocus()
                                    navController.navigateUp()
                                }
                            },
                        )
                }
                AddCatchScreen(
                    snackbarHostState = snackbarHostState,
                    onUploadSuccess = { navController.popBackStack() },
                )
            }
            composable(route = Route.MapScreen.route) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Carte",
                            navigationIcon = null,
                            onBackClick = null,
                        )
                }
                MapScreen(
                    snackbarHostState = snackbarHostState,
                    onNavigateToDetail = { toDetailState ->
                        navigateToDetail(navController, toDetailState)
                    },
                )
            }
            slideContainerAnimationComposable(route = Route.ProfileScreen.route) {
                val viewModel = hiltViewModel<ProfileViewModel>()

                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Profil",
                            navigationIcon = null,
                            onBackClick = null,
                            onActionClick = { viewModel.onEvent(ProfileEvent.ShowMoreOption(true)) },
                        )
                }
                ProfileScreen(
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    onAboutClick = { navController.navigate(Route.AboutScreen.route) },
                    onEquipmentClick = { navController.navigate(Route.EquipmentScreen.route) },
                    onStatsClick = { navController.navigate(Route.StatsScreen.route) },
                    onSpotsClick = { navController.navigate(Route.SpotsScreen.route) },
                    onBackupClick = { navController.navigate(Route.BackupScreen.route) },
                    onSettingsClick = { navController.navigate(Route.SettingsScreen.route) },
                )
            }
            slideHorizontallyAnimationComposable(route = Route.CatchDetailScreen.route) {
                val viewModel = hiltViewModel<CatchDetailViewModel>()
                val state by viewModel.state.collectAsState()

                var openDiscardFishAlertDialog by rememberSaveable { mutableStateOf(false) }

                if (openDiscardFishAlertDialog) {
                    FishAlertDialog(
                        onDismissRequest = { openDiscardFishAlertDialog = false },
                        onConfirmation = {
                            openDiscardFishAlertDialog = false
                            navController.navigateUp()
                            navController.previousBackStackEntry
                                ?.savedStateHandle
                                ?.clearSavedStateProvider(TO_DETAIL_STATE)
                        },
                        dialogTitle = "Abandonner les changements",
                        dialogText = "Si tu retournes en arrière, tes changements seront perdus.",
                        isDestructiveType = true,
                        confirmText = "Abandonner",
                        dismissText = "Garder",
                    )
                }

                LaunchedEffect(key1 = state.isInEditMode) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Détail de la prise",
                            navigationIcon = null,
                            onBackClick = {
                                if (state.isInEditMode) openDiscardFishAlertDialog = true
                                else {
                                    if (navController.canGoBack) {
                                        navController.navigateUp()
                                        navController.previousBackStackEntry
                                            ?.savedStateHandle
                                            ?.clearSavedStateProvider(TO_DETAIL_STATE)
                                    }
                                }
                            },
                            onActionClick =
                                if (!state.isInEditMode) {
                                    { viewModel.onEvent(CatchDetailEvent.MoreOption(true)) }
                                } else null,
                        )
                }

                navController.previousBackStackEntry
                    ?.savedStateHandle
                    ?.get<ToDetailState>(TO_DETAIL_STATE)
                    ?.let { logbook ->
                        CatchDetailScreen(
                            viewModel = viewModel,
                            state = state,
                            detailState = logbook,
                            onUploadSuccess = { navController.popBackStack() },
                            snackbarHostState = snackbarHostState,
                        )
                    }
            }

            slideHorizontallyAnimationComposable(route = Route.SessionScreen.route) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Session de pêche",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                com.toutie.fishing.feature.session.SessionScreen(
                    onStarted = { id -> navController.navigate("activeSession/$id") { popUpTo(Route.SessionScreen.route) { inclusive = true } } },
                    onRodsClick = { navController.navigate("equipmentCategory/CANNES") },
                )
            }

            slideHorizontallyAnimationComposable(
                route = Route.ActiveSessionScreen.route,
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Session de pêche",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                com.toutie.fishing.feature.session.ActiveSessionScreen(
                    onClose = { navController.popBackStack(Route.HomeScreen.route, false) }
                )
            }

            slideHorizontallyAnimationComposable(route = Route.SpotsScreen.route) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Mes spots",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                com.toutie.fishing.feature.spots.SpotsScreen(onOpen = { navController.navigate("spotDetail/$it") })
            }

            slideHorizontallyAnimationComposable(
                route = Route.SpotDetailScreen.route,
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Spot",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                val detailVm = hiltViewModel<com.toutie.fishing.feature.spots.SpotDetailViewModel>()
                com.toutie.fishing.feature.spots.SpotDetailScreen(
                    viewModel = detailVm,
                    onStart = {
                        detailVm.startHere()
                        navController.navigate(Route.SessionScreen.route)
                    },
                )
            }

            slideHorizontallyAnimationComposable(route = Route.StatsScreen.route) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Mes statistiques",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                com.toutie.fishing.feature.stats.StatsScreen()
            }

            slideHorizontallyAnimationComposable(route = Route.SettingsScreen.route) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Paramètres",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                com.toutie.fishing.feature.settings.SettingsScreen(
                    onBackupClick = { navController.navigate(Route.BackupScreen.route) },
                    onSolEfficacyClick = { navController.navigate(Route.SolEfficacyScreen.route) },
                )
            }

            slideHorizontallyAnimationComposable(route = Route.SolEfficacyScreen.route) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Suggestions de Toutie",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                com.toutie.fishing.feature.settings.SolEfficacyScreen()
            }

            slideHorizontallyAnimationComposable(route = Route.BackupScreen.route) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Sauvegarde et restauration",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                com.toutie.fishing.feature.backup.BackupScreen()
            }

            slideHorizontallyAnimationComposable(route = Route.EquipmentScreen.route) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Mon équipement",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                EquipmentScreen(
                    onCategoryClick = { navController.navigate("equipmentCategory/${it.name}") }
                )
            }

            slideHorizontallyAnimationComposable(
                route = Route.EquipmentCategoryScreen.route,
                arguments = listOf(navArgument("category") { type = NavType.StringType }),
            ) { entry ->
                val cat = EquipmentCategory.fromKey(entry.arguments?.getString("category"))
                LaunchedEffect(key1 = cat) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = cat.label,
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                EquipmentCategoryScreen(
                    category = cat,
                    onItemClick = { navController.navigate("equipmentDetail/$it") },
                    onAddClick = { navController.navigate("equipmentAdd/${cat.name}") },
                )
            }

            slideHorizontallyAnimationComposable(
                route = Route.EquipmentAddScreen.route,
                arguments = listOf(navArgument("category") { type = NavType.StringType }),
            ) { entry ->
                val cat = EquipmentCategory.fromKey(entry.arguments?.getString("category"))
                LaunchedEffect(key1 = cat) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = cat.newTitle,
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                EquipmentAddScreen(onSaved = { navController.popBackStack() })
            }

            slideHorizontallyAnimationComposable(
                route = Route.EquipmentDetailScreen.route,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "Fiche",
                            navigationIcon = null,
                            onBackClick = { if (navController.canGoBack) navController.navigateUp() },
                        )
                }
                EquipmentDetailScreen(onDeleted = { navController.popBackStack() })
            }

            slideHorizontallyAnimationComposable(route = Route.AboutScreen.route) {
                LaunchedEffect(key1 = Unit) {
                    scaffoldViewState =
                        ScaffoldViewState(
                            topAppBarTitle = "À propos",
                            navigationIcon = null,
                            onBackClick = {
                                if (navController.canGoBack) navController.navigateUp()
                            },
                        )
                }
                AboutScreen()
            }
        }
    }
}

private fun navigateToTab(navController: NavController, route: String) {
    navController.navigate(route) {
        navController.graph.startDestinationRoute?.let { screenRoute ->
            popUpTo(screenRoute) { saveState = true }
        }
        launchSingleTop = true
        restoreState = true
    }
}

private fun navigateToDetail(navController: NavController, toDetailState: ToDetailState) {
    navController.currentBackStackEntry?.savedStateHandle?.set(TO_DETAIL_STATE, toDetailState)
    navController.navigate(route = Route.CatchDetailScreen.route)
}

val NavHostController.canGoBack: Boolean
    get() = this.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED
