package com.toutie.fishing.feature.home.presentation.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.toutie.fishing.core.local.db.SessionCatchEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SessionCatchItem(c: SessionCatchEntity, modifier: Modifier = Modifier) {
    val date = SimpleDateFormat("d MMM · HH:mm", Locale.CANADA_FRENCH).format(Date(c.at))
    Box(
        Modifier.size(width = 140.dp, height = 140.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .then(modifier)
    ) {
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(
                c.species.ifBlank { "Poisson" },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            c.lengthCm?.let { Text(com.toutie.fishing.core.Units.fmtIn(it), style = MaterialTheme.typography.bodyMedium) }
            Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
    }
}
