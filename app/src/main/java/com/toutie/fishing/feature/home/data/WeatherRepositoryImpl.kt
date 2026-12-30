package com.toutie.fishing.feature.home.data

import com.toutie.fishing.core.common.util.Resource
import com.toutie.fishing.feature.home.data.mapper.toWeather
import com.toutie.fishing.feature.home.domain.model.Weather
import com.toutie.fishing.feature.home.domain.repository.WeatherRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow

class WeatherRepositoryImpl @Inject constructor(private val apiService: ApiService) :
    WeatherRepository {
    override fun getWeather(latitude: Double, longitude: Double): Flow<Resource<Weather>> =
        flow {
                emit(Resource.Loading())
                emit(Resource.Success(apiService.getWeather(latitude, longitude).toWeather()))
            }
            .catch { e -> emit(Resource.Error(e.message.toString())) }
}
