package com.toutie.fishing.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toutie.fishing.core.local.db.EquipmentDao
import com.toutie.fishing.core.local.db.SessionDao
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SolStatsUi(val loading: Boolean = false, val result: StatsAnalysis? = null, val error: String? = null)

@HiltViewModel
class StatsViewModel
@Inject
constructor(sessionDao: SessionDao, equipmentDao: EquipmentDao, spotDao: com.toutie.fishing.core.local.db.SpotDao, private val analyzer: StatsAnalyzer) : ViewModel() {
    val period = MutableStateFlow(StatsPeriod.SEASON)
    val species = MutableStateFlow<String?>(null)

    private val _sol = MutableStateFlow(SolStatsUi())
    val sol: StateFlow<SolStatsUi> = _sol.asStateFlow()

    val data: StateFlow<StatsData?> =
        combine(
                period,
                species,
                sessionDao.observeAllSessions(),
                sessionDao.observeAllCatches(),
                sessionDao.observeAllUses(),
                equipmentDao.observeAllWithArchived(),
                sessionDao.observeAllPauses(),
                spotDao.observeAll(),
                sessionDao.observeAllLosses(),
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                computeStats(
                    values[0] as StatsPeriod,
                    values[1] as String?,
                    values[2] as List<com.toutie.fishing.core.local.db.SessionEntity>,
                    values[3] as List<com.toutie.fishing.core.local.db.SessionCatchEntity>,
                    values[4] as List<com.toutie.fishing.core.local.db.SessionLureUseEntity>,
                    values[5] as List<com.toutie.fishing.core.local.db.EquipmentEntity>,
                    System.currentTimeMillis(),
                    values[6] as List<com.toutie.fishing.core.local.db.SessionPauseEntity>,
                    values[7] as List<com.toutie.fishing.core.local.db.SpotEntity>,
                    values[8] as List<com.toutie.fishing.core.local.db.LureLossEntity>,
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setPeriod(p: StatsPeriod) {
        period.value = p
        _sol.value = SolStatsUi()
    }

    fun setSpecies(s: String?) {
        species.value = s
        _sol.value = SolStatsUi()
    }

    fun analyze() {
        val d = data.value ?: return
        if (_sol.value.loading) return
        _sol.update { SolStatsUi(loading = true) }
        viewModelScope.launch {
            analyzer
                .analyze(period.value, species.value, d)
                .onSuccess { r -> _sol.value = SolStatsUi(result = r) }
                .onFailure { e -> _sol.value = SolStatsUi(error = e.message ?: "Erreur") }
        }
    }
}
