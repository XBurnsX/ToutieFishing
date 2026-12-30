package com.toutie.fishing.feature.score

import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query

interface ScoreApi {
    @GET("forecast")
    suspend fun forecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly")
        hourly: String = "temperature_2m,pressure_msl,wind_speed_10m,wind_gusts_10m,precipitation",
        @Query("daily") daily: String = "sunrise,sunset",
        @Query("models") models: String = "ecmwf_ifs025",
        @Query("wind_speed_unit") windUnit: String = "kmh",
        @Query("timezone") timezone: String = "UTC",
        @Query("past_days") pastDays: Int = 7,
        @Query("forecast_days") forecastDays: Int = 3,
    ): ScoreResponse
}

data class ScoreResponse(val hourly: HourlyDto?, val daily: DailyDto?)

data class HourlyDto(
    val time: List<String>,
    val temperature_2m: List<Double?>,
    val pressure_msl: List<Double?>,
    val wind_speed_10m: List<Double?>,
    val wind_gusts_10m: List<Double?>,
    val precipitation: List<Double?>,
)

data class DailyDto(val sunrise: List<String>, val sunset: List<String>)

/** Résultat prêt pour l'écran: score de l'heure actuelle et des heures suivantes. */
data class ScoreResult(val now: HourScore, val upcoming: List<HourScore>)

@Singleton
class ScoreRepository @Inject constructor(retrofit: Retrofit) {
    private val api = retrofit.create(ScoreApi::class.java)

    suspend fun load(lat: Double, lon: Double): ScoreResult? {
        val r = api.forecast(lat, lon)
        val h = r.hourly ?: return null
        val d = r.daily ?: return null
        val weather =
            HourlyWeather(
                times = h.time.map { LocalDateTime.parse(it) },
                airTemp = h.temperature_2m,
                pressure = h.pressure_msl,
                windSpeed = h.wind_speed_10m,
                gusts = h.wind_gusts_10m,
                precip = h.precipitation,
                sunrises = d.sunrise.map { LocalDateTime.parse(it) },
                sunsets = d.sunset.map { LocalDateTime.parse(it) },
            )
        val nowUtc = LocalDateTime.now(ZoneOffset.UTC).withMinute(0).withSecond(0).withNano(0)
        val start = weather.times.indexOfFirst { !it.isBefore(nowUtc) }
        if (start < 0) return null
        val scores =
            (start until (start + 24).coerceAtMost(weather.times.size)).mapNotNull {
                BrookTroutProfile.scoreAt(weather, it)
            }
        val first = scores.firstOrNull() ?: return null
        return ScoreResult(first, scores.drop(1))
    }
}
