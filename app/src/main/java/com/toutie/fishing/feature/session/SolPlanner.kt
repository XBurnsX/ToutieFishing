package com.toutie.fishing.feature.session

import com.toutie.fishing.core.ai.AiGateway
import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.core.local.db.SessionCatchEntity
import com.toutie.fishing.core.local.db.SessionEntity
import com.toutie.fishing.core.local.db.SpotEntity
import com.toutie.fishing.feature.home.domain.model.Weather
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Le plan de pêche que GPT donne pour UN leurre. */
data class SolLurePlan(
    val lureId: Long,
    val technique: String,
    val why: String,
    val where: String,
    val sinkSeconds: Int,
    val sinkDetail: String,
    val retrieve: String,
    val speed: String,
    val rodPosition: String,
    val ifNoBite: String,
    val nextLureId: Long?,
    /** "A", "B" ou "C" quand Sol en fait un des trois choix prioritaires. */
    val choice: String? = null,
    /** Ce qu'on cherche avec ce choix (pour B et C: ce qu'on change par rapport au précédent). */
    val goal: String = "",
    /** Numéro d'une zone prometteuse du spot (fiche du spot), ou null. */
    val zoneId: Int? = null,
)

/** Les leurres du coffre classés du meilleur au moins bon pour la session, chacun avec son plan. */
data class SolPlan(val lures: List<SolLurePlan>, val note: String, val choices: Map<String, Long> = emptyMap())

/** Réponse à « Ça ne mord pas »: diagnostic + le plan à suivre maintenant (autre leurre ou même leurre, autre technique). */
data class NoBiteAdvice(val diagnostic: String, val switchLure: Boolean, val plan: SolLurePlan, val switchZone: Boolean = false)

/**
 * Sol version GPT: reçoit tout le contexte de la session (spot, conditions, météo, matériel, leurres,
 * historique de prises) et répond avec un plan par leurre. Les règles locales restent le plan de secours hors réseau.
 */
@Singleton
class SolPlanner @Inject constructor(@dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context) {
    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(150, TimeUnit.SECONDS).build()

    private val _latest = MutableStateFlow<SolPlan?>(null)
    /** Dernier plan reçu à la préparation: la session en cours le réutilise. */
    val latest: StateFlow<SolPlan?> = _latest.asStateFlow()

    private var cacheKey: String? = null
    private var cachePlan: SolPlan? = null

    @Volatile var debugReplay: JSONObject? = null
    @Volatile var debugReplayNoBite: JSONObject? = null

    private fun planFile(sessionId: Long) = java.io.File(java.io.File(appContext.filesDir, "session-plans").apply { mkdirs() }, "$sessionId.json")

    /** Garde le plan reçu à la préparation avec la session: il survit à la fermeture de l'appli et n'est jamais remplacé. */
    fun saveFor(sessionId: Long) {
        val p = _latest.value ?: return
        runCatching {
            val lures = JSONArray()
            p.lures.forEach { l ->
                lures.put(
                    JSONObject().put("leurre_id", l.lureId).put("technique", l.technique).put("pourquoi", l.why).put("ou_lancer", l.where)
                        .put("secondes_descente", l.sinkSeconds).put("descente_detail", l.sinkDetail).put("recuperation", l.retrieve)
                        .put("vitesse_animation", l.speed).put("position_canne", l.rodPosition).put("si_aucune_touche", l.ifNoBite)
                        .put("leurre_suivant_id", l.nextLureId ?: JSONObject.NULL).put("choix", l.choice ?: JSONObject.NULL)
                        .put("objectif", l.goal).put("zone_id", l.zoneId ?: JSONObject.NULL),
                )
            }
            val ch = JSONObject().also { o -> p.choices.forEach { (k, v) -> o.put(k, v) } }
            planFile(sessionId).writeText(JSONObject().put("leurres", lures).put("remarque", p.note).put("choix", ch).toString())
        }
    }

    private fun attemptsFile(sessionId: Long) = java.io.File(java.io.File(appContext.filesDir, "session-plans").apply { mkdirs() }, "$sessionId-tentatives.json")

    /** Historique des « Ça ne mord pas » de la session: gardé sur disque, il survit à la fermeture de l'appli. */
    fun loadAttempts(sessionId: Long): JSONArray = runCatching { JSONArray(attemptsFile(sessionId).readText()) }.getOrDefault(JSONArray())

    fun saveAttempts(sessionId: Long, attempts: JSONArray) {
        runCatching { attemptsFile(sessionId).writeText(attempts.toString()) }
    }

