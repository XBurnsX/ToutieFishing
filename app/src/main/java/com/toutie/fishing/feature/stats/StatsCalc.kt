package com.toutie.fishing.feature.stats

import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.core.local.db.SessionCatchEntity
import com.toutie.fishing.core.local.db.SessionEntity
import com.toutie.fishing.core.local.db.SessionLureUseEntity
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
    val records: List<StatRecord>,
    val lures: List<StatLure>,
    val spots: List<StatGroup>,
    val skies: List<StatGroup>,
    val rods: List<StatGroup>,
    val speciesAvailable: List<String>,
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
    val available = allCatches.map { it.species }.filter { it.isNotBlank() }.distinct().sorted()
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
            val end = sorted.getOrNull(i + 1)?.startedAt ?: sessionEnd(s, now)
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

    fun group(key: (SessionEntity) -> String): List<StatGroup> =
        ss.filter { key(it).isNotBlank() }.groupBy(key).map { (k, l) ->
            val lid = l.map { it.id }.toSet()
            StatGroup(k, l.size, cs.count { it.sessionId in lid }, l.sumOf { fishingMs(it, now) })
        }
            .sortedWith(compareByDescending<StatGroup> { it.perHour != null }.thenByDescending { it.perHour ?: 0.0 }.thenByDescending { it.catches })

    val rodName = { s: SessionEntity -> s.rodId?.let { lureById[it]?.name }.orEmpty() }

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
        records = records,
        lures = lures,
        spots = group { it.spotName.takeIf { n -> n != "Sans spot" }.orEmpty() },
        skies = group { it.sky },
        rods = group(rodName),
        speciesAvailable = available,
    )
}

fun fmtDuration(ms: Long): String {
    val m = ms / 60_000
    return if (m < 60) "$m min" else String.format(Locale.FRENCH, "%d h %02d", m / 60, m % 60)
}

fun fmtRate(r: Double?): String = r?.let { String.format(Locale.FRENCH, "%.1f prises/h", it) } ?: "données insuffisantes"
