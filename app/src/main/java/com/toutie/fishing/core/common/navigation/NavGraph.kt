package com.toutie.fishing.core.common.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController

@Composable
fun NavGraph(startDestination: String) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = startDestination) {
        navigation(
            route = Route.MainNavigation.route,
            startDestination = Route.MainNavigator.route,
        ) {
            composable(route = Route.MainNavigator.route) { MainNavigator() }
        }
    }
}
