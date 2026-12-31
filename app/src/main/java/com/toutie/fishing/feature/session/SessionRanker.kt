package com.toutie.fishing.feature.session

import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.feature.home.domain.model.WeatherCode
import org.json.JSONObject

data class RankedLure(
    val lure: EquipmentEntity,
    val score: Int,
    val reasons: List<String>,
    val speed: String,
    val technique: String,
)

/** Catégorie de ciel gardée avec chaque session pour les statistiques. Vide si la météo était inconnue. */
fun skyCategory(code: WeatherCode?): String =
    when (code) {
        null -> ""
        WeatherCode.CLEAR_SKY, WeatherCode.MAINLY_CLEAR -> "Ensoleillé"
        WeatherCode.PARTLY_CLOUDY -> "Partiellement nuageux"
        WeatherCode.OVERCAST -> "Couvert"
        WeatherCode.FOG, WeatherCode.DEPOSITING_RIME_FOG -> "Brouillard"
        WeatherCode.DRIZZLE_LIGHT, WeatherCode.DRIZZLE_MODERATE, WeatherCode.DRIZZLE_DENSE, WeatherCode.RAIN_SLIGHT,
        WeatherCode.RAIN_SHOWERS_SLIGHT -> "Pluie légère"
        WeatherCode.RAIN_MODERATE, WeatherCode.RAIN_HEAVY, WeatherCode.RAIN_SHOWERS_MODERATE, WeatherCode.RAIN_SHOWERS_VIOLENT,
        WeatherCode.FREEZING_DRIZZLE, WeatherCode.FREEZING_DRIZZLE_DENSE, WeatherCode.FREEZING_RAIN, WeatherCode.FREEZING_RAIN_HEAVY -> "Pluie"
        WeatherCode.THUNDERSTORM_SLIGHT, WeatherCode.THUNDERSTORM_WITH_HAIL, WeatherCode.THUNDERSTORM_WITH_HAIL_HEAVY -> "Orage"
        else -> "Neige"
    }

/** Part du ciel couverte, tirée du code météo (Open-Meteo ne donne pas le pourcentage ici). */
fun cloudiness(code: WeatherCode?): Double =
    when (code) {
        null -> 0.5
        WeatherCode.CLEAR_SKY -> 0.0
        WeatherCode.MAINLY_CLEAR -> 0.2
        WeatherCode.PARTLY_CLOUDY -> 0.5
        else -> 1.0
    }

/**
 * Classe les leurres du coffre pour un spot et la météo du moment. C'est un calcul local à partir des
 * scores estimés par l'IA à l'ajout du leurre: une estimation, pas un résultat mesuré.
 */
fun rankLures(
    lures: List<EquipmentEntity>,
    cloud: Double,
    clarity: String?,
    current: String?,
    species: List<String>,
    rodMinG: Double? = null,
    rodMaxG: Double? = null,
): List<RankedLure> {
    val targetSpecies = species.ifEmpty { listOf("Truite mouchetée") }
    return lures
        .filter { l -> l.weightG == null || ((rodMaxG == null || l.weightG <= rodMaxG) && (rodMinG == null || l.weightG >= rodMinG)) }
        .mapNotNull { lure ->
            val cond = runCatching { JSONObject(lure.conditions) }.getOrNull() ?: return@mapNotNull null
            val spec = runCatching { JSONObject(lure.species) }.getOrNull()
            if (cond.length() == 0) return@mapNotNull null

            var total = 0.0
            var weight = 0.0
            val reasons = mutableListOf<String>()

            // Espèces visées
            if (spec != null) {
                val s = targetSpecies.map { spec.optInt(it, 0) }.average()
                total += s * 0.4
                weight += 0.4
                if (s >= 70) reasons += "Bon pour ${targetSpecies.joinToString(" et ").lowercase()}"
            }
            // Luminosité (météo)
            val light = cond.optInt("ensoleille", 50) * (1 - cloud) + cond.optInt("nuageux", 50) * cloud
            total += light * 0.25
            weight += 0.25
            if (light >= 75) reasons += if (cloud >= 0.5) "Efficace par ciel couvert" else "Efficace au soleil"
            // Clarté de l'eau
            val claire = cond.optInt("eau_claire", 50)
            val trouble = cond.optInt("eau_trouble", 50)
            val water =
                when (clarity) {
                    "Claire" -> claire.toDouble()
                    "Trouble" -> trouble.toDouble()
                    "Légèrement trouble" -> (claire + trouble) / 2.0
                    else -> null
                }
            if (water != null) {
                total += water * 0.25
                weight += 0.25
                if (water >= 75) reasons += if (clarity == "Claire") "Bon en eau claire" else "Bon en eau trouble"
            }
            // Courant
            val level =
                when (current) {
                    "Faible" -> 0.5
                    "Moyen" -> 1.0
                    "Fort" -> 1.5
                    else -> 0.0
                }
            if (level > 0) {
                val w = 0.1 * level
                total += cond.optInt("courant", 50) * w
                weight += w
                if (cond.optInt("courant", 50) >= 75) reasons += "À l'aise dans le courant"
            }

            val advice = runCatching { JSONObject(lure.advice) }.getOrNull()
            RankedLure(
                lure = lure,
                score = if (weight > 0) (total / weight).toInt().coerceIn(0, 100) else 0,
                reasons = reasons.take(3),
                speed = advice?.optString("vitesse_recuperation").orEmpty(),
                technique = advice?.optString("technique").orEmpty(),
            )
        }
        .sortedByDescending { it.score }
}

/** Meilleur leurre, une variante similaire, puis un leurre d'un autre type (autre technique) si le coffre en a un. */
fun diversify(ranked: List<RankedLure>, solAlternatives: Set<Long>): List<Pair<RankedLure, String>> {
    if (ranked.isEmpty()) return emptyList()
    val first = ranked.first()
    val rest = ranked.drop(1)
    val similar = rest.firstOrNull { it.lure.subcategory == first.lure.subcategory || it.lure.id in solAlternatives }
    val different = rest.firstOrNull { it !== similar && it.lure.subcategory != first.lure.subcategory }
    val out = mutableListOf(first to "Meilleur choix")
    similar?.let { out += it to "Variante similaire" }
    different?.let { out += it to "Autre technique" }
    // S'il manque une catégorie, on complète avec les suivants.
    rest.filter { r -> out.none { it.first === r } }.take(3 - out.size).forEach { out += it to "Alternative" }
    return out
}

fun lureTitle(e: EquipmentEntity): String = listOf(e.brand, e.name).filter { it.isNotBlank() }.joinToString(" ")

fun fmtGrams(g: Double): String =
    if (g % 1.0 == 0.0) "${g.toInt()} g" else String.format(java.util.Locale.FRENCH, "%.1f g", g)

/** Couleur et poids, sous le nom, pour distinguer les variantes d'un même leurre. */
fun lureSub(e: EquipmentEntity): String {
    val len = runCatching { org.json.JSONObject(e.specs).optString("longueur_po") }.getOrNull()?.takeIf { it.isNotBlank() }
    return listOfNotNull(e.color.takeIf { it.isNotBlank() }, len?.let { "$it po" }, e.weightG?.let { fmtGrams(it) }).joinToString(" · ")
}
