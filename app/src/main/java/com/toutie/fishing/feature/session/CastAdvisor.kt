package com.toutie.fishing.feature.session

import android.graphics.Bitmap
import android.util.Base64
import com.toutie.fishing.BuildConfig
import com.toutie.fishing.core.ai.AiGateway
import java.io.ByteArrayOutputStream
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

data class CastZone(val place: String, val why: String, val how: String, val photo: Int = 1, val x: Int? = null, val y: Int? = null)

data class CastAdvice(
    val summary: String,
    val zones: List<CastZone>,
    val lureId: Long?,
    val lureWhy: String,
    val altLureId: Long?,
    val altWhy: String,
    val caveat: String,
    /** Ce que les photos montrent du courant et de la clarté (null = pas clair). */
    val seenCurrent: String? = null,
    val seenClarity: String? = null,
)

/** Sol regarde 1 à 3 photos de l'endroit où le pêcheur se trouve et dit où lancer et avec quoi. */
@Singleton
class CastAdvisor @Inject constructor() {
    /** Test (débogage seulement): rejoue une réponse enregistrée et des photos déjà sur l'appareil, sans appel payant. */
    @Volatile var debugReplay: JSONObject? = null
    @Volatile var debugPhotos: List<android.net.Uri> = emptyList()

    private val client =
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()

