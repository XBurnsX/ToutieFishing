package com.toutie.fishing.feature.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toutie.fishing.core.local.db.EquipmentDao
import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.core.local.db.SessionCatchEntity
import com.toutie.fishing.core.local.db.SessionPauseEntity
import com.toutie.fishing.core.local.db.SessionDao
import com.toutie.fishing.core.local.db.SessionEntity
import com.toutie.fishing.core.local.db.SessionLureUseEntity
import com.toutie.fishing.core.local.db.SpotDao
import android.content.Context
import android.net.Uri
import com.toutie.fishing.feature.equipment.EquipmentCategory
import com.toutie.fishing.feature.equipment.loadScaledBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import com.toutie.fishing.feature.equipment.ozTextToGrams
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

data class CatchDraft(
    val species: String,
    val lengthCm: Double?,
    val weightLb: Double?,
    val released: Boolean?,
    val place: String,
    val note: String,
    val lat: Double?,
    val lng: Double?,
    val photo: String = "",
    val byOther: Boolean = false,
    val otherName: String = "",
    val otherLure: String = "",
)

data class LureStat(val lure: EquipmentEntity?, val catches: Int, val millis: Long)

data class ActiveUi(
    val session: SessionEntity? = null,
    val catches: List<SessionCatchEntity> = emptyList(),
    val currentLure: EquipmentEntity? = null,
    val allLures: List<EquipmentEntity> = emptyList(),
    val suggestions: List<Pair<RankedLure, String>> = emptyList(),
    /** Tous les leurres que l'appli peut proposer (fiche IA présente, dans la limite de la canne). */
    val rankableIds: Set<Long> = emptySet(),
    val tooHeavyIds: Set<Long> = emptySet(),
    val uses: List<SessionLureUseEntity> = emptyList(),
    val species: List<String> = emptyList(),
    val spot: com.toutie.fishing.core.local.db.SpotEntity? = null,
    val weather: com.toutie.fishing.feature.home.domain.model.Weather? = null,
    val rod: EquipmentEntity? = null,
    val rodMinG: Double? = null,
    val rodMaxG: Double? = null,
)

data class NoBiteUi(val loading: Boolean = false, val advice: NoBiteAdvice? = null, val error: String? = null)

data class AdviceUi(
    val photos: List<Uri> = emptyList(),
    /** Photos prises avec la caméra pendant la session (les autres viennent de la galerie). */
    val freshPhotos: Set<Uri> = emptySet(),
    val loading: Boolean = false,
    val result: CastAdvice? = null,
    val error: String? = null,
)

