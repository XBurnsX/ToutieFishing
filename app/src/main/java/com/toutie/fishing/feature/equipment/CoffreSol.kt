package com.toutie.fishing.feature.equipment

import android.content.Context
import com.toutie.fishing.BuildConfig
import com.toutie.fishing.core.ai.AiGateway
import com.toutie.fishing.core.local.db.EquipmentEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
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

data class LureNote(val role: String, val note: String, val alternatives: List<Long>)

data class SetupNote(val rodId: Long?, val reelId: Long?, val note: String, val tooHeavy: List<Long>)

/** Ce que Sol a retenu du coffre, gardé dans un fichier de l'app. */
data class CoffreProfile(
    val generatedAt: Long,
    val signature: String,
    val itemCount: Int,
    val summary: String,
    val lures: Map<Long, LureNote>,
    val setups: List<SetupNote>,
    val gaps: List<String>,
)

@Singleton
class CoffreRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val file = File(context.filesDir, "coffre_sol.json")
    private val _profile = MutableStateFlow(read())
    val profile: StateFlow<CoffreProfile?> = _profile.asStateFlow()

    private val client =
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()

    fun signatureOf(items: List<EquipmentEntity>): String =
        items
            .sortedBy { it.id }
            .joinToString("|") { "${it.id}:${it.name}:${it.brand}:${it.weightG}:${it.specs}:${it.advice.length}" }
            .hashCode()
            .toString()

    suspend fun analyze(items: List<EquipmentEntity>): Result<CoffreProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (items.isEmpty()) error("Ton coffre est vide")

                val input = JSONArray()
                items.sortedBy { it.id }.forEach { e -> input.put(describe(e)) }
                val reply = AiGateway.complete("analyse_coffre", "gpt-6.2-sol", PROMPT, "Voici tout le coffre du pêcheur:\n$input", 10000)
                val profile = parse(AiGateway.json(reply), items)
                file.writeText(toJson(profile).toString())
                _profile.value = profile
                profile
            }
        }

    private fun describe(e: EquipmentEntity): JSONObject {
        val o =
            JSONObject()
                .put("id", e.id)
                .put("categorie", e.category)
                .put("type", e.subcategory)
                .put("marque", e.brand)
                .put("nom", e.name)
        if (e.color.isNotBlank()) o.put("couleur", e.color)
        e.weightG?.let { o.put("poids_g", it) }
        runCatching { JSONObject(e.specs) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("caracteristiques", it) }
        runCatching { JSONObject(e.conditions) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("conditions_ia", it) }
        runCatching { JSONObject(e.species) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("especes_ia", it) }
        runCatching { JSONObject(e.advice) }.getOrNull()?.takeIf { it.length() > 0 }?.let { o.put("conseils_ia", it) }
        return o
    }

    private fun parse(j: JSONObject, items: List<EquipmentEntity>): CoffreProfile {
        val valid = items.map { it.id }.toSet()
        fun ids(a: JSONArray?): List<Long> =
            (0 until (a?.length() ?: 0)).mapNotNull { a!!.optLong(it, -1).takeIf { id -> id in valid } }
        val lures = mutableMapOf<Long, LureNote>()
        val la = j.optJSONArray("leurres") ?: JSONArray()
        for (i in 0 until la.length()) {
            val o = la.optJSONObject(i) ?: continue
            val id = o.optLong("id", -1)
            if (id !in valid) continue
            lures[id] = LureNote(o.optString("role").trim(), o.optString("note").trim(), ids(o.optJSONArray("alternatives")).filter { it != id })
        }
        val setups = mutableListOf<SetupNote>()
        val sa = j.optJSONArray("ensembles") ?: JSONArray()
        for (i in 0 until sa.length()) {
            val o = sa.optJSONObject(i) ?: continue
            fun idOrNull(k: String) = o.optLong(k, -1).takeIf { it in valid }
            // « tooHeavy » = hors des limites de la canne (trop lourds + trop légers): c'est ce que le reste de l'appli lit.
            setups += SetupNote(idOrNull("canne_id"), idOrNull("moulinet_id"), o.optString("note").trim(), (ids(o.optJSONArray("leurres_trop_lourds")) + ids(o.optJSONArray("leurres_trop_legers"))).distinct())
        }
        val gaps = j.optJSONArray("manques")?.let { a -> (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotBlank() } } ?: emptyList()
        return CoffreProfile(System.currentTimeMillis(), signatureOf(items), items.size, j.optString("resume").trim(), lures, setups, gaps)
    }

    private fun toJson(p: CoffreProfile): JSONObject =
        JSONObject()
            .put("generatedAt", p.generatedAt)
            .put("signature", p.signature)
            .put("itemCount", p.itemCount)
            .put("summary", p.summary)
            .put(
                "lures",
                JSONArray().also { a ->
                    p.lures.forEach { (id, n) ->
                        a.put(JSONObject().put("id", id).put("role", n.role).put("note", n.note).put("alternatives", JSONArray(n.alternatives)))
                    }
                },
            )
            .put(
                "setups",
                JSONArray().also { a ->
                    p.setups.forEach { s ->
                        a.put(
                            JSONObject()
                                .put("rod", s.rodId ?: -1)
                                .put("reel", s.reelId ?: -1)
                                .put("note", s.note)
                                .put("tooHeavy", JSONArray(s.tooHeavy))
                        )
                    }
                },
            )
            .put("gaps", JSONArray(p.gaps))

    private fun read(): CoffreProfile? =
        runCatching {
                val j = JSONObject(file.readText())
                val lures = mutableMapOf<Long, LureNote>()
                val la = j.getJSONArray("lures")
                for (i in 0 until la.length()) {
                    val o = la.getJSONObject(i)
                    val alts = o.getJSONArray("alternatives")
                    lures[o.getLong("id")] = LureNote(o.optString("role"), o.optString("note"), (0 until alts.length()).map { alts.getLong(it) })
                }
                val sa = j.getJSONArray("setups")
                val setups =
                    (0 until sa.length()).map { i ->
                        val o = sa.getJSONObject(i)
                        val th = o.getJSONArray("tooHeavy")
                        SetupNote(
                            o.optLong("rod", -1).takeIf { it >= 0 },
                            o.optLong("reel", -1).takeIf { it >= 0 },
                            o.optString("note"),
                            (0 until th.length()).map { th.getLong(it) },
                        )
                    }
                val ga = j.getJSONArray("gaps")
                CoffreProfile(
                    j.getLong("generatedAt"),
                    j.getString("signature"),
                    j.getInt("itemCount"),
                    j.optString("summary"),
                    lures,
                    setups,
                    (0 until ga.length()).map { ga.getString(it) },
                )
            }
            .getOrNull()

    private companion object {
        val PROMPT =
            """
            Tu es un expert en pêche sportive au Québec. Le pêcheur vit à Port-Cartier (Côte-Nord) et pêche surtout la truite mouchetée dans de petits ruisseaux (moins de 5 m), des rivières et des bords de lac. Ses espèces: Truite mouchetée, Truite grise (touladi), Brochet, Bar rayé. Pas de pêche d'hiver.

            Tu reçois la liste complète de son équipement (leurres, cannes, moulinets, fils, etc.), avec des identifiants. Tu dois apprendre ce coffre pour t'en servir plus tard dans tes suggestions.

            DONNÉES
            Chaque leurre peut avoir une fiche technique: conseils_ia (flottabilité, couche d'eau, action, comportement à l'arrêt, vibrations, reflets, bruit, risque d'accrochage, structures, technique principale et alternatives, descente en pieds par seconde, montage, à éviter quand, confiance), conditions_ia et especes_ia (scores de 0 à 100: 0-19 très inadapté, 20-39 peu adapté, 40-59 acceptable, 60-79 bien adapté, 80-94 excellent, 95-100 exceptionnel). "Inconnu" ou une donnée absente veut dire qu'on ne sait pas: n'en déduis rien. La descente est une estimation approximative.

            RÈGLES
            - Base-toi seulement sur les données fournies. N'invente aucune caractéristique. Si une donnée manque, dis-le. N'utilise que les identifiants fournis.
            - Unités: longueurs en po, profondeurs et distances en pi, poids des leurres en g, poids des poissons en lb. N'écris jamais cm, m ni kg.
            - Limites d'une canne: 1 oz = 28,35 g. Un leurre dont le poids correspond à la limite à l'arrondi près (1/16 oz = 1,77 g, 1/8 oz = 3,54 g, 1/4 oz = 7,09 g, 3/8 oz = 10,63 g, tolérance 0,05 g) est DANS les limites. Ne le signale pas.
            - Le stock n'est pas fourni: ne parle jamais de leurres épuisés ou en quantité.
- Dans tous tes textes (resume, note, role, pourquoi, manques), nomme un leurre par sa marque et son modèle (ajoute la couleur ou le poids seulement pour distinguer deux variantes). N'écris JAMAIS un identifiant dans une phrase: les identifiants servent seulement dans les listes d'identifiants.
- Respecte la catégorie réelle du leurre (champ type). Une cuillère tournante à corps souple reste une cuillère tournante: elle ne comble pas un manque de leurres souples.
            - Accorde la priorité à la truite mouchetée en petit ruisseau, rivière et bord de lac. Ne considère pas automatiquement l'absence de matériel spécialisé pour le touladi, le brochet ou le bar rayé comme une lacune importante. Évalue chaque manque selon son utilité réelle pour les habitudes du pêcheur.

            Réponds en JSON strict avec ces clés:
            - resume: 2 à 3 phrases sur ce que contient le coffre et son point fort.
            - leurres: liste d'objets {id, role (court, fondé sur la couche d'eau, la technique principale et les conditions, ex: "Subsurface en eau claire, ruisseau"), note (1 phrase), alternatives (identifiants de leurres capables de remplir le même rôle dans des conditions similaires: compare la couche d'eau accessible, l'action, les vibrations, la vitesse de récupération, les conditions favorables et le poids; tiens compte des techniques alternatives compatibles; ne force jamais une équivalence; vide s'il n'y en a pas de vraiment équivalent)}. Un objet par leurre.
            - ensembles: liste d'objets {canne_id, moulinet_id (ou null), note (1 phrase: l'ensemble convient-il aux leurres et au fil, et pourquoi), leurres_trop_lourds (identifiants plus lourds que le max de la canne), leurres_trop_legers (identifiants plus légers que le min de la canne); les deux vides si aucun ou si la canne n'a pas de limites}. Un objet par canne.
            - couverture: liste d'objets {besoin, statut, leurres (identifiants), pourquoi}. Évalue les besoins utiles à ce pêcheur: les couches d'eau (surface, subsurface, mi-eau, près du fond), la flottabilité (flottant, suspendu, coulant), l'eau claire, légèrement trouble et trouble (vibrations et reflets), le courant faible, moyen et fort, les petits ruisseaux de moins de 5 m, les leurres souples avec leur montage. Ne compte dans leurres que du matériel utilisable: un leurre hors des limites de TOUTES les cannes du coffre ne compte jamais comme couverture (s'il est compatible avec une autre canne, précise laquelle dans pourquoi). statut = "Absent" (aucun leurre compatible et adapté, c'est-à-dire score d'au moins 60 pour ce besoin), "Limité" (une seule option pertinente, ou plusieurs options peu complémentaires) ou "Bien couvert" (au moins deux options adaptées et complémentaires). Le statut doit être cohérent avec la liste leurres et avec pourquoi. Un excellent leurre unique pour un besoin peut suffire: dis-le dans pourquoi au lieu de conclure automatiquement à un manque. pourquoi = 1 phrase sur l'utilité réelle pour ses habitudes.
            - doublons: liste d'objets {leurres (identifiants), type, note}. type = "Redondance" (usages vraiment similaires) ou "Variation utile" (des finitions, poids ou tailles différents apportent des possibilités complémentaires selon la luminosité, la clarté de l'eau ou la profondeur). note = 1 phrase. Vide s'il n'y en a pas.
            - manques: liste de phrases courtes, seulement pour les besoins dont le statut est "Absent" ou "Limité" et qui comptent vraiment pour ses habitudes. Vide si rien d'important.
            """
                .trimIndent()
    }
}
