package com.toutie.fishing.feature.stats

import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.core.local.db.SessionCatchEntity
import com.toutie.fishing.core.local.db.SessionEntity
import com.toutie.fishing.core.local.db.SessionLureUseEntity
import com.toutie.fishing.core.local.db.SessionPauseEntity
import com.toutie.fishing.core.local.db.SpotEntity
import com.toutie.fishing.feature.session.lureSub
import com.toutie.fishing.feature.session.lureTitle
import java.util.Calendar
import java.util.Locale

enum class StatsPeriod(val label: String) {
    DAYS30("30 jours"),
    SEASON("Saison"),
    ALL("Tout"),
}

data class StatLure(val title: String, val sub: String, val photoPath: String?, val catches: Int, val millis: Long) {
    val perHour: Double? get() = if (millis >= MIN_MS) catches * 3_600_000.0 / millis else null
}

data class StatGroup(val name: String, val outings: Int, val catches: Int, val millis: Long) {
    val perHour: Double? get() = if (millis >= MIN_MS) catches * 3_600_000.0 / millis else null
}

/** Rendement par tranche de 2 h, avec le temps réellement passé à pêcher (pauses retirées) dans cette tranche. */
data class HourRate(val hour: Int, val catches: Int, val millis: Long) {
    val perHour: Double? get() = if (millis >= MIN_MS) catches * 3_600_000.0 / millis else null
}

/** Remise à l'eau en 3 états. Le pourcentage ignore les prises dont le statut est inconnu. */
data class ReleaseRow(val species: String, val released: Int, val kept: Int, val unknown: Int) {
    val known: Int get() = released + kept
    val percent: Int? get() = if (known > 0) Math.round(released * 100f / known) else null
}

/** Poissons gardés (statut "gardée" explicitement coché). Le poids ne compte que les prises pesées. */
data class HarvestRow(val name: String, val kept: Int, val weightLb: Double, val weighed: Int)

data class HarvestStats(
    val kept: Int,
    val weightLb: Double,
    val weighed: Int,
    val perOuting: Double?,
    val bySpecies: List<HarvestRow>,
    val bySpot: List<HarvestRow>,
)

data class StatRecord(val species: String, val count: Int, val maxCm: Double?, val maxLb: Double?)

data class StatsData(
    val fish: Int,
    val outings: Int,
    val millis: Long,
    val outingsWithCatch: Int,
    val avgSessionMs: Long,
    val avgCm: Double?,
    val avgLb: Double?,
    val months: List<Pair<String, Int>>,
    val hours: List<Pair<Int, Int>>,
    val hourRates: List<HourRate>,
    /** Sorties d'avant l'enregistrement des pauses: leur heure de pause est inconnue, elles ne comptent pas dans le rendement horaire. */
    val hourSessionsSkipped: Int,
    val records: List<StatRecord>,
    val lures: List<StatLure>,
    val spots: List<StatGroup>,
    val skies: List<StatGroup>,
    val temps: List<StatGroup>,
    val winds: List<StatGroup>,
    val pressures: List<StatGroup>,
    val rods: List<StatGroup>,
    val speciesAvailable: List<String>,
    val release: ReleaseRow,
    val harvest: HarvestStats,
    val releaseBySpecies: List<ReleaseRow>,
)

/** En dessous de ce temps d'usage, un taux de prises par heure n'est pas fiable: on ne l'affiche pas. */
const val MIN_MS = 15 * 60_000L

private val MONTHS = listOf("Janv.", "Févr.", "Mars", "Avr.", "Mai", "Juin", "Juil.", "Août", "Sept.", "Oct.", "Nov.", "Déc.")

private fun sessionEnd(s: SessionEntity, now: Long) = s.endedAt ?: s.pausedAt ?: now

fun fishingMs(s: SessionEntity, now: Long): Long = (sessionEnd(s, now) - s.startedAt - s.pausedTotalMs).coerceAtLeast(0)

fun seasonStart(now: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = now }
    val year = if (c.get(Calendar.MONTH) < Calendar.MAY) c.get(Calendar.YEAR) - 1 else c.get(Calendar.YEAR)
    c.clear()
    c.set(year, Calendar.MAY, 1)
    return c.timeInMillis
}