@HiltViewModel
class ActiveSessionViewModel
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
    private val sessionDao: SessionDao,
    private val equipmentDao: EquipmentDao,
    spotDao: SpotDao,
    private val holder: CurrentWeatherHolder,
    @ApplicationContext private val appContext: Context,
    private val advisor: CastAdvisor,
    private val planner: SolPlanner,
) : ViewModel() {
    private val id: Long = savedStateHandle.get<String>("id")?.toLongOrNull() ?: -1L

    val ui: StateFlow<ActiveUi> =
        combine(
                sessionDao.observe(id),
                sessionDao.observeCatches(id),
                sessionDao.observeUses(id),
                equipmentDao.observeAll(),
                spotDao.observeAll(),
                holder.weather,
            ) { values ->
                @Suppress("UNCHECKED_CAST") val s = values[0] as SessionEntity?
                @Suppress("UNCHECKED_CAST") val catches = values[1] as List<SessionCatchEntity>
                @Suppress("UNCHECKED_CAST") val uses = values[2] as List<SessionLureUseEntity>
                @Suppress("UNCHECKED_CAST") val equipment = values[3] as List<EquipmentEntity>
                @Suppress("UNCHECKED_CAST") val spots = values[4] as List<com.toutie.fishing.core.local.db.SpotEntity>
                @Suppress("UNCHECKED_CAST") val weather = values[5] as com.toutie.fishing.feature.home.domain.model.Weather?
                val lures = equipment.filter { it.category == EquipmentCategory.LEURRES.name }
                val usable = lures.filter { it.quantity > 0 }
                val rod =
                    equipment.firstOrNull { it.id == s?.rodId }
                        ?: equipment.filter { it.category == EquipmentCategory.CANNES.name }.singleOrNull()
                val rs = rod?.let { runCatching { JSONObject(it.specs) }.getOrNull() }
                val rodMin = ozTextToGrams(rs?.optString("leurre_min_oz"))
                val rodMax = ozTextToGrams(rs?.optString("leurre_max_oz"))
                val spot = spots.firstOrNull { it.id == s?.spotId }
                val species = s?.species?.split(",")?.filter { it.isNotBlank() }.orEmpty()
                val ranked =
                    rankLures(
                        lures = usable,
                        cloud = cloudiness(weather?.current?.weatherCode),
                        clarity = spot?.clarity?.takeIf { it.isNotBlank() },
                        current = spot?.current?.takeIf { it.isNotBlank() },
                        species = species,
                        rodMinG = rodMin,
                        rodMaxG = rodMax,
                    )
                ActiveUi(
                    session = s,
                    catches = catches,
                    currentLure = lures.firstOrNull { it.id == s?.currentLureId && it.quantity > 0 },
                    allLures = lures,
                    suggestions = diversify(ranked, emptySet()),
                    rankableIds = ranked.map { it.lure.id }.toSet(),
                    tooHeavyIds =
                        lures
                            .filter { l ->
                                l.weightG != null &&
                                    ((rodMax != null && l.weightG > rodMax) || (rodMin != null && l.weightG < rodMin))
                            }
                            .map { it.id }
                            .toSet(),
                    uses = uses,
                    species = species,
                    spot = spot,
                    weather = weather,
                    rod = rod,
                    rodMinG = rodMin,
                    rodMaxG = rodMax,
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ActiveUi())

    /** Leurres perdus pendant cette session. */
    val losses: StateFlow<Int> =
        sessionDao.observeAllLosses().map { l -> l.count { it.sessionId == id } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Plan GPT reçu à la préparation (null si Sol était hors ligne: on retombe sur les règles locales). */
    private val _plan = MutableStateFlow<SolPlan?>(null)
    val gptPlan: StateFlow<SolPlan?> = _plan.asStateFlow()

    init {
        // Le plan de la session est celui gardé au départ (même après avoir fermé et rouvert l'appli), jamais un plan plus récent.
        viewModelScope.launch(Dispatchers.IO) {
            _plan.value = planner.loadFor(id)
            // Les tentatives « Ça ne mord pas » déjà faites reviennent aussi après une fermeture de l'appli.
            val saved = planner.loadAttempts(id)
            attempts = saved
            for (i in 0 until saved.length()) {
                val a = saved.getJSONObject(i)
                a.optString("technique").takeIf { it.isNotBlank() }?.let { given.add(it) }
                if (!a.isNull("zone_id")) { givenZones.add(a.getInt("zone_id")); lastZone = a.getInt("zone_id") }
            }
        }
    }
    private var attempts = org.json.JSONArray()

    private val _noBite = MutableStateFlow(NoBiteUi())
    val noBite: StateFlow<NoBiteUi> = _noBite.asStateFlow()
    private val given = LinkedHashSet<String>()
    private val givenZones = LinkedHashSet<Int>()
    private var lastZone: Int? = null

    fun clearNoBite() { _noBite.value = NoBiteUi() }

    /**
     * Le contexte que Sol reçoit pendant la session (même base pour « Ça ne mord pas » et « Où lancer ici »):
     * moment, météo, conditions avec leur source, spot et zones, canne, leurres proposables, historique, état de la session.
     * Retourne le contexte et les id de leurres que Sol a le droit de recommander.
     */
    private suspend fun sessionContext(u: ActiveUi, s: com.toutie.fishing.core.local.db.SessionEntity, now: Long): Pair<JSONObject, Set<Long>> {
        val equipment = equipmentDao.observeAll().first()
        // Sol ne reçoit que les leurres que l'appli peut proposer (fiche IA présente, dans la limite de la canne), plus celui en cours.
        val proposable = u.rankableIds + setOfNotNull(s.currentLureId)
        val lures = equipment.filter { it.category == EquipmentCategory.LEURRES.name && it.quantity > 0 && it.id in proposable }
        val gear = equipment.filter { it.category == EquipmentCategory.MOULINETS.name || it.category == EquipmentCategory.FILS.name }
        val snap = u.weather.snap()
        val sessions = sessionDao.observeAllSessions().first().filter { it.id != s.id }
        val uses = sessionDao.observeAllUses().first()
        val allCatches = sessionDao.observeAllCatches().first()
        val moment = SolMoment.moment(now, u.spot?.lat, u.spot?.lng)
        val hist = SolHistory.byLure(sessions, uses, allCatches, equipment, u.species, u.spot?.id, s.sky.takeIf { it.isNotBlank() }, snap?.tempC, moment.optString("periode"))
        val recent = SolHistory.recent(sessions, uses, allCatches, equipment)
        val water = holder.lastScore?.takeIf { now - holder.lastScoreAt < 6 * 3_600_000L }?.waterTempC
        // Les conditions choisies au départ de la session passent avant celles de la fiche du spot.
        val conditions = SolConditions.of(s.chosenCurrent, s.chosenClarity, u.spot, s.obsCurrent, s.obsClarity)
        val ctx = SolContextPlus.build(
            u.spot, u.species, conditions, snap, water, u.rod, u.rodMinG, u.rodMaxG, gear, lures, u.tooHeavyIds, moment, hist, recent,
        )
        val currentPlan = _plan.value?.lures?.firstOrNull { it.lureId == s.currentLureId }
        currentPlan?.zoneId?.let { givenZones.add(it) }
        currentPlan?.let { given.add(listOf(it.technique, it.retrieve, it.speed).filter { x -> x.isNotBlank() }.joinToString(" · ")) }
        val tried = org.json.JSONArray()
        lureStats(u, now).forEach { st ->
            st.lure?.let { l -> tried.put(JSONObject().put("id", l.id).put("nom", (l.brand + " " + l.name).trim()).put("temps_hh_mm_ss", com.toutie.fishing.feature.stats.hhmmss(st.millis)).put("prises", st.catches)) }
        }
        // La zone « en cours » est celle du leurre réellement utilisé: une zone seulement recommandée mais pas adoptée ne compte pas.
        val lastForCurrent = (attempts.length() - 1 downTo 0).map { attempts.getJSONObject(it) }.firstOrNull { it.optLong("leurre_id") == s.currentLureId }
        val zoneInUse = lastForCurrent?.takeIf { !it.isNull("zone_id") }?.getInt("zone_id") ?: currentPlan?.zoneId
        val state = JSONObject()
            .put("temps_de_peche_ecoule_hh_mm_ss", com.toutie.fishing.feature.stats.hhmmss(fishingMillis(s, now)))
            .put("leurre_en_cours_id", s.currentLureId)
            .put("zone_en_cours_id", zoneInUse ?: org.json.JSONObject.NULL)
            .put("zones_deja_recommandees", org.json.JSONArray(givenZones.toList()))
            .put("leurres_deja_essayes", tried)
            .put("techniques_deja_recommandees", org.json.JSONArray(given.toList()))
            .put("prises_de_la_session", org.json.JSONArray(u.catches.map { JSONObject().put("espece", it.species).put("leurre_id", it.lureId).put("endroit", it.place) }))
        // Le plan A/B/C reçu au départ, la météo de départ et les tentatives déjà faites.
        _plan.value?.let { pl ->
            val init = org.json.JSONObject()
            pl.choices.forEach { (k, lid) ->
                pl.lures.firstOrNull { it.lureId == lid }?.let { l ->
                    init.put(k, JSONObject().put("leurre_id", lid).put("objectif", l.goal).put("technique", l.technique).put("zone_id", l.zoneId ?: org.json.JSONObject.NULL))
                }
            }
            state.put("plan_initial_A_B_C", init)
        }
        state.put(
            "meteo_au_depart",
            JSONObject().put("ciel", s.sky).put("temperature_air_c", s.tempC ?: org.json.JSONObject.NULL).put("vent_kmh", s.windKmh ?: org.json.JSONObject.NULL).put("pression_hpa", s.pressureHpa ?: org.json.JSONObject.NULL),
        )
        state.put("tentatives_precedentes", attempts)
        val atStart = SolConditions.of(s.chosenCurrent, s.chosenClarity, u.spot)
        state.put("conditions_au_depart", JSONObject().put("courant", atStart.current.value ?: "non précisé").put("clarte_eau", atStart.clarity.value ?: "non précisée"))
        ctx.put("etat_session", state)
        return ctx to (lures.map { it.id }.toSet() - u.tooHeavyIds)
    }

    /** « Ça ne mord pas »: Sol reçoit le temps écoulé, les leurres essayés, les prises et les techniques déjà données, sans nouvelle photo. */
    fun askNoBite() {
        if (_noBite.value.loading) return
        val u = ui.value
        val s = u.session ?: return
        _noBite.value = NoBiteUi(loading = true)
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val (ctx, validIds) = sessionContext(u, s, now)
            planner.noBite(ctx, validIds)
                .onSuccess { a ->
                    given.add(listOf(a.plan.technique, a.plan.retrieve, a.plan.speed).filter { x -> x.isNotBlank() }.joinToString(" · "))
                    a.plan.zoneId?.let { z -> givenZones.add(z); lastZone = z }
                    attempts.put(
                        JSONObject().put("apres_temps_de_peche_hh_mm_ss", com.toutie.fishing.feature.stats.hhmmss(fishingMillis(s, now))).put("leurre_id", a.plan.lureId).put("technique", a.plan.technique)
                            .put("zone_id", a.plan.zoneId ?: org.json.JSONObject.NULL).put("diagnostic", a.diagnostic).put("changement_de_zone", a.switchZone),
                    )
                    planner.saveAttempts(id, attempts)
                    _noBite.value = NoBiteUi(advice = a)
                }
                .onFailure { e -> _noBite.value = NoBiteUi(error = e.message ?: "Erreur") }
        }
    }

    private val _advice = MutableStateFlow(AdviceUi(photos = if (com.toutie.fishing.BuildConfig.DEBUG) advisor.debugPhotos else emptyList()))
    val advice: StateFlow<AdviceUi> = _advice.asStateFlow()

    fun addPhoto(uri: Uri, fromCamera: Boolean = false) =
        _advice.update { if (it.photos.size >= 3) it else it.copy(photos = it.photos + uri, freshPhotos = if (fromCamera) it.freshPhotos + uri else it.freshPhotos, result = null, error = null) }

    fun removePhoto(uri: Uri) = _advice.update { it.copy(photos = it.photos - uri, result = null, error = null) }

    fun clearAdvice() = _advice.update { AdviceUi() }

    /** Envoie les photos et le contexte de la session à Sol. */
    fun askSol() {
        val a = _advice.value
        if (a.photos.isEmpty() || a.loading) return
        val u = ui.value
        _advice.update { it.copy(loading = true, error = null, result = null) }
        viewModelScope.launch {
            val bitmaps = withContext(Dispatchers.IO) { a.photos.mapNotNull { loadScaledBitmap(appContext, it, 1024) } }
            if (bitmaps.isEmpty()) {
                _advice.update { it.copy(loading = false, error = "Impossible de lire les photos") }
                return@launch
            }
            val sess = u.session
            if (sess == null) { _advice.update { it.copy(loading = false, error = "Aucune session en cours") }; return@launch }
            val (ctx, validIds) = sessionContext(u, sess, System.currentTimeMillis())
            if (com.toutie.fishing.BuildConfig.DEBUG) runCatching { java.io.File(appContext.filesDir, "test-v2/plan/last_cast_ctx.json").writeText(ctx.toString()) }
            advisor
                .advise(bitmaps, ctx, validIds, a.photos.map { it in a.freshPhotos })
                .onSuccess { r -> _advice.update { it.copy(loading = false, result = r) } }
                .onFailure { e -> _advice.update { it.copy(loading = false, error = e.message ?: "Erreur") } }
        }
    }

    fun addCatch(d: CatchDraft) {
        val s = ui.value.session ?: return
        val w = ui.value.weather?.current
        viewModelScope.launch {
            sessionDao.insertCatch(
                SessionCatchEntity(
                    sessionId = id,
                    at = System.currentTimeMillis(),
                    species = d.species,
                    lureId = if (d.byOther) null else s.currentLureId,
                    lengthCm = d.lengthCm,
                    weightLb = d.weightLb,
                    released = d.released,
                    place = d.place,
                    note = d.note,
                    lat = d.lat,
                    lng = d.lng,
                    photo = d.photo,
                    byOther = d.byOther,
                    otherName = d.otherName,
                    otherLure = d.otherLure,
                    sky = skyCategory(w?.weatherCode),
                    tempC = w?.temperature2m,
                    windKmh = w?.windSpeed10m,
                    pressureHpa = w?.pressureMsl,
                )
            )
        }
    }

    fun undoCatch() {
        val last = ui.value.catches.lastOrNull() ?: return
        viewModelScope.launch { sessionDao.deleteCatch(last.id) }
    }

    /**
     * Déclare le leurre en cours perdu (fil cassé, accroché...): une unité de moins en stock, le tout
     * sans quitter la session. À 0, il reste dans le coffre mais n'est plus proposé.
     * Renvoie la quantité restante, ou null s'il n'y avait pas de leurre en cours.
     */
    fun declareLoss(onDone: (remaining: Int) -> Unit) {
        val lure = ui.value.currentLure ?: return
        val left = (lure.quantity - 1).coerceAtLeast(0)
        viewModelScope.launch {
            equipmentDao.update(lure.copy(quantity = left, lostCount = lure.lostCount + 1))
            ui.value.session?.let { s ->
                sessionDao.insertLoss(
                    com.toutie.fishing.core.local.db.LureLossEntity(
                        lureId = lure.id, sessionId = s.id, at = System.currentTimeMillis(), spotId = s.spotId, spotName = s.spotName,
                    )
                )
            }
            // Le chrono de ce leurre s'arrête tout de suite; la session, elle, continue.
            val now = System.currentTimeMillis()
            ui.value.uses.lastOrNull { it.lureId == lure.id && it.endedAt == null }?.let { u ->
                sessionDao.updateUse(u.copy(endedAt = now))
            }
            if (left == 0) ui.value.session?.let { sessionDao.update(it.copy(currentLureId = null)) }
            onDone(left)
        }
    }

    /** Le pêcheur corrige le courant ou la clarté qu'il observe maintenant (null = effacer la correction). */
    fun setObserved(current: String?, clarity: String?) {
        val s = ui.value.session ?: return
        viewModelScope.launch { sessionDao.update(s.copy(obsCurrent = current.orEmpty(), obsClarity = clarity.orEmpty())) }
    }

    fun changeLure(lureId: Long) {
        val s = ui.value.session ?: return
        if (s.currentLureId == lureId) return
        viewModelScope.launch {
            sessionDao.update(s.copy(currentLureId = lureId))
            sessionDao.insertUse(SessionLureUseEntity(sessionId = id, lureId = lureId, startedAt = System.currentTimeMillis(), suggestedRank = ui.value.suggestions.indexOfFirst { it.first.lure.id == lureId } + 1))
        }
    }

    fun togglePause() {
        val s = ui.value.session ?: return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            if (s.pausedAt == null) {
                sessionDao.update(s.copy(pausedAt = now))
                sessionDao.insertPause(SessionPauseEntity(sessionId = s.id, startedAt = now))
            } else {
                sessionDao.closePause(s.id, now)
                val d = now - s.pausedAt
                sessionDao.update(s.copy(pausedAt = null, pausedTotalMs = s.pausedTotalMs + d))
                // Le temps de pause est retiré du leurre qui était en cours.
                ui.value.uses.lastOrNull()?.takeIf { it.endedAt == null }?.let { u -> sessionDao.updateUse(u.copy(pausedMs = u.pausedMs + d)) }
            }
        }
    }

    fun finish() {
        val s = ui.value.session ?: return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val d = s.pausedAt?.let { now - it } ?: 0L
            if (d > 0) sessionDao.closePause(s.id, now)
            sessionDao.update(s.copy(endedAt = now, pausedAt = null, pausedTotalMs = s.pausedTotalMs + d))
            if (d > 0) ui.value.uses.lastOrNull()?.takeIf { it.endedAt == null }?.let { u -> sessionDao.updateUse(u.copy(pausedMs = u.pausedMs + d)) }
        }
    }
}