    fun loadFor(sessionId: Long): SolPlan? =
        runCatching {
            val f = planFile(sessionId)
            if (!f.exists()) return null
            val j = JSONObject(f.readText())
            val arr = j.getJSONArray("leurres")
            val valid = (0 until arr.length()).map { arr.getJSONObject(it).getLong("leurre_id") }.toSet()
            val lures = (0 until arr.length()).mapNotNull { i ->
                parsePlan(arr.getJSONObject(i), valid)?.let { p -> p.copy(choice = arr.getJSONObject(i).optString("choix").takeIf { it in listOf("A", "B", "C") }) }
            }
            val ch = LinkedHashMap<String, Long>()
            j.optJSONObject("choix")?.let { o -> o.keys().forEach { k -> ch[k] = o.getLong(k) } }
            SolPlan(lures, j.optString("remarque"), ch)
        }.getOrNull()

    fun cached(key: String): SolPlan? = if (key == cacheKey) cachePlan else null

    suspend fun plan(key: String, context: JSONObject, validIds: Set<Long>): Result<SolPlan> =
        withContext(Dispatchers.IO) {
            runCatching {
                // Test (débogage seulement): rejoue une réponse déjà reçue, sans appel payant.
                val j = (if (com.toutie.fishing.BuildConfig.DEBUG) debugReplay else null) ?: chat("plan_session", PLAN_PROMPT, "Contexte de la session (JSON):\n$context")
                val arr = j.optJSONArray("leurres") ?: JSONArray()
                val plans = (0 until arr.length()).mapNotNull { parsePlan(arr.optJSONObject(it), validIds) }.distinctBy { it.lureId }
                if (plans.isEmpty()) error("Toutie n'a proposé aucun leurre")
                // Les choix A, B, C doivent être des leurres réellement classés; un identifiant inconnu ou répété est retiré.
                val ranked = plans.map { it.lureId }.toSet()
                val picked = LinkedHashMap<String, Long>()
                j.optJSONObject("choix_prioritaires")?.let { o ->
                    listOf("A", "B", "C").forEach { k ->
                        val id = if (o.isNull(k)) null else o.optLong(k, -1).takeIf { it in ranked && it in validIds }
                        if (id != null && id !in picked.values) picked[k] = id
                    }
                }
                val tagged = plans.map { p -> p.copy(choice = picked.entries.firstOrNull { it.value == p.lureId }?.key) }
                SolPlan(tagged, j.optString("remarque").trim(), picked)
            }.onSuccess {
                cacheKey = key
                cachePlan = it
                _latest.value = it
            }
        }

