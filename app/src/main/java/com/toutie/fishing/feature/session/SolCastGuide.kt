package com.toutie.fishing.feature.session

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.toutie.fishing.core.local.db.EquipmentEntity
import com.toutie.fishing.core.local.db.SpotEntity
import com.toutie.fishing.feature.spots.CLARITY_LEVELS
import com.toutie.fishing.feature.spots.CURRENT_LEVELS
import com.toutie.fishing.feature.spots.SpotZone
import com.toutie.fishing.feature.spots.ZoneMarkers
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import java.io.File

private val Soft = Color(0xFFBCBCC3)

/** Contexte du conseil de lancer: tout vient de la fiche du spot, de la météo et des choix de la session. */
data class GuideCtx(
    val spotName: String,
    val species: List<String>,
    val creek: Boolean,
    /** 0 = non précisé, 1 = aucun, 2 = faible, 3 = moyen, 4 = fort. */
    val current: Int,
    /** 0 = non précisée, 1 = claire, 2 = légèrement trouble, 3 = trouble. */
    val clarity: Int,
    val sunny: Boolean,
)

fun guideCtx(spot: SpotEntity?, species: Collection<String>, current: String?, clarity: String?, sky: String): GuideCtx =
    GuideCtx(
        spotName = spot?.name ?: "Sans spot",
        species = species.toList(),
        creek = spot?.waterType == "Ruisseau" || spot?.waterType == "Rivière",
        current = CURRENT_LEVELS.indexOf(current).let { if (it < 0) 0 else it + 1 },
        clarity = CLARITY_LEVELS.indexOf(clarity).let { if (it < 0) 0 else it + 1 },
        sunny = sky == "Ensoleillé",
    )

/** La zone prometteuse du spot que le plan désigne (photo + repère), ou null. */
fun zoneFor(spot: SpotEntity?, plan: SolLurePlan?): SpotZone? {
    val id = plan?.zoneId ?: return null
    return spot?.let { com.toutie.fishing.feature.spots.parseSpotZones(it.analysis).firstOrNull { z -> z.number == id } }
}

private data class Step(val title: String, val text: String)

private fun Boolean.pick(a: String, b: String) = if (this) a else b

