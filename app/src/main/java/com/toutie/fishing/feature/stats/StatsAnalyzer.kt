package com.toutie.fishing.feature.stats

import com.toutie.fishing.BuildConfig
import com.toutie.fishing.core.ai.AiGateway
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class StatFinding(val text: String, val reliability: String)

data class StatsAnalysis(val summary: String, val findings: List<StatFinding>, val toTry: List<String>, val limits: String)

/** Sol lit tes résultats réels (pas la théorie) et dit ce qu'on peut en conclure, en tenant compte de l'échantillon. */
@Singleton
class StatsAnalyzer @Inject constructor(@dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context) {
    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()

    suspend fun analyze(period: StatsPeriod, species: String?, d: StatsData): Result<StatsAnalysis> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (d.outings == 0) error("Aucune sortie dans cette période")
                val userMsg = "Résultats du pêcheur:\n${toJson(period, species, d)}"
                if (BuildConfig.DEBUG) runCatching { java.io.File(appContext.filesDir, "test-v2/plan/last_stats_ctx.txt").also { it.parentFile?.mkdirs() }.writeText(userMsg) }
                val reply = AiGateway.complete("statistiques", "gpt-6.2-sol", PROMPT, userMsg, 4000)
                parse(AiGateway.json(reply))
            }
        }

    private fun parse(j: JSONObject): StatsAnalysis {
        val f = mutableListOf<StatFinding>()
        val fa = j.optJSONArray("constats") ?: JSONArray()
        for (i in 0 until fa.length()) {
            val o = fa.optJSONObject(i) ?: continue
            val t = o.optString("texte").trim()
            if (t.isNotBlank()) f += StatFinding(t, o.optString("fiabilite").trim())
        }
        val tr = mutableListOf<String>()
        val ta = j.optJSONArray("a_essayer") ?: JSONArray()
        for (i in 0 until ta.length()) ta.optString(i).trim().takeIf { it.isNotBlank() }?.let { tr += it }
        return StatsAnalysis(j.optString("resume").trim(), f, tr, j.optString("limites").trim())
    }

    /** Durée au format hh:mm:ss, comme le pêcheur la lit. */
    private fun hms(ms: Long): String = hhmmss(ms)

    private fun toJson(period: StatsPeriod, species: String?, d: StatsData): JSONObject {
        fun grp(l: List<StatGroup>) =
            JSONArray().also { a ->
                l.forEach { g ->
                    a.put(
                        JSONObject().put("nom", g.name).put("sorties", g.outings).put("sorties_sans_prise", g.emptyOutings).put("prises", g.catches)
                            .put("temps_de_peche_hh_mm_ss", hms(g.millis)).put("prises_par_heure", g.perHour ?: JSONObject.NULL)
                    )
                }
            }
        return JSONObject()
            .put("periode", period.label)
            .put("espece_filtree", species ?: "toutes")
            .put("prises", d.fish)
            .put("sorties", d.outings)
            .put("sorties_avec_prises", d.outingsWithCatch)
            .put("temps_de_peche_hh_mm_ss", hms(d.millis))
            .put("longueur_moyenne_po", d.avgCm?.let { Math.round(it / 2.54 * 10) / 10.0 } ?: JSONObject.NULL)
            .put("poids_moyen_lb", d.avgLb ?: JSONObject.NULL)
            .put(
                "leurres",
                JSONArray().also { a ->
                    d.lures.forEach { l ->
                        a.put(
                            JSONObject().put("nom", l.title).put("details", l.sub).put("prises", l.catches)
                                .put("sorties_ou_utilise", l.outings)
                                .put("temps_d_usage_hh_mm_ss", hms(l.millis)).put("prises_par_heure", l.perHour ?: JSONObject.NULL)
                                .put(
                                    "par_spot",
                                    JSONArray().also { sa ->
                                        l.bySpot.forEach { r ->
                                            sa.put(
                                                JSONObject().put("spot", r.spot).put("sorties", r.outings).put("prises", r.catches)
                                                    .put("temps_d_usage_hh_mm_ss", hms(r.millis))
                                                    .put("prises_par_heure", if (r.millis >= MIN_MS) r.catches * 3_600_000.0 / r.millis else JSONObject.NULL)
                                            )
                                        }
                                    },
                                )
                                .put("prises_par_espece", JSONObject().also { o -> l.bySpecies.forEach { (sp, n) -> o.put(sp, n) } })
                        )
                    }
                },
            )
            .put(
                "recolte_poissons_gardes",
                JSONObject()
                    .put("gardes", d.harvest.kept)
                    .put("poids_total_lb_des_pesees", d.harvest.weightLb)
                    .put("gardes_avec_poids", d.harvest.weighed)
                    .put("gardes_par_sortie", d.harvest.perOuting ?: JSONObject.NULL),
            )
            .put(
                "remise_a_l_eau",
                JSONObject()
                    .put("relachees", d.release.released)
                    .put("gardees", d.release.kept)
                    .put("non_renseignees", d.release.unknown)
                    .put("pourcentage_relachees_parmi_les_renseignees", d.release.percent ?: JSONObject.NULL),
            )
            .put("duree_moyenne_d_une_sortie_hh_mm_ss", hms(d.avgSessionMs))
            .put("sorties_sans_rendement_horaire_pauses_inconnues", d.hourSessionsSkipped)
            .put("especes_disponibles", JSONArray(d.speciesAvailable))
            .put(
                "records_par_espece",
                JSONArray().also { a ->
                    d.records.forEach { r ->
                        a.put(
                            JSONObject().put("espece", r.species).put("prises", r.count)
                                .put("plus_longue_po", r.maxCm?.let { Math.round(it / 2.54 * 10) / 10.0 } ?: JSONObject.NULL)
                                .put("plus_lourde_lb", r.maxLb ?: JSONObject.NULL)
                        )
                    }
                },
            )
            .put("remise_a_l_eau_par_espece", JSONArray().also { a -> d.releaseBySpecies.forEach { r -> a.put(JSONObject().put("espece", r.species).put("relachees", r.released).put("gardees", r.kept).put("non_renseignees", r.unknown)) } })
            .put("gardes_par_espece", JSONArray().also { a -> d.harvest.bySpecies.forEach { r -> a.put(JSONObject().put("espece", r.name).put("gardes", r.kept).put("poids_lb_des_pesees", r.weightLb).put("gardes_avec_poids", r.weighed)) } })
            .put("gardes_par_spot", JSONArray().also { a -> d.harvest.bySpot.forEach { r -> a.put(JSONObject().put("spot", r.name).put("gardes", r.kept).put("poids_lb_des_pesees", r.weightLb).put("gardes_avec_poids", r.weighed)) } })
            .put(
                "sorties_sans_prise",
                JSONObject().put("total", d.fails.empty).put("sorties_terminees", d.fails.done)
                    .put("conditions_ou_ca_arrive_le_plus", JSONArray().also { a -> d.fails.worst.forEach { (k, g) -> a.put(JSONObject().put("type", k).put("condition", g.name).put("sorties_terminees", g.doneOutings).put("sans_prise", g.emptyOutings)) } }),
            )
            .put(
                "leurre_suggere_par_l_appli_vs_autre",
                JSONObject().put("suivi", grp(listOf(d.suggestion.followed))).put("autre", grp(listOf(d.suggestion.other))).put("usages_inconnus", d.suggestion.unknownUses),
            )
            .put("score_annonce_vs_rendement_reel", JSONObject().put("tranches", grp(d.calibration.bands)).put("sorties_sans_score", d.calibration.withoutScore))
            .put("spots", grp(d.spots))
            .put(
                "saisons",
                JSONArray().also { a ->
                    d.seasons.forEach { se ->
                        a.put(
                            JSONObject().put("saison", se.year).put("sorties", se.outings).put("prises", se.catches)
                                .put("gardes", se.kept).put("poids_garde_lb", se.keptLb)
                                .put("temps_de_peche_hh_mm_ss", hms(se.millis)).put("prises_par_heure", se.perHour ?: JSONObject.NULL)
                        )
                    }
                },
            )
            .put("ciel", grp(d.skies))
            .put("temperature", grp(d.temps))
            .put("vent", grp(d.winds))
            .put("pression", grp(d.pressures))
            .put(
                "avant_la_premiere_prise",
                JSONObject()
                    .put("mediane_hh_mm_ss", d.firstCatch.medianMs?.let { hms(it) } ?: JSONObject.NULL)
                    .put("moyenne_hh_mm_ss", d.firstCatch.avgMs?.let { hms(it) } ?: JSONObject.NULL)
                    .put("meilleure_hh_mm_ss", d.firstCatch.bestMs?.let { hms(it) } ?: JSONObject.NULL)
                    .put("sorties_avec_prise", d.firstCatch.waits.size)
                    .put("sorties_sans_prise", d.firstCatch.noCatch),
            )
            .put(
                "pertes_de_leurres",
                JSONObject().put("total_periode", d.lossStats.total)
                    .put("par_spot", JSONObject().also { o -> d.lossStats.bySpot.forEach { (n, k) -> o.put(n, k) } })
                    .put("par_leurre", JSONObject().also { o -> d.lossStats.byLure.forEach { (n, k) -> o.put(n, k) } })
                    .put(
                        "a_racheter",
                        JSONArray().also { a ->
                            d.lossStats.rebuy.forEach { r -> a.put(JSONObject().put("leurre", r.title).put("en_stock", r.stock).put("prises", r.catches).put("perdus_en_tout", r.lostEver)) }
                        },
                    ),
            )
            .put("cannes", grp(d.rods))
            .put("canne_et_leurre", grp(d.combos))
            .put("prises_par_mois", JSONObject().also { o -> d.months.forEach { (m, n) -> o.put(m, n) } })
            .put(
                "rendement_par_tranche_de_2h",
                JSONObject().also { o ->
                    d.hourRates.forEach { r ->
                        o.put("${r.hour}h", JSONObject().put("prises", r.catches).put("temps_de_peche_hh_mm_ss", hms(r.millis)).put("prises_par_heure", r.perHour ?: JSONObject.NULL))
                    }
                },
            )
            .put("prises_par_tranche_de_2h", JSONObject().also { o -> d.hours.filter { it.second > 0 }.forEach { (h, n) -> o.put("${h}h", n) } })
    }

    companion object {
        private val PROMPT =
            """
            Tu analyses les RÉSULTATS RÉELS d'un pêcheur du Québec (Côte-Nord, surtout la truite mouchetée), pas la théorie: ses sessions, ses prises, le temps d'usage de chacun de ses leurres.
            La statistique la plus importante est le nombre de prises par heure d'usage d'un leurre, jamais le nombre de prises seul: un leurre utilisé 4 h avec 20 prises est meilleur qu'un leurre utilisé 30 h avec 40 prises.
            Règles strictes:
            - Tiens compte de la taille de l'échantillon (sorties, heures, prises). Avec moins d'environ 5 prises ou moins d'environ 2 heures d'usage pour un élément, ne tire PAS de conclusion: dis que les données sont insuffisantes.
            - N'invente rien qui n'est pas dans les données. Ne cite JAMAIS un nombre absent des données. Tu reçois TOUTES les statistiques de l'appli, y compris pour chaque leurre ses sorties, ses résultats par spot et ses prises par espèce: utilise-les pour comparer à spot égal (un leurre bon sur un seul spot peut seulement refléter ce spot). Une corrélation n'est pas une cause; formule en tendances observées, pas en certitudes.
            - Toutes les durées sont au format hh:mm:ss (heures:minutes:secondes) et les clés finissent par _hh_mm_ss. Cite-les dans ce même format, jamais en heures décimales.
            - Les valeurs null (prises_par_heure) veulent dire données insuffisantes.
            - Chaque constat porte une fiabilité: "faible", "moyenne" ou "bonne", selon la taille de l'échantillon.
            - Dans "a_essayer", propose des tests concrets pour mieux départager les leurres, les heures ou les conditions (par exemple utiliser davantage un leurre peu testé).
            - Écris en français québécois simple, court, sans exagérer.
            - Unités: poids des poissons en lb, longueurs en pouces (po), poids des leurres en grammes (g), virgule décimale. N'écris jamais kg, cm ni m.
            - Ne parle jamais de règlement, de permis, de sécurité ni de date à vérifier.
            Réponds en JSON strict avec exactement ces clés: resume (2 phrases max), constats (liste de {texte, fiabilite}), a_essayer (liste de textes), limites (texte: ce que ces données ne permettent pas encore de dire).
            """
                .trimIndent()
    }
}
