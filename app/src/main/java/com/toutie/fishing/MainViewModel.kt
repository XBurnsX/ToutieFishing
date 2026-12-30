package com.toutie.fishing

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.toutie.fishing.core.common.navigation.Route
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor() : ViewModel() {

    var splashCondition by mutableStateOf(false)
        private set

    var startDestionation by mutableStateOf(Route.MainNavigation.route)
        private set
}
