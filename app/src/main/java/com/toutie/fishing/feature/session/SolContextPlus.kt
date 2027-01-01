package com.toutie.fishing.feature.session

import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.core.local.db.SessionCatchEntity
import com.toutie.fishing.core.local.db.SessionEntity
import com.toutie.fishing.core.local.db.SessionLureUseEntity
import com.toutie.fishing.core.local.db.SpotEntity
import com.toutie.fishing.feature.home.domain.model.Weather
import com.toutie.fishing.feature.spots.parseSpotZones
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan
import org.json.JSONArray
import org.json.JSONObject

/** Météo du moment, sous une forme simple (l'appli la tire de Weather; les tests la fabriquent à la main). */
data class WeatherSnap(val tempC: Double?, val sky: String?, val windKmh: Double?, val windDirDeg: Int?, val pressureHpa: Double?)

fun Weather?.snap(): WeatherSnap? =
    this?.current?.let { WeatherSnap(it.temperature2m, it.weatherCode?.description, it.windSpeed10m, it.windDirection10m, it.pressureMsl) }

/** Une condition de l'eau et d'où elle vient: "choisi par le pêcheur", "fiche du spot" ou "non précisé". */
data class SolCondition(val value: String?, val source: String)

data class SolConditions(val current: SolCondition, val clarity: SolCondition) {
    companion object {
        /** Les valeurs choisies par le pêcheur passent avant celles de la fiche du spot. */
        fun of(chosenCurrent: String?, chosenClarity: String?, spot: SpotEntity?, obsCurrent: String? = null, obsClarity: String? = null): SolConditions {
            fun pick(chosen: String?, fromSpot: String?, observed: String?) =
                when {
                    !observed.isNullOrBlank() -> SolCondition(observed, "observé par le pêcheur pendant la session")
                    !chosen.isNullOrBlank() -> SolCondition(chosen, "choisi par le pêcheur")
                    !fromSpot.isNullOrBlank() -> SolCondition(fromSpot, "fiche du spot")
                    else -> SolCondition(null, "non précisé")
                }
            return SolConditions(pick(chosenCurrent, spot?.current, obsCurrent), pick(chosenClarity, spot?.clarity, obsClarity))
        }
    }
}

/** Heure, lever et coucher du soleil, période de la journée. Tout est calculé sur l'appareil, sans réseau. */
object SolMoment {
    const val DEFAULT_LAT = 50.03
    const val DEFAULT_LNG = -66.87

    private fun sunEvent(date: LocalDate, lat: Double, lng: Double, rise: Boolean, zone: ZoneId): LocalDateTime? {
        val rad = Math.PI / 180.0
        val n = date.dayOfYear
        val lngHour = lng / 15.0
        val t = n + ((if (rise) 6.0 else 18.0) - lngHour) / 24.0
        val m = 0.9856 * t - 3.289
        var l = m + 1.916 * sin(m * rad) + 0.020 * sin(2 * m * rad) + 282.634
        l = ((l % 360) + 360) % 360
        var ra = Math.toDegrees(atan(0.91764 * tan(l * rad)))
        ra = ((ra % 360) + 360) % 360
        ra += floor(l / 90) * 90 - floor(ra / 90) * 90
        ra /= 15.0
        val sinDec = 0.39782 * sin(l * rad)
        val cosDec = cos(asin(sinDec))
        val cosH = (cos(90.833 * rad) - sinDec * sin(lat * rad)) / (cosDec * cos(lat * rad))
        if (cosH > 1 || cosH < -1) return null
        val h = (if (rise) 360 - Math.toDegrees(acos(cosH)) else Math.toDegrees(acos(cosH))) / 15.0
        val tt = h + ra - 0.06571 * t - 6.622
        val ut = (((tt - lngHour) % 24) + 24) % 24
        // L'heure UT peut tomber la veille ou le lendemain de la date locale: on garde celle dont la date locale est la bonne.
        return (-1L..1L).map { d ->
            Instant.ofEpochSecond(date.plusDays(d).atStartOfDay(ZoneId.of("UTC")).toEpochSecond() + (ut * 3600).toLong()).atZone(zone).toLocalDateTime()
        }.firstOrNull { it.toLocalDate() == date }
    }

    fun sun(date: LocalDate, lat: Double, lng: Double, zone: ZoneId = ZoneId.systemDefault()): Pair<LocalDateTime?, LocalDateTime?> =
        sunEvent(date, lat, lng, true, zone) to sunEvent(date, lat, lng, false, zone)

