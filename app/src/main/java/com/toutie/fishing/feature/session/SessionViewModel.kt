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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    val sol: SolState = SolState(),
    /** Vrai si le pêcheur a touché au courant ou à la clarté (sinon ils viennent de la fiche du spot). */
    val conditionsChosen: Boolean = false,
)

/** État de l'appel à GPT pour la préparation: en cours, plan reçu, ou échec (règles locales). */
data class SolState(val loading: Boolean = false, val plan: SolPlan? = null, val error: String? = null)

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
    private val planner: SolPlanner,
) : ViewModel() {
    private val equipmentDao = equipmentDao
    private val _sol = MutableStateFlow(SolState())
    private data class Pick(
        val spotId: Long? = null,
        val clarity: String? = null,
        val current: String? = null,
        val touched: Boolean = false,
        val rodId: Long? = null,
        val species: Set<String>? = null,
        val lureId: Long? = null,
        val lureTouched: Boolean = false,
    )

    private val pick = MutableStateFlow(Pick(spotId = preset.take()))

    val ui: StateFlow<SessionUi> =
        combine(spotDao.observeAll(), equipmentDao.observeAll(), holder.weather, pick, combine(coffre.profile, _sol) { a, b -> a to b }) {
                spots,
                equipment,
                weather,
                p,
                profileSol ->
                val profile = profileSol.first
                val sol = profileSol.second
                val spot = spots.firstOrNull { it.id == p.spotId }
                // Les conditions du jour partent de la fiche du spot, sans la modifier.
                val clarity = if (p.touched) p.clarity else spot?.clarity?.takeIf { it.isNotBlank() }
                val current = if (p.touched) p.current else spot?.current?.takeIf { it.isNotBlank() }
                val lures = equipment.filter { it.category == EquipmentCategory.LEURRES.name && it.quantity > 0 }
                val rods = equipment.filter { it.category == EquipmentCategory.CANNES.name }
                val rod = rods.firstOrNull { it.id == p.rodId } ?: rods.firstOrNull()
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
                val local = diversify(ranked, firstAlts)
                // Quand GPT a répondu, son classement passe devant; les leurres qu'il n'a pas classés suivent.
                // Les choix A, B, C de Sol viennent en premier (dans cet ordre), puis le reste de son classement.
                val gptIds =
                    sol.plan?.let { pl -> (listOf("A", "B", "C").mapNotNull { pl.choices[it] } + pl.lures.map { it.lureId }).distinct() }.orEmpty()
                val suggested =
                    if (gptIds.isEmpty()) local
                    else {
                        val reasons = local.associate { it.first.lure.id to it.second }
                        val first = gptIds.mapNotNull { id -> ranked.firstOrNull { it.lure.id == id } }.map { it to (reasons[it.lure.id] ?: "") }
                        first + ranked.filter { r -> r.lure.id !in gptIds }.map { it to (reasons[it.lure.id] ?: "") }
                    }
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
                    suggestions = suggested,
                    targetSpecies = target,
                    startLureId = if (p.lureTouched) p.lureId else suggested.firstOrNull()?.first?.lure?.id,
                    sol = sol,
                    conditionsChosen = p.touched,
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionUi())

    init {
        // Dès que les choix de la préparation changent, Sol (GPT) refait son plan. Hors réseau: règles locales.
        viewModelScope.launch {
            ui.map { planKey(it) }.distinctUntilChanged().debounce(900).collectLatest { key ->
                val u = ui.value
                if (key == null || u.lureCount == 0 || u.selectedRod == null) {
                    _sol.value = SolState()
                    return@collectLatest
                }
                planner.cached(key)?.let { _sol.value = SolState(plan = it); return@collectLatest }
                _sol.value = SolState(loading = true)
                val equipment = equipmentDao.observeAll().first()
                val lures = equipment.filter { it.category == EquipmentCategory.LEURRES.name && it.quantity > 0 }
                val gear = equipment.filter { it.category == EquipmentCategory.MOULINETS.name || it.category == EquipmentCategory.FILS.name }
                val rs = u.selectedRod?.let { runCatching { JSONObject(it.specs) }.getOrNull() }
                val rodMin = ozTextToGrams(rs?.optString("leurre_min_oz"))
                val rodMax = ozTextToGrams(rs?.optString("leurre_max_oz"))
                val heavy = lures.filter { l -> l.weightG != null && ((rodMax != null && l.weightG > rodMax) || (rodMin != null && l.weightG < rodMin)) }.map { it.id }.toSet()
                val nowMs = System.currentTimeMillis()
                val snap = u.weather.snap()
                val sessions = sessionDao.observeAllSessions().first()
                val uses = sessionDao.observeAllUses().first()
                val allCatches = sessionDao.observeAllCatches().first()
                val lat = u.selectedSpot?.lat
                val lng = u.selectedSpot?.lng
                val moment = SolMoment.moment(nowMs, lat, lng)
                val hist = SolHistory.byLure(sessions, uses, allCatches, equipment, u.targetSpecies, u.selectedSpot?.id, skyCategory(u.weather?.current?.weatherCode).takeIf { it.isNotBlank() }, snap?.tempC, moment.optString("periode"))
                val recent = SolHistory.recent(sessions, uses, allCatches, equipment)
                val water = holder.lastScore?.takeIf { nowMs - holder.lastScoreAt < 6 * 3_600_000L }?.waterTempC
                val conditions = SolConditions.of(if (u.conditionsChosen) u.current else null, if (u.conditionsChosen) u.clarity else null, u.selectedSpot)
                // Sol ne reçoit que les leurres que l'appli peut réellement proposer (fiche IA présente, poids dans la limite de la canne).
                val usable = u.ranked.map { it.lure }
                val ctx = SolContextPlus.build(u.selectedSpot, u.targetSpecies, conditions, snap, water, u.selectedRod, rodMin, rodMax, gear, usable, emptySet(), moment, hist, recent)
                planner.plan(key, ctx, usable.map { it.id }.toSet())
                    .onSuccess { _sol.value = SolState(plan = it) }
                    .onFailure { _sol.value = SolState(error = it.message ?: "Erreur") }
            }
        }
    }

    private fun planKey(u: SessionUi): String? {
        if (u.selectedRod == null) return null
        val sky = skyCategory(u.weather?.current?.weatherCode)
        val temp = u.weather?.current?.temperature2m?.let { Math.round(it / 2) }
        // La période de la journée fait partie de la clé: le plan se rafraîchit en préparation quand la lumière change,
        // mais jamais pendant une session (la session garde le plan reçu à la préparation).
        val period = SolMoment.periodAt(System.currentTimeMillis(), u.selectedSpot?.lat ?: SolMoment.DEFAULT_LAT, u.selectedSpot?.lng ?: SolMoment.DEFAULT_LNG)
        return listOf(u.selectedSpot?.id, u.targetSpecies.sorted(), u.selectedRod.id, u.current, u.clarity, u.ranked.map { it.lure.id to it.lure.quantity }, sky, temp, period).joinToString("|")
    }

    val activeSession: StateFlow<com.toutie.fishing.core.local.db.SessionEntity?> =
        sessionDao.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Démarre la session avec le leurre de départ choisi, ou avec le meilleur choix. */
    fun start(onStarted: (Long) -> Unit) {
        val u = ui.value
        val lureId = u.startLureId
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
                        chosenCurrent = if (u.conditionsChosen) u.current.orEmpty() else "",
                        chosenClarity = if (u.conditionsChosen) u.clarity.orEmpty() else "",
                    )
                )
            if (lureId != null) {
                sessionDao.insertUse(com.toutie.fishing.core.local.db.SessionLureUseEntity(sessionId = id, lureId = lureId, startedAt = now, suggestedRank = (u.suggestions.indexOfFirst { it.first.lure.id == lureId } + 1)))
            }
            planner.saveFor(id)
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

    fun chooseLure(id: Long) {
        val now = ui.value.startLureId
        pick.update { it.copy(lureTouched = true, lureId = if (now == id) null else id) }
    }

    fun setClarity(v: String?) =
        pick.update { it.copy(clarity = v, current = if (it.touched) it.current else ui.value.current, touched = true) }

    fun setCurrent(v: String?) =
        pick.update { it.copy(current = v, clarity = if (it.touched) it.clarity else ui.value.clarity, touched = true) }
}