    suspend fun noBite(context: JSONObject, validIds: Set<Long>): Result<NoBiteAdvice> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (com.toutie.fishing.BuildConfig.DEBUG) runCatching { java.io.File(appContext.filesDir, "test-v2/plan/last_nobite_ctx.json").writeText(context.toString()) }
                val j = (if (com.toutie.fishing.BuildConfig.DEBUG) debugReplayNoBite else null) ?: chat("ca_ne_mord_pas", NOBITE_PROMPT, "Contexte de la session (JSON):\n$context")
                val plan = parsePlan(j.optJSONObject("plan"), validIds) ?: error("Toutie n'a pas donné de nouveau plan")
                NoBiteAdvice(j.optString("diagnostic").trim(), j.optBoolean("changer_de_leurre", true), plan, j.optBoolean("changer_de_zone", false))
            }
        }

    private fun parsePlan(o: JSONObject?, valid: Set<Long>): SolLurePlan? {
        o ?: return null
        val id = o.optLong("leurre_id", -1).takeIf { it in valid } ?: return null
        val next = if (o.isNull("leurre_suivant_id")) null else o.optLong("leurre_suivant_id", -1).takeIf { it in valid && it != id }
        return SolLurePlan(
            lureId = id,
            technique = o.optString("technique").trim(),
            why = o.optString("pourquoi").trim(),
            where = o.optString("ou_lancer").trim(),
            sinkSeconds = o.optInt("secondes_descente", 0).coerceIn(0, 60),
            sinkDetail = o.optString("descente_detail").trim(),
            retrieve = o.optString("recuperation").trim(),
            speed = o.optString("vitesse_animation").trim(),
            rodPosition = o.optString("position_canne").trim(),
            ifNoBite = o.optString("si_aucune_touche").trim(),
            nextLureId = next,
            goal = o.optString("objectif").trim(),
            zoneId = if (o.isNull("zone_id") || !o.has("zone_id")) null else o.optInt("zone_id", -1).takeIf { it > 0 },
        )
    }

    private fun chat(feature: String, system: String, user: String): JSONObject =
        AiGateway.json(AiGateway.complete(feature, "gpt-6.2-sol", system, user, 8000))

    companion object {
        private const val COMMON =
            """
            Tu es un guide de pêche expert au Québec. Le pêcheur vit à Port-Cartier (Côte-Nord), pêche surtout la truite mouchetée (omble de fontaine) dans de petits ruisseaux, rivières et bords de lac, et mange ce qu'il garde. Il pêche depuis la rive, sans se déplacer beaucoup. Ne refuse JAMAIS de répondre à cause de la saison, du froid ou de la date: donne toujours un plan, et mentionne la température de l'eau seulement comme une condition.
            Règles strictes:
            - Toutes les durées du contexte (temps d'utilisation, temps écoulé, temps avant le coucher) sont au format hh:mm:ss et leurs clés finissent par _hh_mm_ss. Cite-les dans ce même format, jamais en minutes ni en heures décimales.
            - S'il existe au moins un leurre utilisable, tu dois en classer au moins un. Ne renvoie jamais une liste vide.
            - N'utilise QUE les id de leurres fournis dans le contexte. Un leurre marqué hors_limites_canne ne doit jamais être recommandé.
            - Ne suppose jamais une donnée absente du contexte (profondeur, courant, clarté, structure). Si elle est inconnue, donne un conseil prudent qui marche sans elle, et dis-le.
            - La température de l'eau est une estimation à partir de l'air des derniers jours, pas une mesure.
            - Utilise l'historique personnel (historique_par_leurre, sorties_recentes) seulement quand il ressemble aux conditions actuelles, et n'en tire pas de probabilités. Les conditions_du_jour ont une "source": "choisi par le pêcheur" passe avant la fiche du spot.
            - Conseils concrets, en français québécois simple, 1 à 2 phrases courtes par champ. Aucune probabilité de capture, aucune promesse.
            - Poids des poissons en livres, longueurs en pouces, poids des leurres en grammes, profondeurs et distances en pieds.
            """
        internal val PLAN_PROMPT =
            """
            Tu es un guide de pêche expert au Québec. Le pêcheur vit à Port-Cartier (Côte-Nord), pêche surtout la truite mouchetée (omble de fontaine) dans de petits ruisseaux, rivières et bords de lac, et mange ce qu'il garde. Il pêche depuis la rive, sans se déplacer beaucoup. Ne refuse JAMAIS de répondre à cause de la saison, du froid ou de la date: donne toujours un plan, et mentionne la température de l'eau seulement comme une condition.

            Tu prépares la stratégie AVANT la session. Tu reçois le contexte en JSON: le moment (date, heure, lever et coucher du soleil), la météo, l'eau, le spot et ses zones prometteuses, la canne, les leurres avec leur fiche technique, et l'historique réel du pêcheur. Ton travail: choisir avec quoi commencer, où lancer exactement et comment animer, puis quoi changer si rien ne mord.

            RÈGLES
            - S'il existe au moins un leurre utilisable, classe-en au moins un. N'utilise QUE les id fournis: chaque identifiant que tu retournes doit appartenir à la liste leurres_du_coffre. Un leurre marqué hors_limites_canne ne doit jamais être recommandé.
            - Ne suppose jamais une donnée absente. Si elle est inconnue, donne un conseil qui marche sans elle et dis-le.
            - La température de l'eau est une estimation à partir de l'air des derniers jours, pas une mesure.
            - Conditions: les champs conditions_du_jour ont une "source". "choisi par le pêcheur" passe avant la fiche du spot. La fiche du spot peut dater d'un autre jour.
            - Le moment compte. Tiens compte de la période de la journée et de la luminosité (aube, crépuscule, plein soleil, temps couvert) pour choisir la couche d'eau, la visibilité du leurre (reflets, vibrations, couleur) et la vitesse. Le temps avant le coucher ou depuis le lever te dit si la lumière change bientôt. Tiens compte du vent (force et direction) pour l'endroit où se placer et la façon de lancer.
            - Fiches techniques des leurres: utilise flottabilite, couche_eau, descente_pi_par_s, vibrations, reflets, bruit, risque_accrochage, structures, technique_principale, techniques_alternatives, eviter_quand et les scores (conditions_ia: 0-100, especes_ia: 0-100). "Inconnu" veut dire qu'on ne sait pas. Un leurre dont eviter_quand correspond aux conditions actuelles passe après les autres. La descente est une estimation approximative.
            - Zones prometteuses du spot: si le spot a des zones, choisis pour chaque plan la zone la plus adaptée à ce leurre et à la présentation, et renvoie son zone_id. Dans ou_lancer, nomme la zone (ex: "Zone 2, derrière le gros bloc") puis dis où viser par rapport au courant ou à l'obstacle. Si le spot n'a pas de zones ou s'il n'y a pas de spot, zone_id = null.
            - Profondeur: elle est inconnue sauf si profondeur_pi est un nombre. Ne l'invente jamais. Adapte secondes_descente selon le risque d'accrochage du leurre, la structure visible du spot (roches, bois mort), la vitesse de descente estimée, le courant et la couche d'eau recherchée. Zéro seconde est permis pour un leurre coulant (ramener tout de suite) quand l'eau est peu profonde ou encombrée. Quand la profondeur est inconnue, propose une approche progressive et dis quand allonger la descente. Un leurre flottant ou suspendu ne "descend" pas: secondes_descente = 0.
            - Historique: utilise historique_par_leurre et sorties_recentes. Regarde le rendement (prises par heure d'utilisation), pas le nombre de prises seul. Les sorties sans prise comptent. Chaque ligne a trois niveaux: le total, "sur_ce_spot" et "conditions_comparables" (même espèce, même ciel, air à ±5 °C, même période de la journée). Ne mélange jamais ces niveaux: cite chaque chiffre avec sa propre ligne, jamais le total en disant "conditions comparables". Associe toujours les chiffres à leur leurre_id. Le courant, la clarté et la température de l'eau ne sont pas enregistrés pour les sorties passées: ne prétends pas qu'une sortie passée avait les mêmes conditions d'eau. Si un leurre a moins de 1 heure d'utilisation, dis que l'échantillon est mince. N'en tire aucune probabilité.
            - Comparer les conditions: une situation est comparable d'abord si c'est le même spot, la même espèce et le même type de plan d'eau, puis selon le courant, la clarté, la température de l'eau, la luminosité et la météo. Un lac calme à 11 °C n'est pas comparable à un ruisseau en crue à 11 °C.
            - Les trois choix prioritaires doivent être DIFFÉRENTS: A = le meilleur pour commencer; B = une présentation différente si A ne donne rien (un autre type de leurre que A: ex. cuillère ondulante si A est une tournante); C = un changement de couche d'eau ou d'approche par rapport à A et B (ex. suspendu ou plus profond, ou une autre zone). Pour chacun, "objectif" dit en une phrase ce qu'on cherche: pour A ce qu'il vise, pour B et C ce qu'on change par rapport au choix précédent. N'utilise pas trois leurres presque identiques. S'il y a moins de trois leurres pertinents, laisse les choix manquants à null: ne force jamais un troisième choix.
            - Unités: poids des poissons en livres, longueurs en pouces, poids des leurres en grammes, profondeurs et distances en pieds (pi), descente en pi/s ou en secondes. N'écris jamais cm, m ni kg.
            - Conseils concrets, en français québécois simple, 1 à 2 phrases courtes par champ. Aucune probabilité de capture, aucune promesse. Chaque instruction doit pouvoir s'exécuter sans réfléchir.
            - Ne parle jamais de règlement, de permis, de saison d'ouverture, de limites de prises, de sécurité, d'éclairage ou de vérifier une date. Les dates de l'historique sont exactes. Le champ remarque ne sert qu'à un avertissement de pêche utile (ex: la profondeur est inconnue); sinon, chaîne vide.

            TÂCHE
            Classe les leurres utilisables du meilleur au moins bon pour CETTE session (maximum 8, le meilleur en premier) et donne un plan complet pour chacun. Puis désigne les choix A, B et C parmi eux.

            Réponds en JSON strict:
            {"choix_prioritaires":{"A":id ou null,"B":id ou null,"C":id ou null},
             "leurres":[{"leurre_id":nombre,
               "choix":"A" ou "B" ou "C" ou null,
               "objectif":"ce qu'on cherche avec ce choix (vide si choix = null)",
               "technique":"nom court de 2 à 4 mots",
               "pourquoi":"pourquoi ce leurre ici et maintenant (moment, lumière, eau, fiche, historique)",
               "zone_id":numéro d'une zone du spot ou null,
               "ou_lancer":"zone + où lancer et dans quelle direction",
               "secondes_descente":nombre entier (0 = ramener tout de suite),
               "descente_detail":"quoi faire à l'impact et pendant la descente",
               "recuperation":"technique de récupération",
               "vitesse_animation":"vitesse et animation",
               "position_canne":"position de la canne",
               "si_aucune_touche":"quoi modifier après 5 lancers sans touche (ne commence pas par 'Après 5 lancers' et ne nomme pas le leurre suivant: l'appli l'ajoute)",
               "leurre_suivant_id":nombre ou null}],
             "remarque":"avertissement utile ou chaîne vide"}
            """
                .trimIndent()
        private val NOBITE_PROMPT =
            (COMMON +
                """
                Tâche: le pêcheur appuie sur « Ça ne mord pas ». Tu reçois l'état de la session (etat_session: temps écoulé, leurre en cours, zone en cours, plan_initial_A_B_C, leurres_deja_essayes avec le temps passé et les prises, tentatives_precedentes (chaque « Ça ne mord pas » déjà traité: leurre, technique, zone, diagnostic), techniques et zones déjà recommandées, prises obtenues, meteo_au_depart à comparer à la meteo actuelle) ainsi que le même contexte qu'avant la session (moment, météo, conditions, spot et ses zones prometteuses, leurres utilisables, historique). Adapte la stratégie SANS demander de nouvelle photo.
                Tu peux changer UNE ou PLUSIEURS de ces choses: la présentation du même leurre, le leurre, la couche d'eau (descente) ou la ZONE. Choisis le changement le plus utile et dis pourquoi dans "diagnostic" (2 phrases max).
                - Les conditions du moment comptent: si la lumière a changé depuis le départ (voir maintenant et temps_avant_coucher_hh_mm_ss) ou si le vent a tourné, tiens-en compte.
                - Zones: si le spot a des zones_prometteuses et que le temps passé dans la zone en cours est suffisant sans touche, propose une AUTRE zone (zone_id différent de la zone en cours, idéalement une zone pas encore recommandée) et mets "changer_de_zone": true. Sinon garde la même zone. Renvoie toujours le zone_id de la zone où lancer, ou null s'il n'y a pas de zone. N'invente jamais un numéro de zone.
                - Conditions de l'eau: si la source de conditions_du_jour est « observé par le pêcheur pendant la session », c'est ce qu'il voit maintenant et c'est plus fiable que conditions_au_depart. Si elles diffèrent, dis ce que ça change (ex: eau devenue trouble, courant plus fort) et adapte leurre, profondeur ou zone.
                - Compare meteo_au_depart et meteo (ciel, vent, pression, température): si quelque chose a changé, dis-le et ajuste. Les conditions_du_jour sont celles que le pêcheur a choisies au départ; tu ne sais pas si l'eau a changé depuis.
                - Ne répète jamais une stratégie (leurre + technique + zone) déjà essayée sans avoir rien pris, sauf si les conditions ont changé: dans ce cas, dis lequel. Tu peux garder le même leurre si tu changes la profondeur, la technique ou la zone.
                - Ne répète pas une technique ou une zone déjà recommandée sans raison. Si le temps passé avec le leurre est très court (moins de 00:10:00), dis-lui de persévérer un peu et ajuste seulement la présentation.
                - Ne propose que des leurres dont l'id est dans leurres_du_coffre. N'utilise jamais un leurre hors_limites_canne.
                - Dans plan.objectif, dis en une phrase ce qui change par rapport à ce que le pêcheur fait maintenant. Dans plan.si_aucune_touche, ne commence pas par « Après 5 lancers » et ne nomme pas le leurre suivant.
                - Ne parle jamais de règlement, de permis, de sécurité, d'éclairage ou de vérifier une date. Profondeur inconnue: approche progressive, descente adaptée au risque d'accrochage (0 seconde permis).
                Réponds en JSON strict: {"diagnostic":"...","changer_de_leurre":true ou false,"changer_de_zone":true ou false,"plan":{"leurre_id":nombre (le leurre à utiliser maintenant),"objectif":"...","technique":"nom court","pourquoi":"...","zone_id":nombre ou null,"ou_lancer":"zone + où viser","secondes_descente":nombre entier,"descente_detail":"...","recuperation":"...","vitesse_animation":"...","position_canne":"...","si_aucune_touche":"...","leurre_suivant_id":nombre ou null}}
                """)
                .trimIndent()
    }
}

