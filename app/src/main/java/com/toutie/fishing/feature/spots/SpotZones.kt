package com.toutie.fishing.feature.spots

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File
import kotlin.math.roundToInt
import org.json.JSONObject

/** Une zone prometteuse lue dans la fiche du spot. [photoPath] est le fichier de la photo où elle se trouve. */
data class SpotZone(
    val number: Int,
    val name: String,
    val why: String,
    val photoPath: String,
    val x: Int?,
    val y: Int?,
)

private val MarkerRed = Color(0xFFE53935)

/** Lit les zones gardées dans la fiche (sans rappeler l'IA). Les zones sans photo connue sont ignorées. */
fun parseSpotZones(analysis: String): List<SpotZone> =
    runCatching {
            val arr = JSONObject(analysis).optJSONArray("zones_prometteuses") ?: return emptyList()
            val out = mutableListOf<SpotZone>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val path = o.optString("photo_path")
                val name = o.optString("zone").trim()
                if (path.isBlank() || name.isEmpty()) continue
                out +=
                    SpotZone(
                        number = out.size + 1,
                        name = name,
                        why = o.optString("pourquoi").trim(),
                        photoPath = path,
                        x = if (o.has("x")) o.optInt("x") else null,
                        y = if (o.has("y")) o.optInt("y") else null,
                    )
            }
            out
        }
        .getOrDefault(emptyList())

/**
 * Remet les zones sur les vrais fichiers de photos au moment de sauvegarder:
 * - une zone gardée avec l'adresse temporaire ("photo_uri") prend le chemin du fichier enregistré;
 * - une zone dont la photo a été retirée est supprimée.
 * Chaque zone garde ainsi une référence stable à sa photo, même si l'ordre des photos change.
 */
fun bindZonesToPhotos(analysis: String, uriToPath: Map<String, String>, keptPaths: Set<String>): String {
    if (analysis.isBlank()) return analysis
    return runCatching {
            val root = JSONObject(analysis)
            val arr = root.optJSONArray("zones_prometteuses") ?: return analysis
            val out = org.json.JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val uri = o.optString("photo_uri")
                val path = if (uri.isNotBlank()) uriToPath[uri].orEmpty() else o.optString("photo_path")
                if (path.isBlank() || path !in keptPaths) continue
                o.remove("photo_uri")
                o.put("photo_path", path)
                out.put(o)
            }
            root.put("zones_prometteuses", out)
            root.toString()
        }
        .getOrDefault(analysis)
}

/** Repère rouge numéroté avec un contour blanc. */
@Composable
fun ZoneBadge(number: Int, selected: Boolean, size: androidx.compose.ui.unit.Dp = 28.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (selected) Color(0xFFFFB300) else MarkerRed)
            .border(BorderStroke(if (selected) 3.dp else 2.dp, Color.White), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(number.toString(), color = if (selected) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.5f).sp)
    }
}

/**
 * Repères placés en pourcentage de la photo réelle, même si elle est affichée en "Fit" (bandes vides autour).
 * À poser dans une boîte qui affiche la photo avec ContentScale.Fit sur tout l'espace.
 */
@Composable
fun ZoneMarkers(
    photoPath: String,
    zones: List<SpotZone>,
    selected: Int?,
    onTap: (SpotZone) -> Unit,
    badgeSize: androidx.compose.ui.unit.Dp = 28.dp,
    modifier: Modifier = Modifier,
    ratioOverride: Pair<Float, Float>? = null,
    /** Zoom de la couche parente: le repère garde sa taille à l'écran au lieu de grossir avec la photo. */
    counterScale: Float = 1f,
) {
    val ratio = remember(photoPath, ratioOverride) { ratioOverride ?: imageRatio(photoPath) } ?: return
    BoxWithConstraints(modifier.fillMaxSize()) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val fit = minOf(boxW / ratio.first, boxH / ratio.second)
        val w = ratio.first * fit
        val h = ratio.second * fit
        val left = (boxW - w) / 2f
        val top = (boxH - h) / 2f
        val half = with(LocalDensity.current) { (badgeSize / 2).toPx() }
        zones.filter { it.photoPath == photoPath && it.x != null && it.y != null }.forEach { z ->
            val px = left + w * (z.x!!.coerceIn(0, 100) / 100f) - half
            val py = top + h * (z.y!!.coerceIn(0, 100) / 100f) - half
            ZoneBadge(
                z.number,
                selected == z.number,
                badgeSize,
                Modifier.offset { IntOffset(px.roundToInt(), py.roundToInt()) }
                    .graphicsLayer(scaleX = 1f / counterScale.coerceAtLeast(1f), scaleY = 1f / counterScale.coerceAtLeast(1f))
                    .clickable { onTap(z) },
            )
        }
    }
}