fun computeStats(
    period: StatsPeriod,
    species: String?,
    sessions: List<SessionEntity>,
    catches: List<SessionCatchEntity>,
    uses: List<SessionLureUseEntity>,
    equipment: List<EquipmentEntity>,
    now: Long,
    pauses: List<SessionPauseEntity> = emptyList(),
    spots: List<SpotEntity> = emptyList(),
): StatsData {
    val from =
        when (period) {
            StatsPeriod.DAYS30 -> now - 30L * 86_400_000L
            StatsPeriod.SEASON -> seasonStart(now)
            StatsPeriod.ALL -> 0L
        }
    val inPeriod = sessions.filter { it.startedAt >= from }
    val ids = inPeriod.map { it.id }.toSet()
    val allCatches = catches.filter { it.sessionId in ids }
    val available =
        (allCatches.map { it.species } + inPeriod.flatMap { it.species.split(",") }.map { it.trim() })
            .filter { it.isNotBlank() }.distinct().sorted()
    val cs = if (species == null) allCatches else allCatches.filter { it.species == species }
    val ss =
        if (species == null) inPeriod
        else inPeriod.filter { s -> species in s.species.split(",") || cs.any { it.sessionId == s.id } }
    val byId = ss.associateBy { it.id }
    val total = ss.sumOf { fishingMs(it, now) }
    val withCatch = ss.count { s -> cs.any { it.sessionId == s.id } }

    // Prises par mois
    val cal = Calendar.getInstance()
    val keyed = cs.map { cal.timeInMillis = it.at; cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH) }
    val months =
        if (keyed.isEmpty()) emptyList()
        else {
            val lo = maxOf(keyed.min(), keyed.max() - 11)
            (lo..keyed.max()).map { k -> MONTHS[k % 12] to keyed.count { it == k } }
        }
    // Heures (tranches de 2 h)
    val hours = (0..22 step 2).map { h -> h to cs.count { cal.timeInMillis = it.at; cal.get(Calendar.HOUR_OF_DAY) / 2 * 2 == h } }

    // Rendement par heure réelle: temps de pêche par tranche de 2 h (sans les pauses) et prises dans cette tranche.
    val hourMs = LongArray(12)
    val hourCatches = IntArray(12)
    var skipped = 0
    val pausesBySession = pauses.groupBy { it.sessionId }
    for (s in ss) {
        val end = sessionEnd(s, now)
        val ps =
            (pausesBySession[s.id] ?: emptyList())
                .map { it.startedAt.coerceAtLeast(s.startedAt) to (it.endedAt ?: end).coerceAtMost(end) }
                .filter { it.second > it.first }
                .sortedBy { it.first }
        val recorded = ps.sumOf { it.second - it.first }
        if (s.pausedTotalMs > recorded + 5_000) {
            skipped++
            continue
        }
        var t = s.startedAt
        for ((a, b) in ps) {
            if (a > t) addSpan(t, a, hourMs)
            t = maxOf(t, b)
        }
        if (end > t) addSpan(t, end, hourMs)
        cs.filter { it.sessionId == s.id }.forEach { cal.timeInMillis = it.at; hourCatches[cal.get(Calendar.HOUR_OF_DAY) / 2]++ }
    }
    val hourRates = (0 until 12).filter { hourMs[it] > 0 }.map { HourRate(it * 2, hourCatches[it], hourMs[it]) }

    val records =
        cs.groupBy { it.species }.map { (sp, l) -> StatRecord(sp, l.size, l.mapNotNull { it.lengthCm }.maxOrNull(), l.mapNotNull { it.weightLb }.maxOrNull()) }
            .sortedByDescending { it.count }

    // Temps par leurre: du début de son usage jusqu'au prochain changement ou à la fin de la session.
    val lureById = equipment.associateBy { it.id }
    val msByLure = mutableMapOf<Long, Long>()
    uses.filter { it.sessionId in byId }.groupBy { it.sessionId }.forEach { (sid, list) ->
        val s = byId.getValue(sid)
        val sorted = list.sortedBy { it.startedAt }
        sorted.forEachIndexed { i, u ->
            val end = u.endedAt ?: sorted.getOrNull(i + 1)?.startedAt ?: sessionEnd(s, now)
            msByLure[u.lureId] = (msByLure[u.lureId] ?: 0L) + (end - u.startedAt - u.pausedMs).coerceAtLeast(0)
        }
    }
    val lureCatches = cs.mapNotNull { it.lureId }.groupingBy { it }.eachCount()
    val lures =
        (msByLure.keys + lureCatches.keys).mapNotNull { id ->
            val e = lureById[id] ?: return@mapNotNull null
            StatLure(lureTitle(e), lureSub(e), e.photoPath, lureCatches[id] ?: 0, msByLure[id] ?: 0L)
        }
            .sortedWith(compareByDescending<StatLure> { it.perHour != null }.thenByDescending { it.perHour ?: 0.0 }.thenByDescending { it.catches })

    // Regroupe par identifiant (pas par nom): deux spots du même nom restent séparés, un spot renommé garde son historique.
    fun group(key: (SessionEntity) -> Any?, label: (List<SessionEntity>) -> String): List<StatGroup> =
        ss.filter { key(it) != null }.groupBy { key(it)!! }.map { (_, l) ->
            val lid = l.map { it.id }.toSet()
            StatGroup(label(l), l.size, cs.count { it.sessionId in lid }, l.sumOf { fishingMs(it, now) })
        }.filter { it.name.isNotBlank() }
            .sortedWith(compareByDescending<StatGroup> { it.perHour != null }.thenByDescending { it.perHour ?: 0.0 }.thenByDescending { it.catches })

    // Tranches météo: dans l'ordre naturel (pas triées par rendement), seulement celles où il y a eu des sorties.
    fun buckets(value: (SessionEntity) -> Double?, edges: List<Double>, labels: List<String>): List<StatGroup> =
        ss.mapNotNull { s -> value(s)?.let { v -> edges.count { v >= it } to s } }
            .groupBy({ it.first }, { it.second })
            .toSortedMap()
            .map { (i, l) ->
                val lid = l.map { it.id }.toSet()
                StatGroup(labels[i], l.size, cs.count { it.sessionId in lid }, l.sumOf { fishingMs(it, now) })
            }

    val spotsById = spots.associateBy { it.id }
    val spotKey = { s: SessionEntity -> s.spotId ?: s.spotName.takeIf { n -> n.isNotBlank() && n != "Sans spot" } }
    val spotLabel = { l: List<SessionEntity> ->
        l.first().spotId?.let { spotsById[it]?.name } ?: l.maxByOrNull { it.startedAt }!!.spotName
    }
    val rodLabel = { l: List<SessionEntity> -> l.first().rodId?.let { lureById[it]?.name }.orEmpty() }

    val keptCatches = cs.filter { it.released == false }
    fun harvestRow(name: String, l: List<SessionCatchEntity>) =
        HarvestRow(name, l.size, l.mapNotNull { it.weightLb }.sum(), l.count { it.weightLb != null })
    val harvest =
        HarvestStats(
            kept = keptCatches.size,
            weightLb = keptCatches.mapNotNull { it.weightLb }.sum(),
            weighed = keptCatches.count { it.weightLb != null },
            perOuting = if (ss.isNotEmpty()) keptCatches.size.toDouble() / ss.size else null,
            bySpecies = keptCatches.groupBy { it.species }.map { (sp, l) -> harvestRow(sp, l) }.sortedByDescending { it.kept },
            bySpot =
                ss.filter { spotKey(it) != null }.groupBy { spotKey(it)!! }.map { (_, l) ->
                    val ids = l.map { it.id }.toSet()
                    harvestRow(spotLabel(l), keptCatches.filter { it.sessionId in ids })
                }.filter { it.kept > 0 }.sortedByDescending { it.kept },
        )

    fun release(name: String, l: List<SessionCatchEntity>) =
        ReleaseRow(name, l.count { it.released == true }, l.count { it.released == false }, l.count { it.released == null })

    return StatsData(
        fish = cs.size,
        outings = ss.size,
        millis = total,
        outingsWithCatch = withCatch,
        avgSessionMs = if (ss.isEmpty()) 0 else total / ss.size,
        avgCm = cs.mapNotNull { it.lengthCm }.takeIf { it.isNotEmpty() }?.average(),
        avgLb = cs.mapNotNull { it.weightLb }.takeIf { it.isNotEmpty() }?.average(),
        months = months,
        hours = hours,
        hourRates = hourRates,
        hourSessionsSkipped = skipped,
        records = records,
        lures = lures,
        spots = group(spotKey, spotLabel),
        skies = group({ it.sky.takeIf { k -> k.isNotBlank() } }, { it.first().sky }),
        temps = buckets({ it.tempC }, listOf(5.0, 10.0, 15.0, 20.0), listOf("Moins de 5 °C", "5 à 10 °C", "10 à 15 °C", "15 à 20 °C", "20 °C et plus")),
        winds = buckets({ it.windKmh }, listOf(10.0, 20.0), listOf("Vent sous 10 km/h", "Vent 10 à 20 km/h", "Vent 20 km/h et plus")),
        pressures = buckets({ it.pressureHpa }, listOf(1005.0, 1015.0), listOf("Pression sous 1005 hPa", "Pression 1005 à 1015 hPa", "Pression 1015 hPa et plus")),
        rods = group({ it.rodId }, rodLabel),
        speciesAvailable = available,
        release = release("Toutes", cs),
        harvest = harvest,
        releaseBySpecies = cs.groupBy { it.species }.map { (sp, l) -> release(sp, l) }.sortedByDescending { it.released + it.kept + it.unknown },
    )
}

private fun addSpan(from: Long, to: Long, acc: LongArray) {
    val cal = Calendar.getInstance()
    var t = from
    while (t < to) {
        cal.timeInMillis = t
        val b = cal.get(Calendar.HOUR_OF_DAY) / 2
        cal.set(Calendar.HOUR_OF_DAY, b * 2)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.HOUR_OF_DAY, 2)
        val next = if (cal.timeInMillis > t) minOf(to, cal.timeInMillis) else to
        acc[b] += next - t
        t = next
    }
}

fun fmtDuration(ms: Long): String {
    val m = ms / 60_000
    return if (m < 60) "$m min" else String.format(Locale.FRENCH, "%d h %02d", m / 60, m % 60)
}

fun fmtRate(r: Double?): String = r?.let { String.format(Locale.FRENCH, "%.1f prises/h", it) } ?: "données insuffisantes"
