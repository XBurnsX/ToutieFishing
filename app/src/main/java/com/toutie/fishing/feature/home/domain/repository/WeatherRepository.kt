package com.toutie.fishing.feature.home.domain.repository

import com.toutie.fishing.core.common.util.Resource
import com.toutie.fishing.feature.home.domain.model.Weather
import kotlinx.coroutines.flow.Flow

interface WeatherRepository {

    fun getWeather(latitude: Double, longitude: Double): Flow<Resource<Weather>>
}