/** Temps de pêche réel: sans les pauses. */
fun fishingMillis(s: SessionEntity, now: Long): Long {
    val end = s.endedAt ?: now
    val pausedNow = if (s.endedAt == null) s.pausedAt?.let { now - it } ?: 0L else 0L
    return (end - s.startedAt - s.pausedTotalMs - pausedNow).coerceAtLeast(0)
}

fun lureStats(ui: ActiveUi, now: Long): List<LureStat> {
    val s = ui.session ?: return emptyList()
    val end = s.endedAt ?: now
    return ui.uses
        .mapIndexed { i, u ->
            val to = u.endedAt ?: ui.uses.getOrNull(i + 1)?.startedAt ?: end
            val pausedNow = if (s.endedAt == null && i == ui.uses.lastIndex && u.endedAt == null) s.pausedAt?.let { now - it } ?: 0L else 0L
            Triple(u.lureId, (to - u.startedAt - u.pausedMs - pausedNow).coerceAtLeast(0), u)
        }
        .groupBy { it.first }
        .map { (lureId, parts) ->
            LureStat(
                lure = ui.allLures.firstOrNull { it.id == lureId },
                catches = ui.catches.count { it.lureId == lureId },
                millis = parts.sumOf { it.second },
            )
        }
        .sortedByDescending { it.catches }
}
