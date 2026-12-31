package com.toutie.fishing.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.toutie.fishing.feature.stats.StatGroup
import com.toutie.fishing.feature.stats.StatsPeriod
import com.toutie.fishing.feature.stats.StatsViewModel
import com.toutie.fishing.feature.stats.fmtDuration
import com.toutie.fishing.feature.stats.fmtRate

/** Page à part (Paramètres): est-ce que ce que Sol et l'app suggèrent marche pour toi. Rien à voir avec les statistiques de pêche. */
@Composable
fun SolEfficacyScreen(viewModel: StatsViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { viewModel.setPeriod(StatsPeriod.ALL) }
    val data by viewModel.data.collectAsState()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        val cal = data?.calibration
        Text("Le score de pêche", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(
            "Le score annoncé au départ de chaque sortie, comparé à ce que tu as vraiment pris. Si le score est bon, les prises par heure devraient monter avec lui.",
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            color = muted,
            fontSize = 13.sp,
        )
        if (cal == null || cal.bands.isEmpty()) {
            Text("Pas encore de sortie terminée avec un score noté.", color = muted)
        } else {
            cal.bands.forEach { g ->
                Card(g.copy(name = "${g.name} · ${g.outings} sortie(s)"))
            }
            Text(
                when (cal.rising) {
                    true -> "Pour l'instant, tes prises par heure montent avec le score."
                    false -> "Pour l'instant, tes prises par heure ne suivent pas le score."
                    null -> "Pas encore assez de temps de pêche dans au moins deux tranches pour juger."
                },
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (cal.withoutScore > 0) Text("${cal.withoutScore} sortie(s) terminée(s) sans score noté, ignorées.", fontSize = 12.sp, color = muted)
        }
        Spacer(Modifier.height(28.dp))

        Text("Leurres suggérés", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(
            "Prises par heure quand tu pêches avec un leurre suggéré au départ ou au changement, comparé aux autres leurres. Le leurre de départ choisi d'office compte comme suggéré. Tout l'historique est pris en compte.",
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            color = muted,
            fontSize = 13.sp,
        )
        val s = data?.suggestion
        if (s == null || s.followed.outings + s.other.outings == 0) {
            Text("Pas encore de données: ça se remplit à mesure que tu pêches.", color = muted)
        } else {
            Card(s.followed.copy(name = "Leurre suggéré (${s.followed.outings} usage(s))"))
            Card(s.other.copy(name = "Autre leurre (${s.other.outings} usage(s))"))
            if (s.followed.perHour == null || s.other.perHour == null) {
                Text("Pas encore assez de temps de pêche dans chaque cas pour comparer.", fontSize = 12.sp, color = muted)
            }
        }
    }
}

@Composable
private fun Card(g: StatGroup) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).padding(14.dp)
    ) {
        Text(g.name, fontWeight = FontWeight.Bold)
        Text("${g.catches} prise(s) · ${fmtDuration(g.millis)} · ${fmtRate(g.perHour)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
