package com.toutie.fishing.feature.home.presentation

import androidx.compose.runtime.Immutable
import com.toutie.fishing.core.firebase.firestore.domain.model.Logbook
import com.toutie.fishing.feature.home.domain.model.Weather
import com.toutie.fishing.feature.score.ScoreResult

data class HomeState(val isLoading: Boolean = false)

data class WeatherState(
    val isLoading: Boolean = false,
    val weather: Weather? = null,
    val lat: Double? = null,
    val lon: Double? = null,
)

@Immutable
data class LogbooksState(
    val isLoading: Boolean = false,
    val logbooks: List<Logbook?>? = emptyList(),
)

data class ScoreUiState(val isLoading: Boolean = false, val result: ScoreResult? = null)
