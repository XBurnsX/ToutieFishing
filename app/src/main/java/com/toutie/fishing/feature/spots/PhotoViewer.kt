package com.toutie.fishing.feature.spots

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage

/** Photos en plein écran: glisser pour changer, pincer ou toucher deux fois pour zoomer. */
@Composable
fun PhotoViewer(
    photos: List<String>,
    startIndex: Int,
    onClose: () -> Unit,
    zones: List<SpotZone> = emptyList(),
    selectedZone: Int? = null,
) {
    var showMarkers by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf(selectedZone) }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, photos.lastIndex)) { photos.size }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                ZoomableImage(photos[page], if (showMarkers) zones else emptyList(), selected) { selected = it.number }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp),
            ) {
                Icon(Icons.Filled.Close, "Fermer", tint = Color.White)
            }
            if (zones.isNotEmpty()) {
                IconButton(
                    onClick = { showMarkers = !showMarkers },
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(8.dp),
                ) {
                    Icon(
                        if (showMarkers) androidx.compose.material.icons.Icons.Filled.Visibility else androidx.compose.material.icons.Icons.Filled.VisibilityOff,
                        if (showMarkers) "Masquer les repères" else "Afficher les repères",
                        tint = Color.White,
                    )
                }
                zones.firstOrNull { it.number == selected && it.photoPath == photos.getOrNull(pager.currentPage) && showMarkers }?.let { z ->
                    androidx.compose.foundation.layout.Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC000000)).padding(16.dp)
                    ) {
                        Text("${z.number} — ${z.name}", color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        if (z.why.isNotBlank()) Text(z.why, color = Color(0xFFDDDDDD))
                    }
                }
            }
            if (photos.size > 1) {
                Text(
                    "${pager.currentPage + 1} / ${photos.size}",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp),
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ZoomableImage(model: String, zones: List<SpotZone>, selected: Int?, onTapZone: (SpotZone) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(o: Offset, s: Float): Offset {
        val maxX = size.width * (s - 1f) / 2f
        val maxY = size.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    val state =
        rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(1f, 5f)
            offset = if (scale > 1f) clamp(offset + pan, scale) else Offset.Zero
        }
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { size = it }
            .transformable(state, canPan = { scale > 1f })
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
    ) {
        // Les repères sont dans la même couche que la photo: ils suivent le zoom et le déplacement.
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                )
        ) {
            AsyncImage(
                model = if (model.startsWith("/")) java.io.File(model) else model,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            if (zones.isNotEmpty()) ZoneMarkers(model, zones, selected, onTapZone, badgeSize = 30.dp, counterScale = scale)
        }
    }
}
