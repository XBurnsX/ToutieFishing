package com.toutie.fishing.feature.session

import android.graphics.Bitmap
import android.util.Base64
import com.toutie.fishing.BuildConfig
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

data class CastZone(val place: String, val why: String, val how: String)

data class CastAdvice(
    val summary: String,
    val zones: List<CastZone>,
    val lureId: Long?,
    val lureWhy: String,
    val altLureId: Long?,
    val altWhy: String,
    val caveat: String,
)

/** Sol regarde 1 à 3 photos de l'endroit où le pêcheur se trouve et dit où lancer et avec quoi. */
@Singleton
class CastAdvisor @Inject constructor() {
    private val client =
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()

    suspend fun advise(photos: List<Bitmap>, context: JSONObject, validLureIds: Set<Long>): Result<CastAdvice> =
        withContext(Dispatchers.IO) {
            runCatching {
                val key = BuildConfig.OPENAI_API
                if (key.isBlank()) error("Clé OpenAI absente de local.properties")
                if (photos.isEmpty()) error("Ajoute au moins une photo")
                val content = JSONArray()
                content.put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", "Voici ${photos.size} photo(s) de l'endroit exact où je suis. Contexte (JSON):\n$context")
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
                val body =
                    JSONObject()
                        .put("model", "gpt-6.2-sol")
                        .put("max_completion_tokens", 4000)
                        .put("response_format", JSONObject().put("type", "json_object"))
                        .put(
                            "messages",
                            JSONArray()
                                .put(JSONObject().put("role", "system").put("content", PROMPT))
                                .put(JSONObject().put("role", "user").put("content", content)),
                        )
                val request =
                    Request.Builder()
                        .url("https://api.openai.com/v1/chat/completions")
                        .header("Authorization", "Bearer $key")
                        .post(body.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                client.newCall(request).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error(
                            when (resp.code) {
                                401 -> "Clé OpenAI refusée (401)"
                                429 -> "Limite ou crédit OpenAI atteint (429)"
                                else -> "Erreur OpenAI (${resp.code})"
                            }
                        )
                    }
                    val msg = JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                    parse(JSONObject(msg.getString("content")), validLureIds)
                }
            }
        }

    private fun parse(j: JSONObject, valid: Set<Long>): CastAdvice {
        val zones = mutableListOf<CastZone>()
        val za = j.optJSONArray("zones") ?: JSONArray()
        for (i in 0 until za.length()) {
            val o = za.optJSONObject(i) ?: continue
            val place = o.optString("endroit").trim()
            if (place.isBlank()) continue
            zones += CastZone(place, o.optString("pourquoi").trim(), o.optString("comment_lancer").trim())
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
        )
    }

    companion object {
        private val PROMPT =
            """
            Tu es un guide de pêche expert au Québec. Le pêcheur vit à Port-Cartier (Côte-Nord) et pêche surtout la truite mouchetée (omble de fontaine) dans de petits ruisseaux, des rivières et des bords de lac. Il ne pêche pas l'hiver.
            Tu reçois 1 à 3 photos prises par le pêcheur à l'endroit EXACT où il se trouve en ce moment. Un spot est grand: cet endroit peut être très différent de la fiche du spot, alors fie-toi d'abord aux photos.
            Base-toi UNIQUEMENT sur ce que tu vois: courant visible, profondeur apparente, rochers, remous, fosses, berges, végétation, ombrage, clarté de l'eau, obstacles pour le lancer. N'invente rien que les photos ne montrent pas. Si les photos sont floues, si on ne voit pas l'eau, ou si tu ne peux pas juger, dis-le clairement dans "avertissement".
            Donne 1 à 3 zones précises où lancer (dis où: devant, à gauche, à droite, derrière quel obstacle, tête ou fond de fosse, sous la rive; donne une distance seulement si tu peux l'estimer prudemment), pourquoi, et comment présenter le leurre (lancer vers l'amont ou en travers, vitesse, pauses).
            Choisis ensuite le leurre du coffre le mieux adapté à CES conditions visibles, à la météo et à la canne. N'utilise que les id de la liste fournie. Ne choisis jamais un leurre hors des limites de poids de la canne. Si aucun ne convient, mets leurre_id à null et explique-le. Tu peux proposer un leurre alternatif (autre technique) ou null.
            Tiens compte des prises déjà faites dans la session (lieu, leurre) seulement si c'est utile. Les conseils sont des estimations, jamais des probabilités de capture.
            Réponds en JSON strict avec exactement ces clés: resume (2 phrases max sur ce que tu vois), zones (liste de {endroit, pourquoi, comment_lancer}), leurre_id (nombre ou null), pourquoi_leurre, leurre_alternatif_id (nombre ou null), pourquoi_alternatif, avertissement (texte, vide si rien à signaler).
            """
                .trimIndent()
    }
}
