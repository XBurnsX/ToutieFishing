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
)

data class LureStat(val lure: EquipmentEntity?, val catches: Int, val millis: Long)

data class ActiveUi(
    val session: SessionEntity? = null,
    val catches: List<SessionCatchEntity> = emptyList(),
    val currentLure: EquipmentEntity? = null,
    val allLures: List<EquipmentEntity> = emptyList(),
    val suggestions: List<Pair<RankedLure, String>> = emptyList(),
    val tooHeavyIds: Set<Long> = emptySet(),
    val uses: List<SessionLureUseEntity> = emptyList(),
    val species: List<String> = emptyList(),
    val spot: com.toutie.fishing.core.local.db.SpotEntity? = null,
    val weather: com.toutie.fishing.feature.home.domain.model.Weather? = null,
    val rod: EquipmentEntity? = null,
    val rodMinG: Double? = null,
    val rodMaxG: Double? = null,
)

data class AdviceUi(
    val photos: List<Uri> = emptyList(),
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
    holder: CurrentWeatherHolder,
    @ApplicationContext private val appContext: Context,
    private val advisor: CastAdvisor,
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

    private val _advice = MutableStateFlow(AdviceUi())
    val advice: StateFlow<AdviceUi> = _advice.asStateFlow()

    fun addPhoto(uri: Uri) = _advice.update { if (it.photos.size >= 3) it else it.copy(photos = it.photos + uri, result = null, error = null) }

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
            val ctx = org.json.JSONObject()
            u.spot?.let { sp ->
                ctx.put(
                    "fiche_du_spot",
                    org.json.JSONObject()
                        .put("nom", sp.name)
                        .put("type", sp.waterType)
                        .put("largeur", sp.width)
                        .put("courant", sp.current)
                        .put("clarte", sp.clarity)
                        .put("structure", sp.structure)
                        .put("especes", sp.species),
                )
            }
            ctx.put("especes_visees", org.json.JSONArray(u.species))
            u.weather?.current?.let { c ->
                ctx.put(
                    "meteo",
                    org.json.JSONObject()
                        .put("temperature_c", c.temperature2m)
                        .put("ciel", c.weatherCode?.description)
                        .put("vent_kmh", c.windSpeed10m)
                        .put("pression_hpa", c.pressureMsl),
                )
            }
            u.rod?.let { r ->
                val co = org.json.JSONObject().put("nom", r.name).put("caracteristiques", runCatching { org.json.JSONObject(r.specs) }.getOrNull() ?: org.json.JSONObject())
                u.rodMinG?.let { co.put("poids_leurre_min_g", it) }
                u.rodMaxG?.let { co.put("poids_leurre_max_g", it) }
                ctx.put("canne", co)
            }
            u.currentLure?.let { ctx.put("leurre_en_cours_id", it.id) }
            val lures = org.json.JSONArray()
            u.allLures.filter { it.quantity > 0 }.forEach { l ->
                val o = org.json.JSONObject().put("quantite_en_stock", l.quantity).put("id", l.id).put("type", l.subcategory).put("marque", l.brand).put("nom", l.name)
                if (l.color.isNotBlank()) o.put("couleur", l.color)
                l.weightG?.let { o.put("poids_g", it) }
                runCatching { org.json.JSONObject(l.specs) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("caracteristiques", it) }
                runCatching { org.json.JSONObject(l.advice) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("conseils_ia", it) }
                if (l.id in u.tooHeavyIds) o.put("hors_limites_canne", true)
                lures.put(o)
            }
            ctx.put("leurres_du_coffre", lures)
            val prises = org.json.JSONArray()
            u.catches.forEach { c ->
                prises.put(org.json.JSONObject().put("espece", c.species).put("leurre_id", c.lureId).put("endroit", c.place))
            }
            ctx.put("prises_de_la_session", prises)
            advisor
                .advise(bitmaps, ctx, u.allLures.filter { it.id !in u.tooHeavyIds && it.quantity > 0 }.map { it.id }.toSet())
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
                    lureId = s.currentLureId,
                    lengthCm = d.lengthCm,
                    weightLb = d.weightLb,
                    released = d.released,
                    place = d.place,
                    note = d.note,
                    lat = d.lat,
                    lng = d.lng,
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
