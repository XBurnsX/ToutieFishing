package com.toutie.fishing.feature.home.domain.usecase

import com.toutie.fishing.core.common.util.Resource
import com.toutie.fishing.feature.home.domain.model.Weather
import com.toutie.fishing.feature.home.domain.repository.WeatherRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class GetWeather @Inject constructor(private val weatherRepository: WeatherRepository) {
    operator fun invoke(latitude: Double, longitude: Double): Flow<Resource<Weather>> {
        return weatherRepository.getWeather(latitude, longitude)
    }
}