    /** Période de la journée, selon le soleil quand on le connaît. */
    fun period(now: LocalDateTime, rise: LocalDateTime?, set: LocalDateTime?): String {
        if (rise != null && set != null) {
            fun mins(a: LocalDateTime, b: LocalDateTime) = java.time.Duration.between(a, b).toMinutes()
            val r = mins(rise, now) // minutes depuis le lever
            val s = mins(now, set) // minutes avant le coucher
            return when {
                r < -40 || s < -40 -> "nuit"
                r < 0 -> "avant le lever"
                r <= 60 -> "aube"
                s < 0 -> "crépuscule"
                s <= 90 -> "fin d'après-midi"
                now.hour < 11 -> "matin"
                now.hour < 14 -> "midi"
                else -> "après-midi"
            }
        }
        return when (now.hour) {
            in 5..10 -> "matin"
            in 11..13 -> "midi"
            in 14..17 -> "après-midi"
            in 18..20 -> "soir"
            else -> "nuit"
        }
    }

    fun periodAt(ms: Long, lat: Double = DEFAULT_LAT, lng: Double = DEFAULT_LNG, zone: ZoneId = ZoneId.systemDefault()): String {
        val now = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()
        val (r, s) = sun(now.toLocalDate(), lat, lng, zone)
        return period(now, r, s)
    }

    fun cardinal(deg: Int?): String? {
        deg ?: return null
        val names = listOf("Nord", "Nord-Est", "Est", "Sud-Est", "Sud", "Sud-Ouest", "Ouest", "Nord-Ouest")
        return names[(((deg % 360) + 360) % 360 / 45.0 + 0.5).toInt() % 8]
    }

    fun season(month: Int): String =
        when (month) {
            in 3..5 -> "printemps"
            in 6..8 -> "été"
            in 9..11 -> "automne"
            else -> "hiver"
        }

    fun moment(nowMs: Long, lat: Double? = null, lng: Double? = null, zone: ZoneId = ZoneId.systemDefault()): JSONObject {
        val now = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDateTime()
        val (rise, set) = sun(now.toLocalDate(), lat ?: DEFAULT_LAT, lng ?: DEFAULT_LNG, zone)
        val o = JSONObject().put("date", now.toLocalDate().toString()).put("heure_locale", "%02d:%02d".format(now.hour, now.minute))
            .put("periode", period(now, rise, set)).put("saison", season(now.monthValue))
        rise?.let {
            o.put("lever_soleil", "%02d:%02d".format(it.hour, it.minute))
            val m = java.time.Duration.between(it, now).toMinutes()
            if (m >= 0) o.put("temps_depuis_lever_hh_mm_ss", com.toutie.fishing.feature.stats.hhmmss(m * 60_000))
        }
        set?.let {
            o.put("coucher_soleil", "%02d:%02d".format(it.hour, it.minute))
            val m = java.time.Duration.between(now, it).toMinutes()
            if (m >= 0) o.put("temps_avant_coucher_hh_mm_ss", com.toutie.fishing.feature.stats.hhmmss(m * 60_000))
        }
        return o
    }
}

/** Historique du pêcheur présenté par leurre: temps d'utilisation réel, sorties sans prise, conditions comparables. */
object SolHistory {

    private class Agg {
        var catches = 0
        var ms = 0L
        val sessions = HashSet<Long>()
        val sessionsWithCatch = HashSet<Long>()
    }

    private fun JSONObject.stats(a: Agg): JSONObject {
        put("sorties", a.sessions.size).put("prises", a.catches).put("temps_utilisation_hh_mm_ss", com.toutie.fishing.feature.stats.hhmmss(a.ms))
        if (a.ms >= 6 * 60_000L) put("rendement_par_heure", Math.round(a.catches / (a.ms / 3_600_000.0) * 10) / 10.0)
        return this
    }