    suspend fun advise(photos: List<Bitmap>, context: JSONObject, validLureIds: Set<Long>, fresh: List<Boolean> = emptyList()): Result<CastAdvice> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (photos.isEmpty()) error("Ajoute au moins une photo")
                val content = JSONArray()
                content.put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", "Voici ${photos.size} photo(s) de l'endroit exact où je suis. " +
                            "Origine des photos dans l'ordre: " + photos.indices.joinToString(", ") { i -> "photo ${i + 1} = " + if (fresh.getOrNull(i) == true) "prise pendant la session" else "importée de la galerie (peut dater d'un autre jour)" } +
                            ". Contexte (JSON):\n$context")
                )
                photos.forEach { bmp ->
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    content.put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                    )
                }
                val replay = if (BuildConfig.DEBUG) debugReplay else null
                if (replay != null) return@runCatching parse(replay, validLureIds, photos.size)
                val reply = AiGateway.complete("photos_session", "gpt-6.2-sol", PROMPT, content, 5000)
                parse(AiGateway.json(reply), validLureIds, photos.size)
            }
        }

    private fun parse(j: JSONObject, valid: Set<Long>, photoCount: Int = 3): CastAdvice {
        val zones = mutableListOf<CastZone>()
        val za = j.optJSONArray("zones") ?: JSONArray()
        for (i in 0 until za.length()) {
            val o = za.optJSONObject(i) ?: continue
            val place = o.optString("endroit").trim()
            if (place.isBlank()) continue
            if (zones.size >= 3) continue
            zones += CastZone(
                place, o.optString("pourquoi").trim(), o.optString("comment_lancer").trim(),
                photo = o.optInt("photo", 1).coerceAtLeast(1),
                // Un numéro de photo qui n'existe pas: pas de repère plutôt qu'un repère sur la mauvaise photo.
                x = if (o.optInt("photo", 1) in 1..photoCount && o.has("x") && !o.isNull("x")) o.optInt("x").coerceIn(0, 100) else null,
                y = if (o.optInt("photo", 1) in 1..photoCount && o.has("y") && !o.isNull("y")) o.optInt("y").coerceIn(0, 100) else null,
            )
        }
        fun id(k: String): Long? = if (j.isNull(k)) null else j.optLong(k, -1).takeIf { it in valid }
        return CastAdvice(
            summary = j.optString("resume").trim(),
            zones = zones,
            lureId = id("leurre_id"),
            lureWhy = j.optString("pourquoi_leurre").trim(),
            altLureId = id("leurre_alternatif_id"),
            altWhy = j.optString("pourquoi_alternatif").trim(),
            caveat = j.optString("avertissement").trim(),
            seenCurrent = j.optJSONObject("conditions_vues")?.let { c -> c.optString("courant").takeIf { it in listOf("Aucun", "Faible", "Moyen", "Fort") } },
            seenClarity = j.optJSONObject("conditions_vues")?.let { c -> c.optString("clarte").takeIf { it in listOf("Claire", "Légèrement trouble", "Trouble") } },
        )
    }

    companion object {
        internal val PROMPT =
            """
            Tu es un guide de pêche expert au Québec. Le pêcheur vit à Port-Cartier (Côte-Nord), pêche surtout la truite mouchetée (omble de fontaine) dans de petits ruisseaux, rivières et bords de lac. Il pêche depuis la rive. Ne refuse JAMAIS de répondre à cause de la saison, du froid ou de la date. Ne déduis JAMAIS la présence de glace ou de neige à partir de la date ou de l'heure: ne parle de glace que si tu en vois réellement sur une photo. Tu peux parler du froid si la température de la météo réelle (fournie dans le contexte) le justifie, même sans neige visible. Les photos peuvent avoir été prises un autre jour: ne compare jamais la date ou la saison des photos à celles d'aujourd'hui.
            Tu reçois 1 à 3 photos prises par le pêcheur à l'endroit EXACT où il se trouve en ce moment, numérotées 1, 2, 3 dans l'ordre reçu, et le contexte en JSON: le moment (heure, lever et coucher du soleil), la météo, les conditions du jour (avec leur "source"), la fiche du spot et ses zones prometteuses, la canne, les leurres proposables avec leur fiche, le plan de départ A/B/C et l'état de la session (leurres déjà essayés, temps passé, tentatives). Un spot est grand: cet endroit peut être très différent de la fiche du spot, alors fie-toi d'abord aux photos.
            Base-toi sur ce que tu vois: courant visible, profondeur apparente, rochers, remous, fosses, berges, végétation, ombrage, clarté de l'eau, obstacles pour le lancer. N'invente rien que les photos ne montrent pas. Si elles sont floues ou si on ne voit pas l'eau, dis-le dans "avertissement".
            RÈGLES
            - Donne 1 à 3 zones précises où lancer (max 3). Pour chaque zone, indique sur quelle photo elle se trouve ("photo": 1, 2 ou 3) et sa position sur cette photo en pourcentage ("x": 0 à 100 depuis la gauche, "y": 0 à 100 depuis le haut), pour que l'appli pose un repère numéroté. Si tu hésites sur l'endroit exact, mets le centre de la zone. Une même zone vue sur deux photos n'est comptée qu'une fois.
            - Pour chaque zone: où (devant, à gauche, derrière quel obstacle, tête ou fond de fosse, sous la rive), pourquoi, et comment lancer (vers l'amont ou en travers, vitesse, pauses). Donne une distance seulement si tu peux l'estimer prudemment, en pieds.
            - Choisis ensuite le leurre le mieux adapté à CES conditions visibles, à la lumière du moment, à la météo et à la canne. N'utilise que les id de leurres_du_coffre; chaque id retourné doit y être. Ne choisis jamais un leurre hors_limites_canne. Si aucun ne convient, leurre_id = null et explique. Tu peux proposer un leurre alternatif d'une autre présentation, ou null.
            - Tiens compte de l'état de la session: ne reproduis pas tel quel un leurre déjà essayé longtemps sans touche dans les mêmes conditions, sauf si ce que tu vois le justifie (dis-le). Les prises déjà faites comptent seulement si c'est utile.
            - Photos de la galerie (« importée de la galerie »): elles servent seulement à analyser les structures et les zones de pêche. Pour elles, mets conditions_vues à null pour le courant et la clarté. Seules les photos « prises pendant la session » peuvent te faire voir les conditions actuelles.
            - Conditions vues: dis ce que les photos montrent du courant et de la clarté (conditions_vues), seulement si tu le vois clairement, sinon null. Les conditions_du_jour dont la source est « observé par le pêcheur pendant la session » ont TOUJOURS priorité sur ce que tu déduis d'une photo: choisis le leurre et les zones selon elles, et ne les contredis pas. Si les photos semblent différentes, dis-le en une phrase dans avertissement, sans changer ton conseil.
            - Cohérence: chaque zone doit avoir le bon numéro de photo, un repère (x, y) posé exactement sur l'endroit décrit dans "endroit", et le texte doit décrire ce repère. Classe les zones par priorité: la zone 1 est la meilleure, et quand tu dis « commence par la zone N », N doit être la zone la plus prioritaire. Ne mets jamais un repère sur un endroit que tu ne vois pas: si tu n'es pas sûr de l'endroit exact, ne donne pas cette zone.
            - Les durées du contexte sont au format hh:mm:ss (clés en _hh_mm_ss): cite-les ainsi.
            - Unités: distances et profondeurs en pieds, poids des leurres en grammes. N'écris jamais cm, m ni kg.
            - Ne parle jamais de règlement, de permis, de sécurité, d'éclairage ou de vérifier une date. Conseils concrets, en français québécois simple, aucune probabilité de capture.
            Réponds en JSON strict avec exactement ces clés: resume (2 phrases max sur ce que tu vois), conditions_vues ({courant: "Aucun"|"Faible"|"Moyen"|"Fort"|null, clarte: "Claire"|"Légèrement trouble"|"Trouble"|null}), zones (liste de {photo, x, y, endroit, pourquoi, comment_lancer}), leurre_id (nombre ou null), pourquoi_leurre, leurre_alternatif_id (nombre ou null), pourquoi_alternatif, avertissement (texte, vide si rien à signaler).
            """
                .trimIndent()
    }
}
