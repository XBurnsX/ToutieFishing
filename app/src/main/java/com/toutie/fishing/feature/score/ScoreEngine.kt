package com.toutie.fishing.feature.score

import java.time.Duration
import java.time.LocalDateTime

/** Données météo horaires (heures UTC) utilisées par le score. */
data class HourlyWeather(
    val times: List<LocalDateTime>,
    val airTemp: List<Double?>,
    val pressure: List<Double?>,
    val windSpeed: List<Double?>,
    val gusts: List<Double?>,
    val precip: List<Double?>,
    val sunrises: List<LocalDateTime>,
    val sunsets: List<LocalDateTime>,
)

/** Points obtenus par facteur, pour que l'écran puisse expliquer le score. */
data class ScoreParts(
    val light: Int,
    val wind: Int,
    val rain: Int,
    val pressure: Int,
    val water: Int,
)

data class HourScore(
    val time: LocalDateTime,
    val total: Int,
    val parts: ScoreParts,
    val waterTempC: Double,
    val pressureHpa: Double?,
    val gustKmh: Double?,
)

enum class ScoreBand(val label: String, val min: Int) {
    BAD("Mauvais", 0),
    WEAK("Faible", 30),
    OK("Correct", 50),
    GOOD("Bon", 70);

    companion object {
        fun of(score: Int) = entries.last { score >= it.min }
    }
}

/**
 * Profil « truite mouchetée » (lacs et ruisseaux, sans marée).
 * Points: lumière 25, vent 20, pluie 15, pression 20, eau 20 = 100.
 * Ces règles de départ sont à ajuster avec les vraies prises.
 */
object BrookTroutProfile {
    private const val WATER_WINDOW_HOURS = 120

    fun scoreAt(w: HourlyWeather, index: Int): HourScore? {
        val pressure = w.pressure.getOrNull(index) ?: return null
        val gust = w.gusts.getOrNull(index) ?: w.windSpeed.getOrNull(index) ?: return null
        val t = w.times[index]

        val prev = w.pressure.getOrNull(index - 3)
        val dp = if (prev != null) pressure - prev else 0.0

        var rainSum = 0.0
        var rainCount = 0
        for (k in (index - 1)..(index + 1)) {
            w.precip.getOrNull(k)?.let {
                rainSum += it
                rainCount++
            }
        }
        val rainPerHour = if (rainCount > 0) rainSum / rainCount else 0.0

        val water = estimateWaterTemp(w, index)

        val parts =
            ScoreParts(
                light = light(w, t),
                wind = wind(gust),
                rain = rain(rainPerHour),
                pressure = pressure(pressure, dp),
                water = waterPoints(water),
            )
        val total = parts.light + parts.wind + parts.rain + parts.pressure + parts.water
        return HourScore(t, total, parts, water, pressure, gust)
    }

    /** Estimation: moyenne de l'air des 5 derniers jours, jamais sous 0 °C. */
    fun estimateWaterTemp(w: HourlyWeather, index: Int): Double {
        val from = (index - WATER_WINDOW_HOURS).coerceAtLeast(0)
        var sum = 0.0
        var n = 0
        for (k in from..index) {
            w.airTemp.getOrNull(k)?.let {
                sum += it
                n++
            }
        }
        val mean = if (n > 0) sum / n else 0.0
        return mean.coerceAtLeast(0.0)
    }

    private fun light(w: HourlyWeather, t: LocalDateTime): Int {
        val events = w.sunrises + w.sunsets
        val nearest =
            events.minOfOrNull { Math.abs(Duration.between(t, it).toMinutes()) / 60.0 } ?: 99.0
        val isDay = w.sunrises.indices.any { i ->
            val rise = w.sunrises[i]
            val set = w.sunsets.getOrNull(i) ?: return@any false
            !t.isBefore(rise) && !t.isAfter(set)
        }
        return when {
            nearest <= 1.0 -> 25
            nearest <= 2.0 -> 18
            isDay -> 10
            else -> 4
        }
    }

    private fun wind(gustKmh: Double): Int =
        when {
            gustKmh <= 15 -> 20
            gustKmh <= 25 -> 17
            gustKmh <= 35 -> 12
            gustKmh <= 45 -> 7
            gustKmh <= 60 -> 3
            else -> 0
        }

    private fun rain(mmPerHour: Double): Int =
        when {
            mmPerHour <= 0.0 -> 15
            mmPerHour < 0.3 -> 12
            mmPerHour < 1.0 -> 8
            mmPerHour < 2.5 -> 4
            else -> 1
        }

    private fun pressure(hpa: Double, change3h: Double): Int {
        var p =
            when {
                change3h >= 1 && change3h <= 3 -> 20
                Math.abs(change3h) < 1 -> 16
                change3h < -3 -> 6
                change3h < -1 -> 12
                else -> 12 // forte hausse
            }
        if (hpa < 998) p -= 4
        if (hpa > 1030) p -= 2
        return p.coerceAtLeast(0)
    }

    /** Truite mouchetée: eau idéale 11–16 °C, stress vers 21 °C. */
    private fun waterPoints(c: Double): Int =
        when {
            c >= 21 -> 0
            c >= 18 -> 9
            c > 16 -> 15
            c >= 11 -> 20
            c >= 8 -> 15
            c >= 5 -> 9
            c >= 2 -> 5
            else -> 2
        }
}
