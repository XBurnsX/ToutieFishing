package com.toutie.fishing.feature.equipment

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

data class LureAnalysis(
    val brand: String,
    val name: String,
    val subcategory: String,
    val isNewType: Boolean,
    val color: String,
    val depth: String,
    val conditionsJson: String,
    val speciesJson: String,
    val adviceJson: String,
    val confidence: String,
)

@Singleton
class LureAnalyzer @Inject constructor() {
    private val client =
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()

    suspend fun analyze(bitmap: Bitmap, weightG: Double?, knownTypes: List<String>, lengthIn: Double? = null, brandHint: String = "", nameHint: String = ""): Result<LureAnalysis> =
        withContext(Dispatchers.IO) {
            runCatching {
                val key = BuildConfig.OPENAI_API
                if (key.isBlank()) error("Clé OpenAI absente de local.properties")

                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

                val lengthText =
                    if (lengthIn != null) "Longueur indiquée par le pêcheur: $lengthIn po (leurre souple: le poids n'est pas toujours indiqué)." else ""
                val idText =
                    if (brandHint.isNotBlank() || nameHint.isNotBlank())
                        "Le pêcheur a écrit lui-même la marque « ${brandHint.trim()} » et le nom « ${nameHint.trim()} »: c'est fiable, garde-les tels quels dans marque et nom, et base ton analyse sur ce produit."
                    else ""
                val weightText =
                    if (weightG != null) "Poids indiqué par le pêcheur: $weightG g." else "Poids non indiqué."
                val content =
                    JSONArray()
                        .put(JSONObject().put("type", "text").put("text", "Voici la photo du leurre. $weightText $lengthText $idText Types déjà dans sa liste: ${knownTypes.joinToString(", ")}. Si le leurre correspond à l'un d'eux, réutilise-le EXACTEMENT tel qu'écrit (même orthographe, même singulier). N'invente un nouveau type que s'il n'y a vraiment aucune correspondance."))
                        .put(
                            JSONObject()
                                .put("type", "image_url")
                                .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                        )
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
                    val msg =
                        JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                    parse(JSONObject(msg.getString("content")))
                }
            }
        }

    private fun parse(j: JSONObject): LureAnalysis {
        fun clean(s: String) = s.trim().let { if (it.equals("inconnu", true)) "" else it }
        val cond = JSONObject()
        val c = j.optJSONObject("conditions") ?: JSONObject()
        CONDITION_KEYS.forEach { (k, _) -> cond.put(k, c.optInt(k, 0).coerceIn(0, 100)) }
        val spec = JSONObject()
        val s = j.optJSONObject("especes") ?: JSONObject()
        SPECIES.forEach { sp -> spec.put(sp, s.optInt(sp, 0).coerceIn(0, 100)) }
        fun txt(k: String): String {
            val v = j.opt(k)
            return when (v) {
                is JSONArray -> (0 until v.length()).joinToString(", ") { v.optString(it) }
                null -> ""
                else -> v.toString()
            }.trim()
        }
        val advice = JSONObject()
        ADVICE_KEYS.forEach { (k, _) -> advice.put(k, txt(k)) }
        advice.put("descente_cm_s", j.optInt("vitesse_descente_cm_s", 0).coerceIn(0, 200))
        return LureAnalysis(
            brand = clean(j.optString("marque")),
            name = clean(j.optString("nom")),
            subcategory = j.optString("sous_categorie").trim(),
            isNewType = j.optBoolean("nouveau_type", false),
            color = clean(j.optString("couleur")),
            depth = clean(j.optString("profondeur")),
            conditionsJson = cond.toString(),
            speciesJson = spec.toString(),
            adviceJson = advice.toString(),
            confidence = j.optString("confiance").trim(),
        )
    }

    private companion object {
        const val MODEL = "gpt-6.2-sol"

        val SYSTEM_PROMPT =
            """
            Tu es un expert en pêche sportive au Québec. Le pêcheur vit à Port-Cartier (Côte-Nord) et pêche surtout la truite mouchetée (omble de fontaine) dans de petits ruisseaux (moins de 5 m de large), des rivières et des bords de lac. Ses 4 espèces: Truite mouchetée, Truite grise (touladi), Brochet, Bar rayé. Il ne pêche pas l'hiver.
            Tu reçois la photo d'un leurre, avec son poids et/ou sa longueur (les leurres souples comme les nymphes ou les vers se décrivent par la longueur, pas par le poids). Identifie le leurre comme le ferait un pêcheur d'expérience: par sa forme, sa matière et ses détails, MÊME SANS TEXTE VISIBLE (exemples de produits courants: Berkley PowerBait Power Nymph, Blue Fox Vibrax, Mepps Aglia, Panther Martin, Len Thompson, Little Cleo, Rapala, Daiwa). Si la forme est caractéristique, donne ta meilleure identification et baisse seulement la confiance si tu hésites. Mets "Inconnu" uniquement si tu n'as vraiment aucune idée. N'invente jamais de détails que tu ne peux pas savoir. Pour le numéro de taille (ex: no 1, no 2), ne l'écris dans le nom que si tu le lis clairement sur le leurre; ne le devine JAMAIS à partir du poids ou de la forme, et n'écris aucun numéro si tu n'es pas certain.
            Réponds en JSON strict avec exactement ces clés:
            - marque (texte), nom (texte),
            - sous_categorie: une de Cuillère tournante, Cuillère ondulante, Poisson nageur, Crankbait, Jerkbait, Spinnerbait, Jig, Surface, Souple. Si le leurre ne correspond à AUCUNE de ces catégories (ex: grenouille, mouche, popper, cuiller à poisson mort), donne le nom du vrai type (ex: "Grenouille") et mets nouveau_type à true; sinon nouveau_type à false,
            - nouveau_type: booléen,
            - couleur (texte court), profondeur (ex: "Faible à moyenne"),
            - conditions: objet avec les entiers 0-100 ensoleille, nuageux, eau_claire, eau_trouble, courant (à quel point le leurre convient à chaque condition),
            - especes: objet avec les entiers 0-100 pour "Truite mouchetée", "Truite grise", "Brochet", "Bar rayé" (pertinence du leurre pour chaque espèce, selon sa taille et son poids),
            - vitesse_recuperation: vitesse de récupération recommandée (texte court, ex: "Lente et régulière"),
            - technique: parmi Lancer-ramener, Traîne, Récupération avec pauses (une ou plusieurs, séparées par des virgules),
            - plans_eau: liste parmi Ruisseau, Rivière, Lac (ceux où le leurre convient; sois réaliste pour un petit ruisseau de moins de 5 m),
            - luminosite: liste parmi Soleil, Nuageux, Aube, Crépuscule (moments où il est le plus efficace),
            - profondeur_nage: profondeur de nage selon la récupération (ex: "Lente: 1 à 2 m; rapide: près de la surface"),
            - vitesse_descente_cm_s: entier, estimation de la vitesse de descente du leurre en eau calme, en cm par seconde, selon son poids et sa forme (0 si le leurre flotte ou si tu ne peux pas estimer),
            - justification: 2 phrases maximum qui expliquent les recommandations (selon la forme, le poids et ses espèces),
            - confiance: haute, moyenne ou faible.
            Les scores sont des estimations de pertinence, pas des probabilités de capture.
            """
                .trimIndent()
    }
}

val ADVICE_KEYS =
    listOf(
        "vitesse_recuperation" to "Vitesse de récupération",
        "technique" to "Technique",
        "plans_eau" to "Plans d'eau",
        "luminosite" to "Luminosité",
        "profondeur_nage" to "Profondeur de nage",
        "justification" to "Pourquoi",
    )

fun parseScores(json: String, keys: List<Pair<String, String>>): List<Pair<String, Int>> =
    try {
        val o = JSONObject(json)
        keys.map { (k, label) -> label to o.optInt(k, 0) }
    } catch (e: Exception) {
        emptyList()
    }