    /**
     * Une ligne par leurre (clé = son identifiant): total, sur ce spot, et dans des conditions comparables
     * (même espèce, même type de ciel, air à ±5 °C, même période de la journée). Seules les sorties terminées comptent.
     * Le courant, la clarté et la température de l'eau ne sont pas enregistrés pour les sorties passées.
     */
    fun byLure(
        sessions: List<SessionEntity>,
        uses: List<SessionLureUseEntity>,
        catches: List<SessionCatchEntity>,
        lures: List<EquipmentEntity>,
        species: Collection<String>,
        spotId: Long?,
        nowSky: String?,
        nowTempC: Double?,
        nowPeriod: String,
    ): JSONArray {
        val done = sessions.filter { it.endedAt != null }.associateBy { it.id }
        val lureById = lures.associateBy { it.id }
        val usesBySession = uses.groupBy { it.sessionId }
        val total = HashMap<Long, Agg>()
        val spot = HashMap<Long, Agg>()
        val comp = HashMap<Long, Agg>()
        fun sessionSpecies(s: SessionEntity) = s.species.split(",").filter { it.isNotBlank() }
        for ((sid, s) in done) {
            if (species.isNotEmpty() && sessionSpecies(s).none { it in species }) continue
            val list = usesBySession[sid].orEmpty().sortedBy { it.startedAt }
            val end = s.endedAt ?: continue
            val periodOfSession = SolMoment.periodAt(s.startedAt)
            val similar =
                nowSky != null && s.sky == nowSky && s.tempC != null && nowTempC != null && abs(s.tempC - nowTempC) <= 5.0 && periodOfSession == nowPeriod
            list.forEachIndexed { i, u ->
                if (u.lureId !in lureById) return@forEachIndexed
                val to = u.endedAt ?: list.getOrNull(i + 1)?.startedAt ?: end
                val ms = (to - u.startedAt - u.pausedMs).coerceAtLeast(0)
                val n = catches.count { it.sessionId == sid && it.lureId == u.lureId && !it.byOther }
                fun add(map: HashMap<Long, Agg>) {
                    val a = map.getOrPut(u.lureId) { Agg() }
                    a.ms += ms
                    a.catches += n
                    a.sessions.add(sid)
                }
                add(total)
                if (spotId != null && s.spotId == spotId) add(spot)
                if (similar) add(comp)
            }
        }
        val out = JSONArray()
        total.entries.sortedByDescending { it.value.ms }.take(15).forEach { (id, a) ->
            val l = lureById[id] ?: return@forEach
            val perSessionCatch = done.keys.count { sid -> usesBySession[sid].orEmpty().any { it.lureId == id } && catches.none { it.sessionId == sid && it.lureId == id } }
            val o = JSONObject().put("leurre_id", id).put("leurre", (l.brand + " " + l.name).trim()).stats(a).put("sorties_sans_prise", perSessionCatch)
            spot[id]?.let { o.put("sur_ce_spot", JSONObject().stats(it)) }
            comp[id]?.let { o.put("conditions_comparables", JSONObject().stats(it)) }
            out.put(o)
        }
        return out
    }

    /** Les dernières sorties terminées, pour le contexte (date, spot, période, ciel, prises, leurres). */
    fun recent(sessions: List<SessionEntity>, uses: List<SessionLureUseEntity>, catches: List<SessionCatchEntity>, lures: List<EquipmentEntity>, limit: Int = 6): JSONArray {
        val lureById = lures.associateBy { it.id }
        val out = JSONArray()
        sessions.filter { it.endedAt != null }.sortedByDescending { it.startedAt }.take(limit).forEach { s ->
            val o = JSONObject().put("date", LocalDateTime.ofInstant(Instant.ofEpochMilli(s.startedAt), ZoneId.systemDefault()).toLocalDate().toString())
                .put("spot", s.spotName).put("periode", SolMoment.periodAt(s.startedAt))
            if (s.sky.isNotBlank()) o.put("ciel", s.sky)
            s.tempC?.let { o.put("temperature_air_c", it) }
            o.put("prises", catches.count { it.sessionId == s.id && !it.byOther })
            val names = uses.filter { it.sessionId == s.id }.mapNotNull { lureById[it.lureId] }.map { (it.brand + " " + it.name).trim() }.distinct()
            o.put("leurres", JSONArray(names))
            out.put(o)
        }
        return out
    }
}

object SolContextPlus {
    /** Convertit les mètres d'un texte libre ("Moyen (5 à 10 m)") en pieds. */
    fun feet(text: String): String {
        if (text.isBlank()) return text
        val rx = Regex("""(\d+(?:[.,]\d+)?)(\s*(?:à|-|–)\s*(\d+(?:[.,]\d+)?))?\s*m\b""")
        fun pi(s: String) = Math.round(s.replace(',', '.').toDouble() * 3.28084).toString()
        return rx.replace(text) { m ->
            val a = pi(m.groupValues[1])
            val b = m.groupValues[3].takeIf { it.isNotEmpty() }?.let { pi(it) }
            if (b != null) "$a à $b pi" else "$a pi"
        }
    }

    /**
     * Largeur d'un spot en pieds. Anciennes fiches: un nombre seul voulait dire mètres (converti);
     * les nouvelles sont enregistrées « N pi »; un texte avec « m » est converti.
     */
    fun widthPi(text: String): String {
        val t = text.trim()
        if (t.isEmpty()) return t
        Regex("""\d+(?:[.,]\d+)?""").matchEntire(t)?.let { return "${Math.round(t.replace(',', '.').toDouble() * 3.28084)} pi" }
        return feet(t)
    }

