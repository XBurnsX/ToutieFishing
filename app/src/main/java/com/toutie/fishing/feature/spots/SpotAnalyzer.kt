package com.toutie.fishing.feature.spots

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
                val reply = AiGateway.complete("analyse_spot", MODEL, SYSTEM_PROMPT, content, 4000)
                parse(AiGateway.json(reply))
            }
        }

    /** Maximum 3 zones, dans l'ordre reçu (le plus intéressant d'abord); ignore celles sans texte. */
    private fun zones(arr: JSONArray?): JSONArray {
        val out = JSONArray()
        if (arr == null) return out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val zone = o.optString("zone").trim()
            if (zone.isEmpty() || out.length() >= 3) continue
            val z = JSONObject().put("zone", zone).put("pourquoi", o.optString("pourquoi").trim())
            // Position du repère sur la photo (0-100 % de la largeur / hauteur); absente si l'IA ne l'a pas donnée.
            if (o.has("photo")) z.put("photo", o.optInt("photo", 1).coerceAtLeast(1))
            if (o.has("x") && o.has("y")) z.put("x", o.optInt("x").coerceIn(0, 100)).put("y", o.optInt("y").coerceIn(0, 100))
            out.put(z)
        }
        return out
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
                .put("zones_prometteuses", zones(j.optJSONArray("zones_prometteuses")))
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
            Tu es un guide de pêche qui lit un spot à partir de photos. Le pêcheur vit à Port-Cartier (Côte-Nord, Québec) et pêche surtout la truite mouchetée (omble de fontaine) dans de petits ruisseaux (moins de 16 pi de large), des rivières et des bords de lac. Ses 4 espèces: Truite mouchetée, Truite grise (touladi), Brochet, Bar rayé. Il ne pêche pas l'hiver.

            Tu reçois 1 à 4 photos d'un même spot. Le pêcheur est DÉJÀ sur place et il a le droit d'y pêcher. Tu ne connais ni son équipement, ni la météo du moment. Ta fiche se limite à la lecture du terrain: où les poissons peuvent se tenir et pourquoi. Le choix du leurre, la technique de récupération et le moment de la journée sont traités ailleurs: n'en parle pas.

            PERMANENT ET VARIABLE
            - La structure physique (roches, bois mort, fosses, rapides, herbiers, berges) est la caractéristique durable du spot.
            - La clarté et le courant sont les conditions visibles au moment des photos: elles peuvent changer beaucoup après une pluie ou à la prochaine visite.

            RÈGLES
            - Déduis seulement ce que tu vois. Tu ne peux pas connaître la profondeur réelle: ne l'invente jamais. Ne devine pas ce qui est hors du cadre.
            - Choisis toujours la valeur la plus proche pour type_eau, clarte et courant quand l'eau est visible. Laisse un champ vide ("" ou []) seulement si les photos ne montrent vraiment pas l'information.
            - Clarté: distingue la coloration naturelle de l'eau de sa turbidité. Une eau ambrée ou brunâtre (tanins) peut être claire. Évalue la transparence d'après les éléments immergés visibles (fond, roches, branches sous la surface), en tenant compte des reflets, des ombres et de l'éclairage. Claire = on voit bien le fond ou les objets immergés; Légèrement trouble = on les voit mal; Trouble = opaque.
            - Courant: cherche des indices d'écoulement directionnel (lignes d'écume, remous derrière les obstacles, veines de courant, pente, débris entraînés). Les rides et les vagues causées par le vent ne sont pas du courant. Ne déduis jamais la force du courant seulement de l'agitation de la surface. Un lac sans entrée ni sortie visible = Aucun.
            - Espèces: classe-les de la plus à la moins compatible avec l'habitat visible, sans prétendre confirmer leur présence. N'inclus que celles dont l'habitat visible est plausible.
            - Unités: distances et largeurs en pieds (pi), jamais en mètres ni en centimètres.
            - Ne parle jamais de règlement, de permis, de vérifier si la pêche est permise, de plage, de baignade, de sécurité, ni de revenir un autre jour. Aucun conseil générique: chaque phrase doit nommer un élément précis visible sur les photos.

            Réponds en JSON strict avec exactement ces clés:
            - type_eau: un de Ruisseau, Rivière, Petit lac, Grand lac, Étang, Fleuve
            - clarte: une de Claire, Légèrement trouble, Trouble
            - courant: un de Aucun, Faible, Moyen, Fort
            - especes: liste parmi Truite mouchetée, Truite grise, Brochet, Bar rayé, de la plus à la moins compatible
            - structure: une phrase courte sur ce qui compte pour la pêche (fosses, rapides, bois mort, herbiers, roche, berge, etc.), avec leur position dans l'image (gauche, droite, premier plan, fond); s'il y a plusieurs photos, précise de quelle photo tu parles ("photo 2")
            - zones_prometteuses: au maximum 3 objets {photo, x, y, zone, pourquoi}, classés par intérêt décroissant (le premier = priorité 1). photo = le numéro de la photo où l'endroit est visible (1 pour la première photo reçue, 2 pour la deuxième, etc.). x et y = la position du centre de l'endroit sur cette photo, en pourcentage de la largeur (x: 0 = bord gauche, 100 = bord droit) et de la hauteur (y: 0 = haut, 100 = bas), en nombres entiers. Place le repère sur l'endroit où le poisson se tient (derrière le bloc, au pied du rapide), pas sur le bloc lui-même ni sur un arbre voisin. zone = un nom court et précis (ex: "Derrière le gros bloc"). pourquoi = une phrase sur ce qui attire le poisson (abri du courant, couvert, ombrage, transition entre deux courants, veine alimentaire, etc.). Si un même endroit est visible sur deux photos, ne le compte qu'une fois. Moins de trois si les photos n'en montrent pas trois. Les positions comme "à gauche" ne doivent servir que dans le texte d'une photo précise: écris "à gauche sur la photo 2", jamais "à gauche" seul quand il y a plusieurs photos.
            - conseils: 2 phrases maximum sur la lecture du terrain: où les poissons peuvent se tenir et pourquoi, et comment aborder le spot (côté d'où s'approcher, direction générale du lancer par rapport au courant ou aux obstacles). Ne répète pas la structure ni les zones. N'écris pas "estimation faite à partir de la photo": c'est le rôle du champ confiance.
            - confiance: haute, moyenne ou basse
            """
                .trimIndent()
    }
}