/** Construit le contexte JSON envoyé à GPT (préparation et session en cours). */
object SolContext {
    fun build(
        spot: SpotEntity?,
        species: Collection<String>,
        current: String?,
        clarity: String?,
        weather: Weather?,
        waterTempC: Double?,
        rod: EquipmentEntity?,
        rodMinG: Double?,
        rodMaxG: Double?,
        gear: List<EquipmentEntity>,
        lures: List<EquipmentEntity>,
        tooHeavyIds: Set<Long>,
        history: JSONArray,
    ): JSONObject {
        val ctx = JSONObject()
        ctx.put("especes_visees", JSONArray(species.toList()))
        if (spot != null) {
            ctx.put(
                "spot",
                JSONObject().put("nom", spot.name).put("type", spot.waterType).put("largeur", spot.width).put("structure", spot.structure)
                    .put("especes_connues", spot.species).put("notes", spot.notes)
                    .put("analyse_photo_precedente", runCatching { JSONObject(spot.analysis) }.getOrNull() ?: spot.analysis),
            )
        } else {
            ctx.put("spot", "aucun spot choisi")
        }
        ctx.put("conditions_du_jour", JSONObject().put("courant", current ?: "non précisé").put("clarte_eau", clarity ?: "non précisée").put("profondeur", "inconnue"))
        weather?.current?.let { c ->
            ctx.put(
                "meteo",
                JSONObject().put("temperature_air_c", c.temperature2m).put("ciel", c.weatherCode?.description).put("vent_kmh", c.windSpeed10m).put("pression_hpa", c.pressureMsl),
            )
        }
        waterTempC?.let { ctx.put("temperature_eau_estimee_c", Math.round(it * 10) / 10.0) }
        rod?.let { r ->
            val o = JSONObject().put("nom", r.name).put("caracteristiques", runCatching { JSONObject(r.specs) }.getOrNull() ?: JSONObject())
            rodMinG?.let { o.put("poids_leurre_min_g", it) }
            rodMaxG?.let { o.put("poids_leurre_max_g", it) }
            ctx.put("canne", o)
        }
        fun gearJson(e: EquipmentEntity) =
            JSONObject().put("nom", e.name).put("marque", e.brand).put("type", e.subcategory)
                .put("caracteristiques", runCatching { JSONObject(e.specs) }.getOrNull() ?: JSONObject())
        ctx.put("moulinets_et_fils_du_coffre", JSONArray(gear.map(::gearJson)))
        val arr = JSONArray()
        lures.filter { it.quantity > 0 }.forEach { l ->
            val o = JSONObject().put("id", l.id).put("quantite_en_stock", l.quantity).put("type", l.subcategory).put("marque", l.brand).put("nom", l.name)
            if (l.color.isNotBlank()) o.put("couleur", l.color)
            l.weightG?.let { o.put("poids_g", it) }
            runCatching { JSONObject(l.specs) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("caracteristiques", it) }
            runCatching { JSONObject(l.advice) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("conseils_ia", it) }
            if (l.id in tooHeavyIds) o.put("hors_limites_canne", true)
            arr.put(o)
        }
        ctx.put("leurres_du_coffre", arr)
        ctx.put("historique_personnel_des_prises", history)
        return ctx
    }

    /** Les 30 dernières prises du pêcheur sur ces espèces (avec ciel, température, spot, leurre) pour repérer les conditions similaires. */
    fun history(catches: List<SessionCatchEntity>, sessions: List<SessionEntity>, lures: List<EquipmentEntity>, species: Collection<String>): JSONArray {
        val sById = sessions.associateBy { it.id }
        val lById = lures.associateBy { it.id }
        val out = JSONArray()
        catches.filter { it.species in species }.sortedByDescending { it.at }.take(30).forEach { c ->
            val o = JSONObject().put("espece", c.species).put("date", java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(c.at)))
            sById[c.sessionId]?.spotName?.takeIf { it.isNotBlank() }?.let { o.put("spot", it) }
            c.lureId?.let { lById[it] }?.let { o.put("leurre", (it.brand + " " + it.name).trim()) }
            if (c.sky.isNotBlank()) o.put("ciel", c.sky)
            c.tempC?.let { o.put("temperature_air_c", it) }
            c.windKmh?.let { o.put("vent_kmh", it) }
            c.pressureHpa?.let { o.put("pression_hpa", it) }
            if (c.place.isNotBlank()) o.put("endroit", c.place)
            out.put(o)
        }
        return out
    }
}