/** Conseil de Sol par règles (courant, clarté, ciel, type de leurre). Délais indicatifs, profondeur non mesurée. */
@Composable
fun SolCastGuide(lure: EquipmentEntity, ranked: RankedLure?, ctx: GuideCtx, modifier: Modifier = Modifier, compact: Boolean = false, gpt: SolLurePlan? = null, lureName: (Long) -> String? = { null }, zone: SpotZone? = null) {
    val slow = ranked?.speed.orEmpty().contains("lent", ignoreCase = true)
    val flow = ctx.current >= 2
    val fast = ctx.current >= 3
    val clear = ctx.clarity == 1
    val muddy = ctx.clarity >= 2
    val pike = ctx.species.firstOrNull() == "Brochet"
    val target =
        if (ctx.creek) {
            if (fast) "Vise le calme derrière une roche." else if (ctx.sunny) "Vise la berge ombragée." else "Vise la limite du remous, à côté des roches."
        } else {
            if (pike) "Vise le bord des herbiers, si tu en vois." else if (ctx.sunny) "Vise d’abord une zone ombragée." else "Commence par la bordure accessible."
        }
    val direction =
        if (flow) fast.pick("Lance de trois quarts vers l’amont.", "Lance légèrement vers l’amont.")
        else ctx.creek.pick("Lance parallèle à la rive.", "Lance en éventail depuis la rive.")
    val descend = !ctx.creek && ctx.current == 1 && !slow
    val method = if (fast) "Dérive contrôlée" else if (slow) "Linéaire lent" else if (muddy) "Linéaire avec accélérations" else "Linéaire régulier"
    val action =
        if (fast) "Garde le fil tendu en accompagnant la dérive. Mouline juste assez pour sentir la palette tourner."
        else if (slow) "Ramène tout droit et lentement. Si tu ne sens plus la vibration, accélère un peu."
        else if (muddy) "Fais 4 tours réguliers, accélère sur 1 tour puis reviens au rythme initial."
        else "Donne une courte traction pour lancer la palette, puis mouline à vitesse constante."
    val alt = if (ctx.creek) "Décale ton lancer de l’autre côté du remous. " else if (flow) "Essaie la limite du courant. " else "Décale ton lancer de quelques mètres. "
    val tip = if (fast) "Reprends le mou plus vite si le courant te ramène le leurre." else if (slow) "Ajoute une brève accélération tous les 4 tours." else "Ralentis sans perdre la vibration de la palette."
    val steps =
        listOf(
            Step("Où lancer", "$direction $target"),
            Step(
                if (descend) "À l’impact · 1 s si dégagé" else "À l’impact · 0 s",
                if (descend) "Si tu vois que le fond est libre, compte « un » sous tension. Sinon, mouline tout de suite."
                else if (ctx.creek) "Mouline dès que le leurre touche l’eau pour éviter les roches."
                else "Reprends le mou tout de suite. La profondeur est inconnue.",
            ),
            Step("Comment ramener", action),
        )
    val why =
        (if (clear) "Eau claire · Approche discrète et premier passage à distance."
        else if (muddy) "Eau trouble · Passe près de la zone visée en maintenant la vibration."
        else "Clarté inconnue · Commence par un passage régulier.") + " " +
            (if (ctx.sunny) "Au soleil, teste les zones ombragées." else "Sous le ciel couvert, explore aussi les bordures exposées.") + " " +
            (if (slow) "La palette peut tourner lentement." else "Fais démarrer la palette avant de ralentir.")

    val g = gpt
    val methodShown = g?.technique?.takeIf { it.isNotBlank() } ?: method
    val stepsShown =
        if (g == null) steps
        else
            listOf(
                Step("Où lancer", g.where),
                Step("À l’impact · ${g.sinkSeconds} s", g.sinkDetail),
                Step("Comment ramener", listOf(g.retrieve, g.speed, g.rodPosition.takeIf { it.isNotBlank() }?.let { "Canne : $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" ")),
            ).filter { it.text.isNotBlank() }
    val altShown =
        if (g == null) alt + tip
        else g.ifNoBite + (g.nextLureId?.let { id -> lureName(id)?.let { " Ensuite, essaie le $it." } }.orEmpty())
    val whyShown = if (g != null && g.why.isNotBlank()) g.why else why

    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
                .background(if (compact) Brush.linearGradient(listOf(Color(0xFF232326), Color(0xFF232326))) else Brush.linearGradient(listOf(Color(0xFF2B1517), Color(0xFF18181B), Color(0xFF18181B))))
                .padding(if (compact) 12.dp else 15.dp),
        ) {
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AutoAwesome, null, tint = Color(0xFFFF8079), modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Toutie · " + lureTitle(lure), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF8079))
                }
            }
            val choiceLetter = g?.choice
            if (choiceLetter != null) {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFDC332F)), contentAlignment = Alignment.Center) {
                        Text(choiceLetter, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(g.goal.ifBlank { "Choix $choiceLetter de Toutie" }, fontSize = 13.sp, color = Color(0xFFD4CED0), modifier = Modifier.weight(1f))
                }
            }
            if (choiceLetter == null && g != null && g.goal.isNotBlank()) {
                Text("Ce qui change : " + g.goal, fontSize = 13.sp, color = Color(0xFFD4CED0), modifier = Modifier.padding(top = 6.dp))
            }
            Text(methodShown, fontSize = if (compact) 16.sp else 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
            if (!compact) Text(ctx.spotName + " · " + ctx.species.joinToString(", "), fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 4.dp))
            if (zone != null && File(zone.photoPath).exists()) {
                Text("Zone ${zone.number} · ${zone.name} · touche la photo pour agrandir", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF938C), modifier = Modifier.padding(top = 12.dp))
                var fullscreen by rememberSaveable { mutableStateOf(false) }
                if (fullscreen) com.toutie.fishing.feature.spots.PhotoViewer(listOf(zone.photoPath), 0, { fullscreen = false }, zones = listOf(zone), selectedZone = zone.number)
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(12.dp)).background(Color.Black).clickable { fullscreen = true }) {
                    AsyncImage(File(zone.photoPath), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    ZoneMarkers(zone.photoPath, listOf(zone), selected = zone.number, onTap = {}, badgeSize = 30.dp)
                }
            }
            stepsShown.forEachIndexed { i, s ->
                Row(Modifier.padding(top = if (compact) 9.dp else 13.dp), verticalAlignment = Alignment.Top) {
                    Text("0${i + 1}", color = Color(0xFFFF8C84), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, fontWeight = FontWeight.Bold)
                        Text(s.text, fontSize = 13.sp, color = Color(0xFFD4CED0), modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
            Spacer(Modifier.height(11.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF463334)))
            Text("Après 5 lancers sans touche", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF938C), modifier = Modifier.padding(top = 11.dp))
            Text(altShown, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
        }
        var open by rememberSaveable { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(if (compact) Color.Transparent else Color(0xFF171719)).padding(if (compact) androidx.compose.foundation.layout.PaddingValues(vertical = 5.dp) else androidx.compose.foundation.layout.PaddingValues(14.dp))) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                Text("Pourquoi ce conseil ?", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Icon(if (open) Icons.Filled.KeyboardArrowDown else Icons.Filled.ChevronRight, null, tint = Color(0xFFBBBBBB))
            }
            if (open) {
                Text(whyShown, fontSize = 13.sp, color = Color(0xFFCCCCCC), modifier = Modifier.padding(top = 10.dp))
                ranked?.reasons?.takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(". "), fontSize = 13.sp, color = Color(0xFFCCCCCC), modifier = Modifier.padding(top = 8.dp)) }
                Text(if (g != null) "Plan de Toutie · Délais indicatifs, profondeur non mesurée." else "Règles locales de Toutie · Délais indicatifs, profondeur non mesurée.", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}
