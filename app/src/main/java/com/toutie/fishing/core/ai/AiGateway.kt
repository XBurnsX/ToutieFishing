package com.toutie.fishing.core.ai

import android.content.Context
import android.util.Base64
import com.toutie.fishing.BuildConfig
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Point d'appel unique de toutes les IA de l'appli.
 *
 * - Le fournisseur et le modèle peuvent être changés SANS recompiler, avec le fichier `files/ai-config.json`:
 *   {"provider":"openai|openrouter","model":"...","features":{"plan_session":{"provider":"openrouter","model":"vendeur/modele"}}}
 * - Chaque appel (demande complète, photos envoyées, réponse brute, durée, erreur) est ajouté à `files/ai-logs/ai-log.jsonl`
 *   (versions debug seulement), pour comparer les IA après coup.
 */
object AiGateway {
    private var root: File? = null
    private val client =
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(180, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()

    fun init(context: Context) {
        root = context.filesDir
    }

    /** Étiquette libre (scénario de test) lue dans ai-config.json, recopiée dans chaque ligne du journal. */
    @Volatile var etiquetteOverride: String? = null

    private fun etiquette(): String = etiquetteOverride ?: runCatching { JSONObject(File(root, "ai-config.json").readText()).optString("etiquette") }.getOrNull().orEmpty()

    data class Cfg(val provider: String, val model: String)

    private fun cfgFile(): JSONObject? = runCatching { JSONObject(File(root, "ai-config.json").readText()) }.getOrNull()

    /** Somme des coûts réels (OpenRouter) déjà écrits dans le journal. */
    private fun spentUsd(): Double = runCatching {
        var total = 0.0
        File(File(root, "ai-logs"), "ai-log.jsonl").takeIf { it.exists() }?.forEachLine { l ->
            val c = Regex("\"cost\":([0-9.eE-]+)").find(l)?.groupValues?.get(1)?.toDoubleOrNull()
            if (c != null) total += c
        }
        total
    }.getOrDefault(0.0)

    /**
     * IA par défaut de TOUTES les fonctions: Claude Opus 5.6 via OpenRouter (une seule clé).
     * Choisie après le comparatif de 5 IA (mêmes épreuves, notation à l'aveugle par 3 juges): voir tests-ia/.
     * Le fichier ai-config.json peut toujours la remplacer, globalement ou par fonction.
     */
    const val DEFAULT_PROVIDER = "openrouter"
    const val DEFAULT_MODEL = "anthropic/claude-opus-5.6"

    @Suppress("UNUSED_PARAMETER")
    fun config(feature: String, defaultModel: String): Cfg {
        val j = runCatching { JSONObject(File(root, "ai-config.json").readText()) }.getOrNull()
        val f = j?.optJSONObject("features")?.optJSONObject(feature)
        val provider = f?.optString("provider").orEmpty().ifBlank { j?.optString("provider").orEmpty() }.ifBlank { DEFAULT_PROVIDER }
        val model = f?.optString("model").orEmpty().ifBlank { j?.optString("model").orEmpty() }.ifBlank { DEFAULT_MODEL }
        return Cfg(provider, model)
    }

    /** Envoie la demande, journalise, et renvoie le texte brut de la réponse du modèle. Lève une erreur lisible en cas d'échec. */
    fun complete(feature: String, defaultModel: String, system: String, user: Any, maxTokens: Int): String {
        val cfg = config(feature, defaultModel)
        val openrouter = cfg.provider == "openrouter"
        val key = if (openrouter) BuildConfig.OPENROUTEUR_API else BuildConfig.OPENAI_API
        val name = if (openrouter) "OpenRouter" else "OpenAI"
        val started = System.currentTimeMillis()
        val id = started.toString()
        var code = 0
        var reply: String? = null
        var failure: String? = null
        var usage: JSONObject? = null
        return try {
            cfgFile()?.optDouble("plafond_usd", 0.0)?.takeIf { it > 0 }?.let { cap ->
                if (spentUsd() >= cap) error("PLAFOND: coût cumulé $" + "%.2f".format(spentUsd()) + " atteint (limite $" + cap + ")")
            }
            if (key.isBlank()) error("Clé $name absente de local.properties")
            fun body(jsonMode: Boolean): JSONObject {
                val b =
                    JSONObject()
                        .put("model", cfg.model)
                        .put(if (openrouter) "max_tokens" else "max_completion_tokens", maxTokens)
                        .put(
                            "messages",
                            JSONArray()
                                .put(JSONObject().put("role", "system").put("content", system))
                                .put(JSONObject().put("role", "user").put("content", user)),
                        )
                if (openrouter) b.put("usage", JSONObject().put("include", true))
                if (jsonMode) b.put("response_format", JSONObject().put("type", "json_object"))
                return b
            }
            fun send(jsonMode: Boolean): Pair<Int, String> {
                val request =
                    Request.Builder()
                        .url(if (openrouter) "https://openrouter.ai/api/v1/chat/completions" else "https://api.openai.com/v1/chat/completions")
                        .header("Authorization", "Bearer $key")
                        .post(body(jsonMode).toString().toRequestBody("application/json".toMediaType()))
                        .build()
                return client.newCall(request).execute().use { resp -> resp.code to resp.body?.string().orEmpty() }
            }
            var (c, text) = send(true)
            // Certains modèles OpenRouter refusent le mode JSON: on réessaie sans, le texte est nettoyé de toute façon.
            if (openrouter && c == 400 && cfgFile()?.optBoolean("reessai", true) != false) send(false).also { c = it.first; text = it.second }
            code = c
            if (c !in 200..299) {
                val detail = runCatching { JSONObject(text).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
                error(
                    when (c) {
                        401 -> "Clé $name refusée (401)"
                        402, 429 -> "Limite ou crédit $name atteint ($c)"
                        else -> "Erreur $name ($c)" + if (detail.isNotBlank()) ": " + detail.take(160) else ""
                    }
                )
            }
            usage = runCatching { JSONObject(text).optJSONObject("usage") }.getOrNull()
            val msg = JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            reply = msg.optString("content").ifBlank { error("Réponse vide de ${cfg.model}") }
            reply ?: error("Réponse vide")
        } catch (e: Throwable) {
            failure = e.message ?: e.javaClass.simpleName
            throw e
        } finally {
            if (BuildConfig.DEBUG) log(id, feature, cfg, system, user, reply, failure, code, System.currentTimeMillis() - started, usage)
        }
    }

    /** Extrait le JSON d'une réponse, même si le modèle l'a entouré de ```json ou de texte. */
    fun json(reply: String): JSONObject {
        val s = reply.trim()
        val a = s.indexOf('{')
        val b = s.lastIndexOf('}')
        if (a < 0 || b <= a) error("La réponse de l'IA n'est pas du JSON")
        return JSONObject(s.substring(a, b + 1))
    }

    private fun log(id: String, feature: String, cfg: Cfg, system: String, user: Any, reply: String?, failure: String?, code: Int, ms: Long, usage: JSONObject?) {
        runCatching {
            val dir = File(root, "ai-logs").also { it.mkdirs() }
            val images = mutableListOf<String>()
            // Les photos envoyées sont gardées en fichiers; le texte du journal les remplace par leur nom.
            val shown: Any =
                if (user is JSONArray) {
                    val copy = JSONArray()
                    for (i in 0 until user.length()) {
                        val part = user.optJSONObject(i)
                        if (part?.optString("type") == "image_url") {
                            val url = part.optJSONObject("image_url")?.optString("url").orEmpty()
                            val b64 = url.substringAfter("base64,", "")
                            if (b64.isNotEmpty()) {
                                val name = "img/$id-${images.size + 1}.jpg"
                                File(dir, name).also { it.parentFile?.mkdirs() }.writeBytes(Base64.decode(b64, Base64.DEFAULT))
                                images += name
                                copy.put(JSONObject().put("type", "image").put("fichier", name))
                                continue
                            }
                        }
                        copy.put(part)
                    }
                    copy
                } else user.toString()
            val line =
                JSONObject().put("id", id).put("heure", java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date()))
                    .put("fonction", feature).put("fournisseur", cfg.provider).put("modele", cfg.model).put("duree_ms", ms).put("http", code)
                    .put("ok", failure == null).put("erreur", failure ?: JSONObject.NULL).put("systeme", system).put("demande", shown)
                    .put("photos", JSONArray(images)).put("usage", usage ?: JSONObject.NULL).put("etiquette", etiquette()).put("reponse", reply ?: JSONObject.NULL)
            File(dir, "ai-log.jsonl").appendText(line.toString() + "\n")
        }
    }
}