private fun imageRatio(path: String): Pair<Float, Float>? =
    runCatching {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            if (o.outWidth > 0 && o.outHeight > 0) o.outWidth.toFloat() to o.outHeight.toFloat() else null
        }
        .getOrNull()

/**
 * Photos du spot avec leurs zones: glisser pour changer de photo, toucher un repère ou une zone de la liste
 * pour voir l'explication, bouton pour masquer les repères, toucher la photo pour l'agrandir.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SpotPhotosWithZones(photos: List<String>, zones: List<SpotZone>, onExpand: (photoIndex: Int, selectedZone: Int?) -> Unit) {
    var showMarkers by rememberSaveable { mutableStateOf(true) }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val pager = rememberPagerState { photos.size }
    var jumpTo by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(jumpTo) {
        jumpTo?.let {
            pager.animateScrollToPage(it)
            jumpTo = null
        }
    }
    fun select(z: SpotZone) {
        selected = z.number
        photos.indexOf(z.photoPath).takeIf { it >= 0 }?.let { jumpTo = it }
    }

    Column {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(17.dp)).background(Color.Black)) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                Box(Modifier.fillMaxSize().clickable { onExpand(page, selected) }) {
                    AsyncImage(File(photos[page]), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    if (showMarkers) ZoneMarkers(photos[page], zones, selected, ::select)
                }
            }
            if (photos.size > 1) {
                Text(
                    "${pager.currentPage + 1} / ${photos.size}",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Row(Modifier.align(Alignment.BottomEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (zones.isNotEmpty()) {
                    Icon(
                        if (showMarkers) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        if (showMarkers) "Masquer les repères" else "Afficher les repères",
                        tint = Color.White,
                        modifier = Modifier.clip(CircleShape).background(Color(0x99000000)).clickable { showMarkers = !showMarkers }.padding(7.dp).size(22.dp),
                    )
                }
                Icon(
                    Icons.Filled.Fullscreen,
                    "Agrandir",
                    tint = Color.White,
                    modifier = Modifier.clip(CircleShape).background(Color(0x99000000)).clickable { onExpand(pager.currentPage, selected) }.padding(7.dp).size(22.dp),
                )
            }
        }
        if (zones.isNotEmpty()) {
            Spacer(Modifier.size(10.dp))
            zones.forEach { z ->
                val on = selected == z.number
                Row(
                    Modifier.fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) Color(0xFF2A1A1A) else Color(0xFF18181C))
                        .border(1.dp, if (on) Color(0xFF652020) else Color(0xFF26262B), RoundedCornerShape(12.dp))
                        .clickable { if (on) selected = null else select(z) }
                        .padding(11.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    ZoneBadge(z.number, on, 24.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        val photoNo = photos.indexOf(z.photoPath) + 1
                        Text(z.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        if (photos.size > 1 && photoNo > 0) Text("Photo $photoNo", fontSize = 11.sp, color = Color(0xFF9A9AA2))
                        if (z.why.isNotBlank()) Text(z.why, fontSize = 13.sp, color = Color(0xFFD5D5DB), modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
    }
}

/** Juste après l'analyse: note l'adresse de la photo de chaque zone (le numéro donné par l'IA = rang dans la liste envoyée). */
fun stampZonePhotos(analysis: String, uris: List<String>): String =
    runCatching {
            val root = JSONObject(analysis)
            val arr = root.optJSONArray("zones_prometteuses") ?: return analysis
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val idx = (if (o.has("photo")) o.optInt("photo", 1) else 1) - 1
                uris.getOrNull(idx)?.let { o.put("photo_uri", it) }
            }
            root.toString()
        }
        .getOrDefault(analysis)
