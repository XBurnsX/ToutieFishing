package com.toutie.fishing.feature.profile.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toutie.fishing.core.firebase.firestore.data.mapper.toLogbook
import com.toutie.fishing.core.firebase.firestore.domain.usecase.GetLogbooks
import com.toutie.fishing.core.local.db.EquipmentDao
import com.toutie.fishing.core.local.db.SessionDao
import com.toutie.fishing.core.local.db.SpotDao
import com.toutie.fishing.feature.stats.fishingMs
import com.toutie.fishing.feature.stats.seasonStart
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Calendar
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/** Résumé de la saison en cours (1er avril au 31 mars) pour la page Profil. */
data class ProfileSummary(
    val seasonTitle: String = "",
    val seasonRange: String = "",
    val catches: Int = 0,
    val fishingMs: Long = 0,
    val weightLb: Double = 0.0,
    val perHour: Double? = null,
    val lost: Int = 0,
    val lureTypes: List<String> = emptyList(),
    val spotNames: List<String> = emptyList(),
)

@HiltViewModel
class ProfileSummaryViewModel
@Inject
constructor(sessionDao: SessionDao, spotDao: SpotDao, equipmentDao: EquipmentDao, getLogbooks: GetLogbooks) : ViewModel() {
    val summary: StateFlow<ProfileSummary> =
        combine(
                sessionDao.observeAllSessions(),
                sessionDao.observeAllCatches(),
                sessionDao.observeAllLosses(),
                spotDao.observeAll(),
                equipmentDao.observeAll(),
                getLogbooks().map { r -> r.data.orEmpty().map { it.toLogbook() } }.catch { emit(emptyList()) }.onStart { emit(emptyList()) },
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val sessions = values[0] as List<com.toutie.fishing.core.local.db.SessionEntity>
                @Suppress("UNCHECKED_CAST")
                val catches = values[1] as List<com.toutie.fishing.core.local.db.SessionCatchEntity>
                @Suppress("UNCHECKED_CAST")
                val losses = values[2] as List<com.toutie.fishing.core.local.db.LureLossEntity>
                @Suppress("UNCHECKED_CAST")
                val spots = values[3] as List<com.toutie.fishing.core.local.db.SpotEntity>
                @Suppress("UNCHECKED_CAST")
                val equipment = values[4] as List<com.toutie.fishing.core.local.db.EquipmentEntity>
                @Suppress("UNCHECKED_CAST")
                val logbooks = values[5] as List<com.toutie.fishing.core.firebase.firestore.domain.model.Logbook>
                val now = System.currentTimeMillis()
                val start = seasonStart(now)
                val cal = Calendar.getInstance().apply { timeInMillis = start }
                val y = cal.get(Calendar.YEAR)
                val ss = sessions.filter { it.startedAt >= start }
                val ids = ss.map { it.id }.toSet()
                val cs = catches.filter { it.sessionId in ids }
                val old = logbooks.filter { (it.waktuPenangkapan?.toDate()?.time ?: 0L) >= start }
                val ms = ss.sumOf { fishingMs(it, now) }
                val total = cs.size + old.sumOf { it.jumlahIkan ?: 1 }
                val lb = cs.sumOf { it.weightLb ?: 0.0 } + old.sumOf { (it.beratIkan ?: 0.0) * 2.20462262 }
                ProfileSummary(
                    seasonTitle = "Saison $y–${y + 1}",
                    seasonRange = "1er avril $y au 31 mars ${y + 1}",
                    catches = total,
                    fishingMs = ms,
                    weightLb = lb,
                    perHour = if (ms >= 60_000L) cs.size / (ms / 3_600_000.0) else null,
                    lost = losses.count { l -> ss.any { it.id == l.sessionId } },
                    lureTypes =
                        equipment
                            .filter { it.category == com.toutie.fishing.feature.equipment.EquipmentCategory.LEURRES.name }
                            .map { com.toutie.fishing.feature.equipment.lureLabels(it.subcategory).first }
                            .distinct(),
                    spotNames = spots.map { it.name },
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileSummary())
}
