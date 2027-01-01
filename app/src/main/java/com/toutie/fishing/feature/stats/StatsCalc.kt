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

data class LureSpeciesRow(val species: String, val label: String, val count: Int)

/** Un leurre sur un spot: sorties où il a servi, prises et temps d'usage là. */
data class LureSpotRow(val spot: String, val outings: Int, val catches: Int, val millis: Long)

data class StatLure(
    val title: String,
    val sub: String,
    val photoPath: String?,
    val catches: Int,
    val millis: Long,
    val name: String = "",
    val brand: String = "",
    /** Nombre de sorties où ce leurre a été utilisé. */
    val outings: Int = 0,
    val bySpot: List<LureSpotRow> = emptyList(),
    /** Prises de ce leurre par espèce. */
    val bySpecies: List<Pair<String, Int>> = emptyList(),
) {
    val perHour: Double? get() = if (millis >= MIN_MS) catches * 3_600_000.0 / millis else null
}

data class StatGroup(
    val name: String,
    val outings: Int,
    val catches: Int,
    val millis: Long,
    /** Sorties terminées sans aucune prise, et sorties terminées en tout (celles en cours ne comptent pas). */
    val emptyOutings: Int = 0,
    val doneOutings: Int = 0,
) {
    val failRate: Double? get() = if (doneOutings >= 2) emptyOutings.toDouble() / doneOutings else null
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
    val combos: List<StatGroup>,
    val firstCatch: FirstCatchStats,
    val fails: FailStats,
    val lossStats: LossStats,
    val suggestion: SuggestionStats,
    val calibration: ScoreCalibration,
    val speciesAvailable: List<String>,
    val release: ReleaseRow,
    val harvest: HarvestStats,
    val releaseBySpecies: List<ReleaseRow>,
    val seasons: List<SeasonRow>,
    val lureSpecies: List<LureSpeciesRow> = emptyList(),
)

/** Temps de pêche avant la première prise, pauses retirées. Les sorties sans prise sont comptées à part. */
data class FirstCatchStats(val waits: List<Long>, val noCatch: Int, val skipped: Int) {
    val avgMs: Long? get() = if (waits.isEmpty()) null else waits.sum() / waits.size
    val medianMs: Long? get() = waits.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
    val bestMs: Long? get() = waits.minOrNull()
}

/** Sorties sans prise: le total, et les conditions où ça arrive le plus (au moins 2 sorties terminées dans la condition). */
data class FailStats(val empty: Int, val done: Int, val worst: List<Pair<String, StatGroup>>)

/** Un leurre à envisager de racheter: peu ou plus de stock, déjà productif ou déjà perdu. */
data class RebuyRow(val title: String, val stock: Int, val catches: Int, val lostEver: Int)

/** Pertes de leurres de la période (celles enregistrées avec leur spot) et suggestions de rachat. */
data class LossStats(val total: Int, val bySpot: List<Pair<String, Int>>, val byLure: List<Pair<String, Int>>, val rebuy: List<RebuyRow>)

/** Rendement quand tu utilises un leurre suggéré par l'app, comparé aux autres cas. Les usages d'avant cette version sont ignorés. */
data class SuggestionStats(val followed: StatGroup, val other: StatGroup, val unknownUses: Int)

/** Le score annoncé au départ face au rendement réel: une ligne par tranche de score (Mauvais, Faible, Correct, Bon). */
data class ScoreCalibration(val bands: List<StatGroup>, val withoutScore: Int) {
    /** Vrai si le rendement monte avec le score, sur les tranches qui ont assez de temps de pêche. */
    val rising: Boolean? get() {
        val r = bands.mapNotNull { it.perHour }
        return if (r.size < 2) null else r.zipWithNext().all { (a, b) -> b >= a }
    }
}

/** Une saison complète (1er avril au 31 mars): sert à comparer les années entre elles, peu importe la période choisie. */
data class SeasonRow(val year: Int, val outings: Int, val catches: Int, val kept: Int, val keptLb: Double, val millis: Long) {
    val perHour: Double? get() = if (millis >= MIN_MS) catches * 3_600_000.0 / millis else null
}

