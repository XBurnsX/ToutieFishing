package com.toutie.fishing.feature.spots

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toutie.fishing.core.local.db.EquipmentDao
import com.toutie.fishing.core.local.db.SessionCatchEntity
import com.toutie.fishing.core.local.db.SessionDao
import com.toutie.fishing.core.local.db.SessionEntity
import com.toutie.fishing.core.local.db.SpotDao
import com.toutie.fishing.core.local.db.SpotEntity
import com.toutie.fishing.feature.session.SessionPreset
import com.toutie.fishing.feature.stats.StatsData
import com.toutie.fishing.feature.stats.StatsPeriod
import com.toutie.fishing.feature.stats.MIN_MS
import com.toutie.fishing.feature.stats.computeStats
import com.toutie.fishing.feature.stats.fishingMs
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SpotRow(val spot: SpotEntity, val visits: Int, val catches: Int, val millis: Long, val lastVisit: Long?) {
    val perHour: Double? get() = if (millis >= MIN_MS) catches * 3_600_000.0 / millis else null
}

enum class SpotSort(val label: String) {
    LAST("Dernière visite"),
    RATE("Rendement"),
    CATCHES("Prises"),
    NAME("Nom"),
    FAV("Favoris d'abord"),
}

@HiltViewModel
class SpotsViewModel
@Inject
constructor(
    private val spotDao: SpotDao,
    sessionDao: SessionDao,
    private val preset: SessionPreset,
) : ViewModel() {
    val query = MutableStateFlow("")
    val sort = MutableStateFlow(SpotSort.LAST)

    private val all: StateFlow<List<SpotRow>> =
        combine(spotDao.observeAll(), sessionDao.observeAllSessions(), sessionDao.observeAllCatches()) { spots, sessions, catches ->
                val now = System.currentTimeMillis()
                spots.map { sp ->
                    val ss = sessions.filter { it.spotId == sp.id }
                    val ids = ss.map { it.id }.toSet()
                    SpotRow(sp, ss.size, catches.count { it.sessionId in ids }, ss.sumOf { fishingMs(it, now) }, ss.maxOfOrNull { it.startedAt })
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rows: StateFlow<List<SpotRow>> =
        combine(all, query, sort) { list, q, s ->
                val f = list.filter { q.isBlank() || it.spot.name.contains(q.trim(), ignoreCase = true) }
                when (s) {
                    SpotSort.LAST -> f.sortedByDescending { it.lastVisit ?: 0L }
                    SpotSort.RATE -> f.sortedByDescending { it.perHour ?: -1.0 }
                    SpotSort.CATCHES -> f.sortedByDescending { it.catches }
                    SpotSort.NAME -> f.sortedBy { it.spot.name.lowercase() }
                    SpotSort.FAV -> f.sortedWith(compareByDescending<SpotRow> { it.spot.favorite }.thenByDescending { it.lastVisit ?: 0L })
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalSpots: StateFlow<Int> = all.combine(query) { l, _ -> l.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val totalVisits: StateFlow<Int> = all.combine(query) { l, _ -> l.sumOf { it.visits } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val totalCatches: StateFlow<Int> = all.combine(query) { l, _ -> l.sumOf { it.catches } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun toggleFavorite(spot: SpotEntity) {
        viewModelScope.launch { spotDao.update(spot.copy(favorite = !spot.favorite)) }
    }

    fun startHere(spotId: Long) {
        preset.spotId = spotId
    }
}

data class SpotOutingRow(val session: SessionEntity, val catches: List<SessionCatchEntity>, val millis: Long)

data class SpotDetail(val spot: SpotEntity, val stats: StatsData, val outings: List<SpotOutingRow>)

@HiltViewModel
class SpotDetailViewModel
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
    private val spotDao: SpotDao,
    sessionDao: SessionDao,
    equipmentDao: EquipmentDao,
    private val preset: SessionPreset,
) : ViewModel() {
    private val id: Long = savedStateHandle.get<String>("id")?.toLongOrNull() ?: -1L

    val detail: StateFlow<SpotDetail?> =
        combine(
                spotDao.observeAll(),
                sessionDao.observeAllSessions(),
                sessionDao.observeAllCatches(),
                combine(sessionDao.observeAllUses(), sessionDao.observeAllPauses()) { u, p -> u to p },
                equipmentDao.observeAllWithArchived(),
            ) { spots, sessions, catches, usesAndPauses, equipment ->
                val (uses, pauses) = usesAndPauses
                val spot = spots.firstOrNull { it.id == id } ?: return@combine null
                val now = System.currentTimeMillis()
                val ss = sessions.filter { it.spotId == id }
                val stats = computeStats(StatsPeriod.ALL, null, ss, catches, uses, equipment, now, pauses)
                SpotDetail(
                    spot,
                    stats,
                    ss.sortedByDescending { it.startedAt }.map { s -> SpotOutingRow(s, catches.filter { it.sessionId == s.id }, fishingMs(s, now)) },
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun toggleFavorite() {
        val sp = detail.value?.spot ?: return
        viewModelScope.launch { spotDao.update(sp.copy(favorite = !sp.favorite)) }
    }

    fun saveNotes(text: String) {
        val sp = detail.value?.spot ?: return
        viewModelScope.launch { spotDao.update(sp.copy(notes = text.trim())) }
    }

    fun startHere() {
        preset.spotId = id
    }
}
