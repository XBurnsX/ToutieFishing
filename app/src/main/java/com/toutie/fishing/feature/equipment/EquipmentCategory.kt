package com.toutie.fishing.feature.equipment

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Phishing
import androidx.compose.material.icons.filled.SetMeal
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.ui.graphics.vector.ImageVector

enum class EquipmentCategory(
    val label: String,
    val newTitle: String,
    val icon: ImageVector,
    val subcategories: List<String>,
) {
    LEURRES(
        "Leurres",
        "Nouveau leurre",
        Icons.Filled.SetMeal,
        listOf(
            "Cuillère tournante",
            "Cuillère ondulante",
            "Poisson nageur",
            "Crankbait",
            "Jerkbait",
            "Spinnerbait",
            "Jig",
            "Surface",
            "Souple",
        ),
    ),
    CANNES("Cannes", "Nouvelle canne", Icons.Filled.Phishing, listOf("Spinning", "Casting", "Mouche", "Glace")),
    MOULINETS("Moulinets", "Nouveau moulinet", Icons.Filled.Autorenew, listOf("Spinning", "Baitcasting", "Mouche")),
    FILS("Fils", "Nouveau fil", Icons.Filled.Timeline, listOf("Tressé", "Fluorocarbone", "Monofilament")),
    HAMECONS("Hameçons", "Nouvel hameçon", Icons.Filled.Anchor, listOf("Offset", "Circle", "Triple", "Simple")),
    ACCESSOIRES(
        "Accessoires",
        "Nouvel accessoire",
        Icons.Filled.Handyman,
        listOf("Plombs", "Émerillons", "Agrafes", "Flotteurs"),
    );

    companion object {
        fun fromKey(key: String?): EquipmentCategory = entries.firstOrNull { it.name == key } ?: LEURRES
    }
}

/** Les 4 espèces de l'utilisateur (Côte-Nord). */
val SPECIES = listOf("Truite mouchetée", "Truite grise", "Brochet", "Bar rayé")

/** Conditions notées par l'IA: clé JSON -> libellé affiché. */
val CONDITION_KEYS =
    listOf(
        "ensoleille" to "Ensoleillé",
        "nuageux" to "Nuageux",
        "eau_claire" to "Eau claire",
        "eau_legerement_trouble" to "Eau peu trouble",
        "eau_trouble" to "Eau trouble",
        "eau_calme" to "Eau calme",
        "courant_faible" to "Courant faible",
        "courant_moyen" to "Courant moyen",
        "courant_fort" to "Courant fort",
        "courant" to "Courant",
    )


/** Une caractéristique technique d'un équipement (canne, moulinet…). */
data class SpecField(
    val key: String,
    val label: String,
    val choices: List<String> = emptyList(),
    val numeric: Boolean = false,
    val hint: String = "",
)

val SPEC_FIELDS: Map<EquipmentCategory, List<SpecField>> =
    mapOf(
        EquipmentCategory.CANNES to
            listOf(
                SpecField("puissance", "Puissance", listOf("Ultra léger", "Léger", "Moyen-léger", "Moyen", "Moyen-lourd", "Lourd")),
                SpecField("action", "Action", listOf("Lente", "Modérée", "Modérée rapide", "Rapide", "Extra rapide")),
                SpecField("longueur", "Longueur", hint = "ex. 6'6\""),
                SpecField("pieces", "Pièces", listOf("1", "2", "3 ou plus")),
                SpecField("leurre_min_oz", "Poids de leurre minimum (oz)", hint = "ex. 1/16 ou 0.25"),
                SpecField("leurre_max_oz", "Poids de leurre maximum (oz)", hint = "ex. 3/8 ou 1"),
                SpecField("fil_min_lb", "Fil minimum (lb)", numeric = true),
                SpecField("fil_max_lb", "Fil maximum (lb)", numeric = true),
                SpecField("modele", "Numéro de modèle", hint = "ex. HMGT66L-MFS-3"),
            ),
        EquipmentCategory.MOULINETS to
            listOf(
                SpecField("taille", "Taille / rating", hint = "ex. 1000, 2500, 3000"),
                SpecField("modele", "Numéro de modèle"),
                SpecField("ratio", "Ratio de récupération", hint = "ex. 5.2:1"),
                SpecField("recup_tour", "Récupération par tour", hint = "ex. 29.6 po"),
                SpecField("frein_max_lb", "Frein maximum (lb)", numeric = true),
                SpecField("roulements", "Roulements", hint = "ex. 6BB + 1"),
                SpecField("capacite", "Capacité de fil", hint = "ex. 4/340, 6/220"),
                SpecField("poids", "Poids du moulinet", hint = "ex. 6,3 oz"),
                SpecField("main", "Manivelle", listOf("Gauche", "Droite", "Réversible")),
            ),
        EquipmentCategory.FILS to
            listOf(
                SpecField("resistance_lb", "Résistance (lb)", numeric = true),
                SpecField("diametre_mm", "Diamètre (mm)", numeric = true),
                SpecField("longueur_m", "Longueur sur la bobine (m)", numeric = true),
            ),
        EquipmentCategory.HAMECONS to listOf(SpecField("taille", "Taille", hint = "ex. 6, 4, 2/0")),
    )

/** Lit « 1/16 », « 3/8 », « 0.5 » ou « 1 1/2 » (onces) et rend des grammes. */
fun ozTextToGrams(text: String?): Double? {
    val t = text?.trim()?.replace(',', '.') ?: return null
    if (t.isEmpty()) return null
    var total = 0.0
    for (part in t.split(" ").filter { it.isNotBlank() }) {
        total +=
            if ("/" in part) {
                val (a, b) = part.split("/").let { it.getOrNull(0)?.toDoubleOrNull() to it.getOrNull(1)?.toDoubleOrNull() }
                if (a == null || b == null || b == 0.0) return null else a / b
            } else part.toDoubleOrNull() ?: return null
    }
    // Arrondi au centième, comme les poids des leurres (sinon 1/4 oz = 7,0874 g exclurait un leurre de 7,09 g à tort).
    return Math.round(total * 28.3495 * 100.0) / 100.0
}