/** En dessous de ce temps d'usage, un taux de prises par heure n'est pas fiable: on ne l'affiche pas. */
const val MIN_MS = 15 * 60_000L

private val MONTHS = listOf("Janv.", "Févr.", "Mars", "Avr.", "Mai", "Juin", "Juil.", "Août", "Sept.", "Oct.", "Nov.", "Déc.")

private fun sessionEnd(s: SessionEntity, now: Long) = s.endedAt ?: s.pausedAt ?: now

fun fishingMs(s: SessionEntity, now: Long): Long = (sessionEnd(s, now) - s.startedAt - s.pausedTotalMs).coerceAtLeast(0)

fun seasonStart(now: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = now }
    val year = if (c.get(Calendar.MONTH) < Calendar.APRIL) c.get(Calendar.YEAR) - 1 else c.get(Calendar.YEAR)
    c.clear()
    c.set(year, Calendar.APRIL, 1)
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
    losses: List<com.toutie.fishing.core.local.db.LureLossEntity> = emptyList(),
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

    // Temps avant la première prise (sans les pauses). Les sorties d'avant l'enregistrement des pauses sont ignorées.
    val waits = mutableListOf<Long>()
    var noCatch = 0
    var waitSkipped = 0
    for (s in ss) {
        if (s.endedAt == null && s.pausedAt == null) continue // sortie en cours: pas de verdict
        val first = cs.filter { it.sessionId == s.id }.minOfOrNull { it.at }
        if (first == null) { noCatch++; continue }
        val ps = (pausesBySession[s.id] ?: emptyList()).filter { it.endedAt != null }.sortedBy { it.startedAt }
        if (s.pausedTotalMs > ps.sumOf { (it.endedAt!! - it.startedAt) } + 5_000) { waitSkipped++; continue }
        var paused = 0L
        for (p in ps) {
            val a = maxOf(p.startedAt, s.startedAt)
            val b = minOf(p.endedAt!!, first)
            if (b > a) paused += b - a
        }
        waits.add((first - s.startedAt - paused).coerceAtLeast(0))
    }
    val firstCatch = FirstCatchStats(waits, noCatch, waitSkipped)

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
    // Combinaison canne + leurre: temps d'usage de ce leurre sur cette canne, et prises faites avec les deux.
    val msByCombo = mutableMapOf<Pair<Long?, Long>, Long>()
    val sessionsByCombo = mutableMapOf<Pair<Long?, Long>, MutableSet<Long>>()
    uses.filter { it.sessionId in byId }.groupBy { it.sessionId }.forEach { (sid, list) ->
        val s = byId.getValue(sid)
        val sorted = list.sortedBy { it.startedAt }
        sorted.forEachIndexed { i, u ->
            val end = u.endedAt ?: sorted.getOrNull(i + 1)?.startedAt ?: sessionEnd(s, now)
            val k = s.rodId to u.lureId
            msByCombo[k] = (msByCombo[k] ?: 0L) + (end - u.startedAt - u.pausedMs).coerceAtLeast(0)
            sessionsByCombo.getOrPut(k) { mutableSetOf() }.add(sid)
        }
    }
    val comboCatches = cs.filter { it.lureId != null }.groupingBy { byId[it.sessionId]?.rodId to it.lureId!! }.eachCount()
    val combos =
        (msByCombo.keys + comboCatches.keys).mapNotNull { k ->
            val lure = lureById[k.second] ?: return@mapNotNull null
            // Pas de canne enregistrée: on ne fait pas de combinaison (on ne pêche pas sans canne).
            val rod = k.first?.let { lureById[it]?.name } ?: return@mapNotNull null
            StatGroup("$rod + ${lureTitle(lure)}", sessionsByCombo[k]?.size ?: 0, comboCatches[k] ?: 0, msByCombo[k] ?: 0L)
        }
            .sortedWith(compareByDescending<StatGroup> { it.perHour != null }.thenByDescending { it.perHour ?: 0.0 }.thenByDescending { it.catches })

    val lureCatches = cs.mapNotNull { it.lureId }.groupingBy { it }.eachCount()
    // Par leurre: sorties où il a servi, et par spot ses sorties, ses prises et son temps d'usage.
    val spotNameById = spots.associate { it.id to it.name }
    fun spotNameOf(s: SessionEntity): String = s.spotId?.let { spotNameById[it] } ?: s.spotName.takeIf { n -> n.isNotBlank() } ?: "Sans spot"
    val usesInScope = uses.filter { it.sessionId in byId }
    val outingsByLure = usesInScope.groupBy { it.lureId }.mapValues { (_, l) -> l.map { it.sessionId }.distinct().size }
    val msByLureSpot = mutableMapOf<Pair<Long, String>, Long>()
    val outingsByLureSpot = mutableMapOf<Pair<Long, String>, MutableSet<Long>>()
    usesInScope.groupBy { it.sessionId }.forEach { (sid, list) ->
        val s = byId.getValue(sid)
        val sorted = list.sortedBy { it.startedAt }
        sorted.forEachIndexed { i, u ->
            val end = u.endedAt ?: sorted.getOrNull(i + 1)?.startedAt ?: sessionEnd(s, now)
            val k = u.lureId to spotNameOf(s)
            msByLureSpot[k] = (msByLureSpot[k] ?: 0L) + (end - u.startedAt - u.pausedMs).coerceAtLeast(0)
            outingsByLureSpot.getOrPut(k) { mutableSetOf() }.add(sid)
        }
    }
    val catchesByLureSpot = cs.filter { it.lureId != null && byId[it.sessionId] != null }.groupingBy { it.lureId!! to spotNameOf(byId.getValue(it.sessionId)) }.eachCount()
    val lures =
        (msByLure.keys + lureCatches.keys).mapNotNull { id ->
            val e = lureById[id] ?: return@mapNotNull null
            val spotRows =
                (msByLureSpot.keys + catchesByLureSpot.keys).filter { it.first == id }.map { k ->
                    LureSpotRow(k.second, outingsByLureSpot[k]?.size ?: 0, catchesByLureSpot[k] ?: 0, msByLureSpot[k] ?: 0L)
                }.sortedByDescending { it.catches }
            val speciesRows = cs.filter { it.lureId == id }.groupingBy { it.species }.eachCount().toList().sortedByDescending { it.second }
            StatLure(lureTitle(e), lureSub(e), e.photoPath, lureCatches[id] ?: 0, msByLure[id] ?: 0L, e.name, e.brand, outingsByLure[id] ?: 0, spotRows, speciesRows)
        }
            .sortedWith(compareByDescending<StatLure> { it.perHour != null }.thenByDescending { it.perHour ?: 0.0 }.thenByDescending { it.catches })

    fun isDone(s: SessionEntity) = s.endedAt != null || s.pausedAt != null
    fun isEmpty(s: SessionEntity) = isDone(s) && cs.none { it.sessionId == s.id }

    // Regroupe par identifiant (pas par nom): deux spots du même nom restent séparés, un spot renommé garde son historique.
    fun group(key: (SessionEntity) -> Any?, label: (List<SessionEntity>) -> String): List<StatGroup> =
        ss.filter { key(it) != null }.groupBy { key(it)!! }.map { (_, l) ->
            val lid = l.map { it.id }.toSet()
            StatGroup(label(l), l.size, cs.count { it.sessionId in lid }, l.sumOf { fishingMs(it, now) }, l.count { isEmpty(it) }, l.count { isDone(it) })
        }.filter { it.name.isNotBlank() }
            .sortedWith(compareByDescending<StatGroup> { it.perHour != null }.thenByDescending { it.perHour ?: 0.0 }.thenByDescending { it.catches })

    // Tranches météo: dans l'ordre naturel (pas triées par rendement), seulement celles où il y a eu des sorties.
    fun buckets(value: (SessionEntity) -> Double?, edges: List<Double>, labels: List<String>): List<StatGroup> =
        ss.mapNotNull { s -> value(s)?.let { v -> edges.count { v >= it } to s } }
            .groupBy({ it.first }, { it.second })
            .toSortedMap()
            .map { (i, l) ->
                val lid = l.map { it.id }.toSet()
                StatGroup(labels[i], l.size, cs.count { it.sessionId in lid }, l.sumOf { fishingMs(it, now) }, l.count { isEmpty(it) }, l.count { isDone(it) })
            }

    val spotsById = spots.associateBy { it.id }
    val spotKey = { s: SessionEntity -> s.spotId ?: s.spotName.takeIf { n -> n.isNotBlank() && n != "Sans spot" } }
    val spotLabel = { l: List<SessionEntity> ->
        l.first().spotId?.let { spotsById[it]?.name } ?: l.maxByOrNull { it.startedAt }!!.spotName
    }
    val rodLabel = { l: List<SessionEntity> -> l.first().rodId?.let { lureById[it]?.name }.orEmpty() }

    // Toutes les saisons (pas seulement la période choisie), avec le même filtre d'espèce.
    val seasonCal = Calendar.getInstance()
    fun seasonYear(t: Long): Int {
        seasonCal.timeInMillis = t
        return if (seasonCal.get(Calendar.MONTH) < Calendar.APRIL) seasonCal.get(Calendar.YEAR) - 1 else seasonCal.get(Calendar.YEAR)
    }
    val allSessionsF =
        if (species == null) sessions
        else sessions.filter { s -> species in s.species.split(",") || catches.any { it.sessionId == s.id && it.species == species } }
    val seasons =
        allSessionsF.groupBy { seasonYear(it.startedAt) }.map { (yr, l) ->
            val lid = l.map { it.id }.toSet()
            val cl = catches.filter { it.sessionId in lid && (species == null || it.species == species) }
            val kl = cl.filter { it.released == false }
            SeasonRow(yr, l.size, cl.size, kl.size, kl.mapNotNull { it.weightLb }.sum(), l.sumOf { fishingMs(it, now) })
        }.sortedByDescending { it.year }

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

    val temps = buckets({ it.tempC }, listOf(5.0, 10.0, 15.0, 20.0), listOf("Moins de 5 °C", "5 à 10 °C", "10 à 15 °C", "15 à 20 °C", "20 °C et plus"))
    val winds = buckets({ it.windKmh }, listOf(10.0, 20.0), listOf("Vent sous 10 km/h", "Vent 10 à 20 km/h", "Vent 20 km/h et plus"))
    val pressures = buckets({ it.pressureHpa }, listOf(1005.0, 1015.0), listOf("Pression sous 1005 hPa", "Pression 1005 à 1015 hPa", "Pression 1015 hPa et plus"))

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
        temps = temps,
        winds = winds,
        pressures = pressures,
        rods = group({ it.rodId }, rodLabel),
        combos = combos,
        firstCatch = firstCatch,
        calibration = run {
            val order = listOf("Mauvais (moins de 30)", "Faible (30 à 49)", "Correct (50 à 69)", "Bon (70 et plus)")
            fun band(score: Int) = when { score < 30 -> 0; score < 50 -> 1; score < 70 -> 2; else -> 3 }
            val scored = ss.filter { it.startScore != null && isDone(it) }
            val bands =
                scored.groupBy { band(it.startScore!!) }.toSortedMap().map { (i, l) ->
                    val lid = l.map { it.id }.toSet()
                    StatGroup(order[i], l.size, cs.count { it.sessionId in lid }, l.sumOf { fishingMs(it, now) }, l.count { isEmpty(it) }, l.size)
                }
            ScoreCalibration(bands, ss.count { it.startScore == null && isDone(it) })
        },
        suggestion = run {
            var fMs = 0L; var oMs = 0L; var fC = 0; var oC = 0; var fN = 0; var oN = 0; var unknown = 0
            uses.filter { it.sessionId in byId }.groupBy { it.sessionId }.forEach { (sid, list) ->
                val s = byId.getValue(sid)
                val sorted = list.sortedBy { it.startedAt }
                sorted.forEachIndexed { i, u ->
                    val rank = u.suggestedRank
                    if (rank == null) { unknown++; return@forEachIndexed }
                    val end = u.endedAt ?: sorted.getOrNull(i + 1)?.startedAt ?: sessionEnd(s, now)
                    val ms = (end - u.startedAt - u.pausedMs).coerceAtLeast(0)
                    val n = cs.count { it.sessionId == sid && it.lureId == u.lureId && it.at >= u.startedAt && (it.at < end || i == sorted.lastIndex) }
                    if (rank >= 1) { fMs += ms; fC += n; fN++ } else { oMs += ms; oC += n; oN++ }
                }
            }
            SuggestionStats(StatGroup("Leurre suggéré", fN, fC, fMs), StatGroup("Autre leurre", oN, oC, oMs), unknown)
        },
        lossStats = run {
            val inScope = losses.filter { it.sessionId in byId }
            val spotNames = spots.associate { it.id to it.name }
            val bySpot =
                inScope.groupBy { l -> l.spotId ?: l.spotName.takeIf { n -> n.isNotBlank() && n != "Sans spot" } }
                    .filterKeys { it != null }
                    .map { (_, l) -> (l.first().spotId?.let { spotNames[it] } ?: l.first().spotName) to l.size }
                    .sortedByDescending { it.second }
            val byLure =
                inScope.groupBy { it.lureId }.mapNotNull { (id, l) -> lureById[id]?.let { lureTitle(it) to l.size } }.sortedByDescending { it.second }
            val rebuy =
                equipment.filter { it.category == "LEURRES" && !it.archived && it.quantity <= 1 }
                    .map { RebuyRow(lureTitle(it), it.quantity, cs.count { c -> c.lureId == it.id }, it.lostCount) }
                    .filter { it.catches > 0 || it.lostEver > 0 }
                    .sortedWith(compareBy<RebuyRow> { it.stock }.thenByDescending { it.catches }.thenByDescending { it.lostEver })
            LossStats(inScope.size, bySpot, byLure, rebuy)
        },
        fails = run {
            val spotsG = group(spotKey, spotLabel)
            val skiesG = group({ it.sky.takeIf { k -> k.isNotBlank() } }, { it.first().sky })
            val worst =
                (spotsG.map { "Spot" to it } + skiesG.map { "Ciel" to it } + temps.map { "Température" to it } +
                    winds.map { "Vent" to it } + pressures.map { "Pression" to it })
                    .filter { (it.second.failRate ?: 0.0) > 0.0 }
                    .sortedWith(compareByDescending<Pair<String, StatGroup>> { it.second.failRate }.thenByDescending { it.second.emptyOutings })
                    .take(3)
            FailStats(ss.count { isEmpty(it) }, ss.count { isDone(it) }, worst)
        },
        speciesAvailable = available,
        release = release("Toutes", cs),
        harvest = harvest,
        seasons = seasons,
        lureSpecies =
            cs.filter { it.lureId != null && lureById[it.lureId] != null }
                .groupBy { it.species to it.lureId!! }
                .map { (k, l) ->
                    val e = lureById.getValue(k.second)
                    LureSpeciesRow(k.first, listOf(e.name, e.color).filter { it.isNotBlank() }.joinToString(" · "), l.size)
                }
                .sortedWith(compareBy<LureSpeciesRow> { it.species }.thenByDescending { it.count }),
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

/** Toute durée, à l'écran comme dans ce que reçoit Sol: hh:mm:ss. */
fun hhmmss(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return String.format(Locale.ROOT, "%02d:%02d:%02d", t / 3600, (t % 3600) / 60, t % 60)
}

fun fmtDuration(ms: Long): String = hhmmss(ms)

fun fmtRate(r: Double?): String = r?.let { String.format(Locale.FRENCH, "%.1f prises/h", it) } ?: "données insuffisantes"
