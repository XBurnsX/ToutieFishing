package com.toutie.fishing.feature.spots

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.toutie.fishing.core.local.db.SpotDao
import com.toutie.fishing.core.local.db.SpotEntity
import com.toutie.fishing.feature.equipment.loadScaledBitmap
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Types de plan d'eau proposés quand on crée un spot. */
val WATER_TYPES = listOf("Ruisseau", "Rivière", "Petit lac", "Grand lac", "Étang", "Fleuve")

@HiltViewModel
class SpotViewModel
@Inject
constructor(
    private val dao: SpotDao,
    private val analyzer: SpotAnalyzer,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val spots: StateFlow<List<SpotEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val dir: File
        get() = File(context.filesDir, "spots").apply { mkdirs() }

    suspend fun analyze(photoUris: List<String>): Result<SpotAnalysis> =
        withContext(Dispatchers.IO) {
            val bitmaps = photoUris.mapNotNull { loadScaledBitmap(context, Uri.parse(it), 1024) }
            if (bitmaps.isEmpty()) Result.failure(Exception("Impossible de lire les photos"))
            else analyzer.analyze(bitmaps)
        }

    /** Garde les photos dans l'app (pas dans la galerie) et supprime les fichiers temporaires. */
    private fun persistPhotos(uris: List<String>): List<Pair<String, String>> =
        uris.mapNotNull { s ->
            val uri = Uri.parse(s)
            val file = if (uri.scheme == "file") uri.path?.let { File(it) } else null
            val saved: String? =
            if (file != null && file.parentFile?.absolutePath == dir.absolutePath) {
                file.absolutePath
            } else {
                loadScaledBitmap(context, uri, 1600)?.let { bmp ->
                    val out = File(dir, "sp_${System.nanoTime()}.jpg")
                    FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                    if (file != null && file.parentFile?.absolutePath == context.cacheDir.absolutePath) file.delete()
                    out.absolutePath
                }
            }
            saved?.let { s to it }
        }

    fun save(
        existing: SpotEntity?,
        name: String,
        waterType: String,
        species: List<String>,
        current: String,
        clarity: String,
        photoUris: List<String>,
        analysis: String,
        width: String,
        structure: String,
        lat: Double,
        lng: Double,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { persistPhotos(photoUris) }
            val paths = saved.map { it.second }
            existing?.photos?.split("|")?.filter { it.isNotBlank() && it !in paths }?.forEach {
                runCatching { File(it).delete() }
            }
            val base =
                existing
                    ?: SpotEntity(
                        name = "",
                        waterType = "",
                        lat = lat,
                        lng = lng,
                        notes = "",
                        createdAt = System.currentTimeMillis(),
                    )
            val spot =
                base.copy(
                    name = name.trim(),
                    waterType = waterType,
                    species = species.joinToString(","),
                    current = current,
                    clarity = clarity,
                    photos = paths.joinToString("|"),
                    analysis = bindZonesToPhotos(analysis, saved.toMap(), paths.toSet()),
                    width = width.trim(),
                    structure = structure.trim(),
                )
            if (existing == null) dao.insert(spot) else dao.update(spot)
            onDone()
        }
    }

    /** Déplace un spot (appui long puis glisser sur la carte). Rien d'autre sur sa fiche ne change. */
    fun move(spot: SpotEntity, lat: Double, lng: Double) {
        viewModelScope.launch { dao.update(spot.copy(lat = lat, lng = lng)) }
    }

    fun delete(spot: SpotEntity) {
        viewModelScope.launch {
            spot.photos.split("|").filter { it.isNotBlank() }.forEach { runCatching { File(it).delete() } }
            dao.delete(spot)
        }
    }
}
