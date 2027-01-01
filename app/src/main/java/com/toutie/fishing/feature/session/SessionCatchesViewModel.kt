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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    val lureId: Long? = null,
    val photo: String = "",
)

@HiltViewModel
class SessionCatchesViewModel
@Inject
constructor(private val sessionDao: SessionDao, equipmentDao: EquipmentDao) : ViewModel() {
    /** Leurres proposés pour corriger une prise (ceux qui sont encore dans le coffre). */
    val lures: StateFlow<List<com.toutie.fishing.core.local.db.EquipmentEntity>> =
        equipmentDao.observeAll()
            .map { l -> l.filter { it.category == com.toutie.fishing.feature.equipment.EquipmentCategory.LEURRES.name } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveEdit(id: Long, species: String, lengthCm: Double?, weightLb: Double?, released: Boolean?, place: String, note: String, lureId: Long?, at: Long) {
        viewModelScope.launch {
            val c = sessionDao.getCatch(id) ?: return@launch
            sessionDao.updateCatch(c.copy(species = species, lengthCm = lengthCm, weightLb = weightLb, released = released, place = place, note = note, lureId = lureId, at = at))
        }
    }

    fun setPhoto(id: Long, path: String) {
        viewModelScope.launch {
            val c = sessionDao.getCatch(id) ?: return@launch
            sessionDao.updateCatch(c.copy(photo = path))
        }
    }

    fun deleteCatch(id: Long) {
        viewModelScope.launch { sessionDao.deleteCatch(id) }
    }

    /** Prises d'autres pêcheurs (épingles mauves sur la carte, hors statistiques). */
    val others: StateFlow<List<com.toutie.fishing.core.local.db.SessionCatchEntity>> =
        sessionDao.observeOtherCatches().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
                        lureId = c.lureId,
                        photo = c.photo,
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}
