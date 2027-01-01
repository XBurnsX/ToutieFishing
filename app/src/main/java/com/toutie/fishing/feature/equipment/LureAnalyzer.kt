package com.toutie.fishing.feature.equipment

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
                val reply = AiGateway.complete("identification_leurre", MODEL, SYSTEM_PROMPT, content, 4000)
                parse(AiGateway.json(reply))
            }
        }

    internal fun parse(j: JSONObject): LureAnalysis {
        fun clean(s: String) = s.trim().let { if (it.equals("inconnu", true)) "" else it }
        val cond = JSONObject()
        val c = j.optJSONObject("conditions") ?: JSONObject()
        CONDITION_KEYS.forEach { (k, _) -> if (c.has(k)) cond.put(k, c.optInt(k, 0).coerceIn(0, 100)) }
        // Ancienne clé « courant » gardée pour le classement des leurres (SessionRanker): courant moyen.
        if (!cond.has("courant") && cond.has("courant_moyen")) cond.put("courant", cond.getInt("courant_moyen"))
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
        fun list(k: String): JSONArray {
            val v = j.opt(k)
            val out = JSONArray()
            if (v is JSONArray) for (i in 0 until v.length()) v.optString(i).trim().takeIf { it.isNotBlank() }?.let { out.put(it) }
            else if (v != null && v.toString().isNotBlank() && !v.toString().equals("null", true)) out.put(v.toString().trim())
            return out
        }
        val advice = JSONObject()
        ADVICE_KEYS.forEach { (k, _) -> advice.put(k, txt(k)) }
        // Fiche technique durable: champs texte (« Inconnu » gardé tel quel pour que le coffre sache qu'on ne sait pas).
        FICHE_TEXT_KEYS.forEach { k -> advice.put(k, txt(k)) }
        FICHE_LIST_KEYS.forEach { k -> advice.put(k, list(k)) }
        // Ancienne clé « technique » gardée pour le classement et les suggestions: technique principale.
        if (advice.optString("technique").isBlank()) advice.put("technique", txt("technique_principale"))
        j.optJSONObject("descente_pi_par_s")?.let { d ->
            advice.put(
                "descente_pi_par_s",
                JSONObject()
                    .put("min", d.optDouble("min", 0.0))
                    .put("max", d.optDouble("max", 0.0))
                    .put("approximative", d.optBoolean("approximative", true)),
            )
        }
        j.optJSONObject("montage")?.let { advice.put("montage", it) }
        // Ancienne descente en cm/s: seulement si l'IA la donne encore (pas de « 0 » qui mélange flotte et inconnu).
        if (j.optInt("vitesse_descente_cm_s", 0) > 0) advice.put("descente_cm_s", j.optInt("vitesse_descente_cm_s", 0).coerceIn(0, 200))
        return LureAnalysis(
            brand = clean(j.optString("marque")),
            name = clean(j.optString("nom")),
            subcategory = j.optString("sous_categorie").trim(),
            isNewType = j.optBoolean("nouveau_type", false),
            color = clean(j.optString("couleur")),
            depth = clean(j.optString("profondeur")).ifBlank { clean(j.optString("couche_eau")) },
            conditionsJson = cond.toString(),
            speciesJson = spec.toString(),
            adviceJson = advice.toString(),
            confidence = j.optString("confiance_identite").trim().ifBlank { j.optString("confiance").trim() },
        )
    }

    private companion object {
        const val MODEL = "gpt-6.2-sol"

        val SYSTEM_PROMPT =
            """
            Tu es un expert en pêche sportive au Québec. Le pêcheur vit à Port-Cartier (Côte-Nord) et pêche surtout la truite mouchetée (omble de fontaine) dans de petits ruisseaux (moins de 5 m de large), des rivières et des bords de lac. Ses 4 espèces: Truite mouchetée, Truite grise (touladi), Brochet, Bar rayé. Il ne pêche pas l'hiver.

            Tu reçois la photo d'un leurre, avec son poids et/ou sa longueur (les leurres souples se décrivent par la longueur). Ta réponse devient la fiche technique durable de ce leurre: elle sera réutilisée pendant des années pour choisir des leurres. Ne donne PAS de stratégie personnalisée (spot, météo, matériel): ce sera fait plus tard.

            IDENTIFICATION
            - Croise tous les indices: forme, matière, couleur, composantes (hameçons, palette, bavette, hélice), inscriptions visibles, poids ou longueur. Le poids est un indice, jamais une preuve: tiens compte des conversions et arrondis entre onces et grammes (1/16 oz = 1,77 g, 1/8 oz = 3,54 g, 1/4 oz = 7,09 g).
            - Identifie par la forme même sans texte visible, comme le ferait un pêcheur d'expérience.
            - "nom" = le modèle seulement: sans la marque, sans parenthèses, sans description, sans "style", sans "probable". Le numéro de taille (no 2, no 3) seulement s'il est lisible sur le leurre; ne le devine jamais.
            - Si tu reconnais la marque mais pas le modèle exact, ne choisis pas un modèle précis au hasard: écris la famille que tu reconnais (ou "Inconnu") et mets confiance_identite à "faible". Mets "Inconnu" partout seulement si tu n'as vraiment aucune idée.
            - Une caractéristique impossible à déterminer reste "Inconnu" ou null. N'invente rien: un leurre qui ressemble à un modèle à billes sonores n'en contient pas forcément.

            UNITÉS (partout, y compris dans les textes): longueurs en pouces (po), profondeurs et distances en pieds (pi), poids des leurres en grammes (g), poids des poissons en livres (lb). N'écris jamais cm, m ni kg.

            SCORES (entiers 0 à 100, même échelle pour tous les leurres)
            0-19 très inadapté, 20-39 peu adapté, 40-59 acceptable, 60-79 bien adapté, 80-94 excellent, 95-100 exceptionnel.
            Ce sont des estimations de pertinence, pas des probabilités de capture.

            COHÉRENCE: avant de répondre, vérifie que la fiche ne se contredit pas.
            - Un leurre flottant ou suspendu n'a pas de vitesse de descente (null). Un leurre souple non monté non plus (null): sa descente dépend du montage.
            - Un leurre suspendu ne remonte pas vite à l'arrêt.
            - Une cuillère tournante a besoin d'une vitesse minimale pour faire tourner sa palette.
            - La profondeur de nage d'un leurre souple non monté dépend du montage: dis-le.

            Réponds en JSON strict avec exactement ces clés:
            - marque, nom,
            - sous_categorie: une de Cuillère tournante, Cuillère ondulante, Poisson nageur, Crankbait, Jerkbait, Spinnerbait, Jig, Surface, Souple. Si le leurre ne correspond à AUCUNE de ces catégories (ex: grenouille, mouche, popper, cuiller à poisson mort), donne le nom du vrai type (ex: "Grenouille") et mets nouveau_type à true; sinon nouveau_type à false,
            - nouveau_type (booléen), couleur (texte court),
            - flottabilite: Flottant, Suspendu, Coulant, Souple non monté ou Inconnu,
            - descente_pi_par_s: si flottabilite = Coulant, TOUJOURS une fourchette approximative {"min": x, "max": y, "approximative": true/false} en pieds par seconde en eau calme, fondée sur la famille du leurre, son poids, sa forme et sa résistance à l'eau (approximative = true si c'est une estimation; une estimation doit rester identifiable comme telle). Sinon (flottant, suspendu, souple non monté, inconnu): null,
            - profondeur_nage: texte court, en pieds (jamais en mètres), qui dépend de la récupération (pas de valeur par défaut: certains leurres plongent plus avec une récupération plus rapide),
            - couche_eau: où il travaille: Surface, Subsurface, Mi-eau, Près du fond, Variable ou Inconnu (ne le confonds pas avec la technique de récupération),
            - action: liste parmi Rotation, Oscillation, Vibration, Nage serrée, Nage erratique, Éclaboussement de surface, Dérive passive, Inconnu,
            - comportement_a_l_arret: Remonte, Reste en suspension, Descend ou Inconnu,
            - vibrations: Faibles, Moyennes, Fortes ou Inconnu,
            - reflets: Faibles, Modérés, Importants ou Inconnu,
            - bruit: Silencieux, Billes internes, Bruit mécanique, Claquement de surface ou Inconnu,
            - risque_accrochage: Faible, Moyen, Élevé ou Inconnu,
            - conditions: objet de scores: ensoleille, nuageux, eau_claire, eau_legerement_trouble, eau_trouble, eau_calme, courant_faible, courant_moyen, courant_fort,
            - especes: scores pour "Truite mouchetée", "Truite grise", "Brochet", "Bar rayé" (selon la taille et le poids),
            - structures: liste parmi Fond rocheux, Fond sablonneux, Fond vaseux, Végétation, Bois submergé, Fosse, Rapides, Bordure, Eau libre, Remous (où il fonctionne le mieux),
            - technique_principale: une parmi Lancer-ramener linéaire, Twitching, Jerking, Stop and go, Levées et descentes, Jigging vertical, Dérive naturelle, Dents de scie, Walking the dog, Récupération en surface, Traîne,
            - techniques_alternatives: liste compatible (mêmes choix),
            - vitesse_recuperation: texte court,
            - plans_eau: liste parmi Ruisseau, Rivière, Lac (réaliste pour un ruisseau de moins de 5 m),
            - luminosite: liste parmi Soleil, Nuageux, Aube, Crépuscule,
            - montage: pour les leurres "Souple" seulement (sinon null): {"montage_supplementaire": booléen, "hamecon_type": texte, "hamecon_taille": texte, "lestage": texte, "animations": [texte]},
            - eviter_quand: 1 à 2 phrases: dans quelles conditions éviter ce leurre et pourquoi,
            - justification: 2 phrases maximum,
            - confiance_identite: haute, moyenne ou faible (marque et modèle),
            - confiance_caracteristiques: haute, moyenne ou faible (type et caractéristiques techniques).
            """
                .trimIndent()
    }
}

