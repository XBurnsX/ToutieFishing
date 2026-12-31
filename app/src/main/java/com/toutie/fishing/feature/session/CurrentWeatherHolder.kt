package com.toutie.fishing.feature.session

import com.toutie.fishing.feature.home.domain.model.Weather
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Garde la dernière météo chargée par l'Accueil pour que l'écran de session la réutilise. */
@Singleton
class CurrentWeatherHolder @Inject constructor() {
    private val _weather = MutableStateFlow<Weather?>(null)
    val weather: StateFlow<Weather?> = _weather.asStateFlow()

    fun set(weather: Weather?) {
        _weather.value = weather
    }
}
