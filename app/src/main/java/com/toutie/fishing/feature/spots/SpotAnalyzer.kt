package com.toutie.fishing.feature.spots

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

data class SpotAnalysis(
    val waterType: String,
    val clarity: String,
    val current: String,
    val species: List<String>,
    val structure: String,
    val json: String,
)

val SPOT_SPECIES = listOf("Truite mouchetée", "Truite grise", "Brochet", "Bar rayé")
val CURRENT_LEVELS = listOf("Aucun", "Faible", "Moyen", "Fort")
val CLARITY_LEVELS = listOf("Claire", "Légèrement trouble", "Trouble")

@Singleton
class SpotAnalyzer @Inject constructor() {
    private val client =
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()

    suspend fun analyze(bitmaps: List<Bitmap>): Result<SpotAnalysis> =
        withContext(Dispatchers.IO) {
            runCatching {
                val key = BuildConfig.OPENAI_API
                if (key.isBlank()) error("Clé OpenAI absente de local.properties")

                val content = JSONArray()
                content.put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", "Voici ${bitmaps.size} photo(s) du même spot de pêche. Déduis seulement ce que tu vois.")
                )
                bitmaps.take(4).forEach { bmp ->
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
                        .put("model", MODEL)
                        .put("max_completion_tokens", 4000)
                        .put("response_format", JSONObject().put("type", "json_object"))
                        .put(
                            "messages",
                            JSONArray()
                                .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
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
                    parse(JSONObject(msg.getString("content")))
                }
            }
        }

    private fun parse(j: JSONObject): SpotAnalysis {
        fun pick(v: String, allowed: List<String>) = allowed.firstOrNull { it.equals(v.trim(), true) } ?: ""
        val species = mutableListOf<String>()
        j.optJSONArray("especes")?.let { arr ->
            for (i in 0 until arr.length()) pick(arr.optString(i), SPOT_SPECIES).takeIf { it.isNotEmpty() }?.let(species::add)
        }
        val out =
            JSONObject()
                .put("structure", j.optString("structure").trim())
                .put("conseils", j.optString("conseils").trim())
                .put("confiance", j.optString("confiance").trim())
        return SpotAnalysis(
            waterType = pick(j.optString("type_eau"), WATER_TYPES),
            clarity = pick(j.optString("clarte"), CLARITY_LEVELS),
            current = pick(j.optString("courant"), CURRENT_LEVELS),
            species = species.distinct(),
            structure = j.optString("structure").trim(),
            json = out.toString(),
        )
    }

    private companion object {
        const val MODEL = "gpt-6.2-sol"

        val SYSTEM_PROMPT =
            """
            Tu es un expert en pêche sportive au Québec. Le pêcheur vit à Port-Cartier (Côte-Nord) et pêche surtout la truite mouchetée (omble de fontaine) dans de petits ruisseaux (moins de 5 m de large), des rivières et des bords de lac. Ses 4 espèces: Truite mouchetée, Truite grise (touladi), Brochet, Bar rayé. Il ne pêche pas l'hiver.
            Tu reçois 1 à 4 photos d'un même spot de pêche. Déduis seulement ce que tu vois. Tu ne peux pas connaître la profondeur réelle: ne l'invente jamais. Si les photos ne permettent pas de décider d'un champ, laisse-le vide ("" ou []).
            Réponds en JSON strict avec exactement ces clés:
            - type_eau: un de Ruisseau, Rivière, Petit lac, Grand lac, Étang, Fleuve,
            - clarte: une de Claire, Légèrement trouble, Trouble,
            - courant: un de Aucun, Faible, Moyen, Fort,
            - especes: liste parmi Truite mouchetée, Truite grise, Brochet, Bar rayé: seulement celles réalistes pour ce type d'eau et ce milieu (Bar rayé seulement fleuve ou estuaire, Truite grise seulement grand lac ou grande eau froide, Brochet seulement eau calme avec végétation),
            - structure: ce que tu vois qui compte pour la pêche, en une phrase courte (fosses, rapides, bois mort, herbiers, roche, berge, etc.),
            - conseils: 2 phrases maximum: où lancer et comment aborder le spot, en précisant que c'est une estimation faite à partir des photos,
            - confiance: haute, moyenne ou basse.
            """.trimIndent()
    }
}
