package com.toutie.fishing.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toutie.fishing.core.local.db.EquipmentDao
import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.core.local.db.SpotDao
import com.toutie.fishing.core.local.db.SpotEntity
import com.toutie.fishing.feature.equipment.CoffreProfile
import com.toutie.fishing.feature.equipment.CoffreRepository
import com.toutie.fishing.feature.equipment.EquipmentCategory
import com.toutie.fishing.feature.equipment.ozTextToGrams
import com.toutie.fishing.feature.home.domain.model.Weather
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class SessionUi(
    val spots: List<SpotEntity> = emptyList(),
    val selectedSpot: SpotEntity? = null,
    val clarity: String? = null,
    val current: String? = null,
    val weather: Weather? = null,
    val ranked: List<RankedLure> = emptyList(),
    val suggestions: List<Pair<RankedLure, String>> = emptyList(),
    val targetSpecies: Set<String> = emptySet(),
    val startLureId: Long? = null,
    val lureCount: Int = 0,
    val rods: List<EquipmentEntity> = emptyList(),
    val selectedRod: EquipmentEntity? = null,
    val excluded: Int = 0,
    val coffre: CoffreProfile? = null,
)

@HiltViewModel
class SessionViewModel
@Inject
constructor(
    spotDao: SpotDao,
    private val sessionDao: com.toutie.fishing.core.local.db.SessionDao,
    equipmentDao: EquipmentDao,
    private val holder: CurrentWeatherHolder,
    private val settings: com.toutie.fishing.feature.settings.AppSettings,
    coffre: CoffreRepository,
    preset: SessionPreset,
) : ViewModel() {
    private data class Pick(
        val spotId: Long? = null,
        val clarity: String? = null,
        val current: String? = null,
        val touched: Boolean = false,
        val rodId: Long? = null,
        val species: Set<String>? = null,
        val lureId: Long? = null,
    )

    private val pick = MutableStateFlow(Pick(spotId = preset.take()))

    val ui: StateFlow<SessionUi> =
        combine(spotDao.observeAll(), equipmentDao.observeAll(), holder.weather, pick, coffre.profile) {
                spots,
                equipment,
                weather,
                p,
                profile ->
                val spot = spots.firstOrNull { it.id == p.spotId }
                // Les conditions du jour partent de la fiche du spot, sans la modifier.
                val clarity = if (p.touched) p.clarity else spot?.clarity?.takeIf { it.isNotBlank() }
                val current = if (p.touched) p.current else spot?.current?.takeIf { it.isNotBlank() }
                val lures = equipment.filter { it.category == EquipmentCategory.LEURRES.name && it.quantity > 0 }
                val rods = equipment.filter { it.category == EquipmentCategory.CANNES.name }
                val rod = rods.firstOrNull { it.id == p.rodId } ?: rods.singleOrNull()
                val rs = rod?.let { runCatching { JSONObject(it.specs) }.getOrNull() }
                val rodMin = ozTextToGrams(rs?.optString("leurre_min_oz"))
                val rodMax = ozTextToGrams(rs?.optString("leurre_max_oz"))
                val spotSpecies = spot?.species?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty()
                val target = p.species ?: spotSpecies.ifEmpty { setOf(settings.defaultSpecies.value) }
                val ranked =
                    rankLures(
                        lures = lures,
                        cloud = cloudiness(weather?.current?.weatherCode),
                        clarity = clarity,
                        current = current,
                        species = target.toList(),
                        rodMinG = rodMin,
                        rodMaxG = rodMax,
                    )
                val firstAlts = ranked.firstOrNull()?.let { profile?.lures?.get(it.lure.id)?.alternatives }.orEmpty().toSet()
                SessionUi(
                    spots = spots,
                    selectedSpot = spot,
                    clarity = clarity,
                    current = current,
                    weather = weather,
                    lureCount = lures.size,
                    rods = rods,
                    coffre = profile,
                    selectedRod = rod,
                    excluded =
                        lures.count { l ->
                            l.weightG != null &&
                                ((rodMax != null && l.weightG > rodMax) || (rodMin != null && l.weightG < rodMin))
                        },
                    ranked = ranked,
                    suggestions = diversify(ranked, firstAlts),
                    targetSpecies = target,
                    startLureId = p.lureId,
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionUi())

    val activeSession: StateFlow<com.toutie.fishing.core.local.db.SessionEntity?> =
        sessionDao.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Démarre la session avec le leurre de départ choisi, ou avec le meilleur choix. */
    fun start(onStarted: (Long) -> Unit) {
        val u = ui.value
        val lureId = u.startLureId ?: u.suggestions.firstOrNull()?.first?.lure?.id
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val id =
                sessionDao.insert(
                    com.toutie.fishing.core.local.db.SessionEntity(
                        spotId = u.selectedSpot?.id,
                        spotName = u.selectedSpot?.name ?: "Sans spot",
                        rodId = u.selectedRod?.id,
                        species = u.targetSpecies.joinToString(","),
                        startedAt = now,
                        endedAt = null,
                        pausedTotalMs = 0,
                        pausedAt = null,
                        currentLureId = lureId,
                        sky = skyCategory(u.weather?.current?.weatherCode),
                        tempC = u.weather?.current?.temperature2m,
                        windKmh = u.weather?.current?.windSpeed10m,
                        pressureHpa = u.weather?.current?.pressureMsl,
                        // Score annoncé au départ, seulement s'il a été calculé il y a moins de 3 heures.
                        startScore = holder.lastScore?.takeIf { now - holder.lastScoreAt < 3 * 3_600_000L }?.total,
                        startScoreParts =
                            holder.lastScore?.takeIf { now - holder.lastScoreAt < 3 * 3_600_000L }
                                ?.parts?.let { "${it.light},${it.wind},${it.rain},${it.pressure},${it.water}" }.orEmpty(),
                    )
                )
            if (lureId != null) {
                sessionDao.insertUse(com.toutie.fishing.core.local.db.SessionLureUseEntity(sessionId = id, lureId = lureId, startedAt = now, suggestedRank = (u.suggestions.indexOfFirst { it.first.lure.id == lureId } + 1)))
            }
            onStarted(id)
        }
    }

    fun selectSpot(spot: SpotEntity?) {
        // Changer de spot remet conditions, espèces et leurre de départ sur ceux de sa fiche.
        pick.value = Pick(spotId = spot?.id, rodId = pick.value.rodId)
    }

    fun selectRod(id: Long?) = pick.update { it.copy(rodId = id) }

    fun toggleSpecies(sp: String) =
        pick.update {
            val now = it.species ?: ui.value.targetSpecies
            val next = if (sp in now) now - sp else now + sp
            it.copy(species = next.ifEmpty { now })
        }

    fun chooseLure(id: Long) = pick.update { it.copy(lureId = if (it.lureId == id) null else id) }

    fun setClarity(v: String?) =
        pick.update { it.copy(clarity = v, current = if (it.touched) it.current else ui.value.current, touched = true) }

    fun setCurrent(v: String?) =
        pick.update { it.copy(current = v, clarity = if (it.touched) it.clarity else ui.value.clarity, touched = true) }
}