    private fun spotJson(spot: SpotEntity): JSONObject {
        val o = JSONObject().put("nom", spot.name).put("type", spot.waterType).put("largeur", widthPi(spot.width)).put("structure", spot.structure)
            .put("especes_connues", spot.species).put("notes", spot.notes)
        val cond = JSONObject()
        if (spot.current.isNotBlank()) cond.put("courant", spot.current)
        if (spot.clarity.isNotBlank()) cond.put("clarte", spot.clarity)
        if (cond.length() > 0) o.put("fiche_prise_en_condition", cond.put("note", "conditions observées au moment des photos, elles peuvent avoir changé"))
        val photos = spot.photos.split("|").filter { it.isNotBlank() }
        val zones = parseSpotZones(spot.analysis)
        if (zones.isNotEmpty()) {
            val arr = JSONArray()
            zones.forEach { z ->
                arr.put(JSONObject().put("zone_id", z.number).put("photo", photos.indexOf(z.photoPath) + 1).put("nom", z.name).put("pourquoi", z.why))
            }
            o.put("zones_prometteuses", arr)
        }
        runCatching { JSONObject(spot.analysis) }.getOrNull()?.optString("conseils")?.takeIf { it.isNotBlank() }?.let { o.put("conseils_lecture_terrain", it) }
        return o
    }

    private fun lureJson(l: EquipmentEntity, heavy: Boolean): JSONObject {
        val o = JSONObject().put("id", l.id).put("quantite_en_stock", l.quantity).put("type", l.subcategory).put("marque", l.brand).put("nom", l.name)
        if (l.color.isNotBlank()) o.put("couleur", l.color)
        l.weightG?.let { o.put("poids_g", it) }
        runCatching { JSONObject(l.specs) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("caracteristiques", it) }
        runCatching { JSONObject(l.advice) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("conseils_ia", it) }
        runCatching { JSONObject(l.conditions) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("conditions_ia", it) }
        runCatching { JSONObject(l.species) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("especes_ia", it) }
        if (heavy) o.put("hors_limites_canne", true)
        return o
    }

    fun build(
        spot: SpotEntity?,
        species: Collection<String>,
        conditions: SolConditions,
        weather: WeatherSnap?,
        waterTempC: Double?,
        rod: EquipmentEntity?,
        rodMinG: Double?,
        rodMaxG: Double?,
        gear: List<EquipmentEntity>,
        lures: List<EquipmentEntity>,
        tooHeavyIds: Set<Long>,
        moment: JSONObject,
        historyByLure: JSONArray,
        recent: JSONArray,
    ): JSONObject {
        val ctx = JSONObject().put("maintenant", moment).put("especes_visees", JSONArray(species.toList()))
        weather?.let { c ->
            val w = JSONObject().put("temperature_air_c", c.tempC).put("ciel", c.sky).put("vent_kmh", c.windKmh).put("pression_hpa", c.pressureHpa)
            SolMoment.cardinal(c.windDirDeg)?.let { w.put("vent_direction", it) }
            ctx.put("meteo", w)
        }
        waterTempC?.let { ctx.put("temperature_eau_estimee_c", Math.round(it * 10) / 10.0) }
        fun cond(c: SolCondition) = if (c.value != null) JSONObject().put("valeur", c.value).put("source", c.source) else JSONObject().put("valeur", "non précisé").put("source", c.source)
        ctx.put("conditions_du_jour", JSONObject().put("courant", cond(conditions.current)).put("clarte_eau", cond(conditions.clarity)).put("profondeur_pi", "inconnue"))
        if (spot != null) ctx.put("spot", spotJson(spot)) else ctx.put("spot", "aucun spot choisi")
        rod?.let { r ->
            val o = JSONObject().put("nom", r.name).put("caracteristiques", runCatching { JSONObject(r.specs) }.getOrNull() ?: JSONObject())
            rodMinG?.let { o.put("poids_leurre_min_g", it) }
            rodMaxG?.let { o.put("poids_leurre_max_g", it) }
            ctx.put("canne", o)
        }
        fun gearJson(e: EquipmentEntity) =
            JSONObject().put("nom", e.name).put("marque", e.brand).put("type", e.subcategory)
                .put("caracteristiques", runCatching { JSONObject(e.specs) }.getOrNull() ?: JSONObject())
        ctx.put("moulinets_et_fils_du_coffre", JSONArray(gear.map(::gearJson)))
        val arr = JSONArray()
        lures.filter { it.quantity > 0 }.forEach { arr.put(lureJson(it, it.id in tooHeavyIds)) }
        ctx.put("leurres_du_coffre", arr)
        ctx.put("historique_par_leurre", historyByLure)
        ctx.put("sorties_recentes", recent)
        return ctx
    }
}
