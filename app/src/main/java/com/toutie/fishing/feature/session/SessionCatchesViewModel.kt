package com.toutie.fishing.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toutie.fishing.core.local.db.EquipmentDao
import com.toutie.fishing.core.local.db.SessionDao
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Une prise faite pendant une session, avec le nom du spot et du leurre. */
data class CatchRow(
    val id: Long,
    val at: Long,
    val species: String,
    val lengthCm: Double?,
    val weightLb: Double?,
    val released: Boolean?,
    val place: String,
    val note: String,
    val lat: Double?,
    val lng: Double?,
    val spotId: Long?,
    val spotName: String,
    val lureName: String,
)

@HiltViewModel
class SessionCatchesViewModel
@Inject
constructor(sessionDao: SessionDao, equipmentDao: EquipmentDao) : ViewModel() {
    val rows: StateFlow<List<CatchRow>> =
        combine(sessionDao.observeAllCatches(), sessionDao.observeAllSessions(), equipmentDao.observeAllWithArchived()) { catches, sessions, equipment ->
                val bySession = sessions.associateBy { it.id }
                val byLure = equipment.associateBy { it.id }
                catches.map { c ->
                    val s = bySession[c.sessionId]
                    CatchRow(
                        id = c.id,
                        at = c.at,
                        species = c.species,
                        lengthCm = c.lengthCm,
                        weightLb = c.weightLb,
                        released = c.released,
                        place = c.place,
                        note = c.note,
                        lat = c.lat,
                        lng = c.lng,
                        spotId = s?.spotId,
                        spotName = s?.spotName.orEmpty(),
                        lureName = c.lureId?.let { byLure[it] }?.let { lureTitle(it) }.orEmpty(),
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}