/** Champs texte de la fiche technique durable (clé JSON -> libellé affiché). */
val FICHE_TEXT_KEYS =
    listOf("flottabilite", "couche_eau", "comportement_a_l_arret", "vibrations", "reflets", "bruit", "risque_accrochage", "technique_principale", "eviter_quand", "confiance_identite", "confiance_caracteristiques")

/** Champs liste de la fiche technique durable. */
val FICHE_LIST_KEYS = listOf("action", "structures", "techniques_alternatives")

/** Fiche technique durable affichée en plus de l'utilisation recommandée. */
val FICHE_DISPLAY_KEYS =
    listOf(
        "technique_principale" to "Technique",
        "flottabilite" to "Flottabilité",
        "couche_eau" to "Couche d'eau",
        "action" to "Action",
        "comportement_a_l_arret" to "À l'arrêt",
        "vibrations" to "Vibrations",
        "reflets" to "Reflets",
        "bruit" to "Bruit",
        "risque_accrochage" to "Risque d'accrochage",
        "structures" to "Structures",
        "techniques_alternatives" to "Techniques alternatives",
        "eviter_quand" to "À éviter quand",
        "confiance_identite" to "Confiance (identité)",
        "confiance_caracteristiques" to "Confiance (caractéristiques)",
    )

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
        keys.filter { (k, _) -> o.has(k) }.map { (k, label) -> label to o.optInt(k, 0) }
    } catch (e: Exception) {
        emptyList()
    }
