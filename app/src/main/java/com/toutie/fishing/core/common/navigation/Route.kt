package com.toutie.fishing.core.common.navigation

sealed class Route(val route: String) {

    data object AppStartNavigation : Route("appStartNavigation")

    data object OnBoardingScreen : Route("onBoardingScreen")

    data object SignInNavigation : Route("signInNavigation")

    data object SignInScreen : Route("signInScreen")

    data object MainNavigation : Route("mainNavigation")

    data object MainNavigator : Route("mainNavigator")

    data object HomeScreen : Route("homeScreen")

    data object CatchesScreen : Route("catchesScreen")

    data object AddCatchScreen : Route("addCatchScreen")

    data object CatchDetailScreen : Route("catchDetailScreen")

    data object MapScreen : Route("mapScreen")

    data object ProfileScreen : Route("profileScreen")

    data object AboutScreen : Route("aboutScreen")

    data object SessionScreen : Route("sessionScreen")

    data object ActiveSessionScreen : Route("activeSession/{id}")

    data object SpotsScreen : Route("spotsScreen")

    data object SpotDetailScreen : Route("spotDetail/{id}")

    data object StatsScreen : Route("statsScreen")

    data object BackupScreen : Route("backupScreen")

    data object SettingsScreen : Route("settingsScreen")

    data object SolEfficacyScreen : Route("solEfficacyScreen")

    data object EquipmentScreen : Route("equipmentScreen")

    data object EquipmentCategoryScreen : Route("equipmentCategory/{category}")

    data object EquipmentAddScreen : Route("equipmentAdd/{category}")

    data object EquipmentDetailScreen : Route("equipmentDetail/{id}")
}
