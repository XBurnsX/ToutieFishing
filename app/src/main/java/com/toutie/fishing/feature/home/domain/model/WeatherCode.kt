package com.toutie.fishing.feature.home.domain.model

enum class WeatherCode(val code: Int, val description: String) {
    CLEAR_SKY(0, "Ciel dégagé"),
    MAINLY_CLEAR(1, "Surtout dégagé"),
    PARTLY_CLOUDY(2, "Partiellement nuageux"),
    OVERCAST(3, "Couvert"),
    FOG(45, "Brouillard"),
    DEPOSITING_RIME_FOG(48, "Brouillard givrant"),
    DRIZZLE_LIGHT(51, "Bruine légère"),
    DRIZZLE_MODERATE(53, "Bruine modérée"),
    DRIZZLE_DENSE(55, "Forte bruine"),
    FREEZING_DRIZZLE(56, "Bruine verglaçante"),
    FREEZING_DRIZZLE_DENSE(57, "Forte bruine verglaçante"),
    RAIN_SLIGHT(61, "Pluie légère"),
    RAIN_MODERATE(63, "Pluie modérée"),
    RAIN_HEAVY(65, "Forte pluie"),
    FREEZING_RAIN(66, "Pluie verglaçante"),
    FREEZING_RAIN_HEAVY(67, "Forte pluie verglaçante"),
    SNOW_FALL_SLIGHT(71, "Neige légère"),
    SNOW_FALL_MODERATE(73, "Neige modérée"),
    SNOW_FALL_HEAVY(75, "Forte neige"),
    SNOW_GRAINS(77, "Grains de neige"),
    RAIN_SHOWERS_SLIGHT(80, "Averses légères"),
    RAIN_SHOWERS_MODERATE(81, "Averses modérées"),
    RAIN_SHOWERS_VIOLENT(82, "Averses violentes"),
    SNOW_SHOWERS(85, "Averses de neige"),
    SNOW_SHOWERS_HEAVY(86, "Fortes averses de neige"),
    THUNDERSTORM_SLIGHT(95, "Orage léger"),
    THUNDERSTORM_WITH_HAIL(96, "Orage avec grêle"),
    THUNDERSTORM_WITH_HAIL_HEAVY(99, "Fort orage avec grêle");

    companion object {
        fun Int.findByCode(): WeatherCode? {
            return entries.find { it.code == this }
        }
    }
}
