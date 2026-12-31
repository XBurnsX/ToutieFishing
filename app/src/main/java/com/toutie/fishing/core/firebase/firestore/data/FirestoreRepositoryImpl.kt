package com.toutie.fishing.core.firebase.firestore.data

import android.graphics.Bitmap
import com.toutie.fishing.core.common.util.Resource
import com.toutie.fishing.core.common.util.toCompressedJpeg
import com.toutie.fishing.core.compat.DocumentReference
import com.toutie.fishing.core.compat.GeoPoint
import com.toutie.fishing.core.compat.Timestamp
import com.toutie.fishing.core.firebase.firestore.data.dto.LogbookResponse
import com.toutie.fishing.core.firebase.firestore.data.dto.MapResponse
import com.toutie.fishing.core.firebase.firestore.domain.FirestoreRepository
import com.toutie.fishing.core.firebase.firestore.domain.model.Logbook
import com.toutie.fishing.core.firebase.storage.domain.StorageRepository
import com.toutie.fishing.core.local.db.CatchDao
import com.toutie.fishing.core.local.db.LogbookEntity
import com.toutie.fishing.core.local.db.MapEntity
import java.util.Date
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Journal de prises stocké sur le téléphone (Room). Garde l'ancien nom pour ne pas casser le reste du code. */
@Singleton
class FirestoreRepositoryImpl
@Inject
constructor(
    private val dao: CatchDao,
    private val storageRepository: StorageRepository,
) : FirestoreRepository {

    override fun getLogbooks(): Flow<Resource<List<LogbookResponse>>> =
        dao.observeLogbooks().map { list -> Resource.Success(list.map { it.toResponse() }) }

    override fun getMap(): Flow<Resource<List<MapResponse>>> =
        dao.observeMaps().map { list -> Resource.Success(list.map { it.toResponse() }) }

    override suspend fun addLogbook(
        logbook: Logbook,
        fishImage: Bitmap?,
        lat: Double?,
        lon: Double?,
    ): Resource<Boolean> =
        try {
            val id = UUID.randomUUID().toString()
            val photo =
                if (fishImage != null)
                    storageRepository
                        .uploadImage(fishImage.toCompressedJpeg(), System.currentTimeMillis().toString())
                        .data
                else null
            dao.upsertLogbook(logbook.toEntity(id, photo))
            if (lat != null && lon != null) {
                dao.upsertMap(
                    MapEntity(UUID.randomUUID().toString(), id, logbook.tempatPenangkapan, lat, lon)
                )
            }
            Resource.Success(true)
        } catch (e: Exception) {
            Resource.Error(e.message ?: "Quelque chose a mal tourné!", false)
        }

    override suspend fun updateLogbook(
        logbook: Logbook,
        fishImage: Bitmap?,
        lat: Double?,
        lon: Double?,
    ): Resource<Boolean> =
        try {
            val id = logbook.id ?: throw IllegalArgumentException("Identifiant manquant")
            val photo =
                if (fishImage != null) {
                    val compressed = fishImage.toCompressedJpeg()
                    if (logbook.fotoIkan != null)
                        storageRepository.updateImage(compressed, logbook.fotoIkan!!).data
                    else
                        storageRepository
                            .uploadImage(compressed, System.currentTimeMillis().toString())
                            .data
                } else logbook.fotoIkan
            // L'écran de modification ne connaît pas la météo de la prise: on garde celle déjà enregistrée.
            val old = dao.getLogbook(id)
            val edited = logbook.toEntity(id, photo)
            dao.upsertLogbook(
                if (old != null && edited.sky.isBlank() && edited.tempC == null && edited.windKmh == null && edited.pressureHpa == null)
                    edited.copy(sky = old.sky, tempC = old.tempC, windKmh = old.windKmh, pressureHpa = old.pressureHpa)
                else edited
            )
            if (lat != null && lon != null) {
                dao.deleteMapsForLogbook(id)
                dao.upsertMap(
                    MapEntity(UUID.randomUUID().toString(), id, logbook.tempatPenangkapan, lat, lon)
                )
            }
            Resource.Success(true)
        } catch (e: Exception) {
            Resource.Error(e.message ?: "Quelque chose a mal tourné!", false)
        }

    override suspend fun deleteLogbook(logbookId: String, imageUrl: String?): Resource<Boolean> =
        try {
            if (imageUrl != null) storageRepository.deleteImage(imageUrl)
            dao.deleteLogbook(logbookId)
            dao.deleteMapsForLogbook(logbookId)
            Resource.Success(true)
        } catch (e: Exception) {
            Resource.Error(e.message ?: "Quelque chose a mal tourné!")
        }

    private fun Logbook.toEntity(id: String, photo: String?) =
        LogbookEntity(
            id = id,
            jenisIkan = jenisIkan,
            jumlahIkan = jumlahIkan,
            waktuMillis = waktuPenangkapan?.toDate()?.time,
            tempatPenangkapan = tempatPenangkapan,
            fotoIkan = photo,
            beratIkan = beratIkan,
            panjangIkan = panjangIkan,
            umpan = umpan,
            dilepaskan = dilepaskan,
            catatan = catatan,
            sky = sky ?: "",
            tempC = tempC,
            windKmh = windKmh,
            pressureHpa = pressureHpa,
        )

    private fun LogbookEntity.toResponse() =
        LogbookResponse(
            id = id,
            email = null,
            jenisIkan = jenisIkan,
            jumlahIkan = jumlahIkan,
            waktuPenangkapan = waktuMillis?.let { Timestamp(Date(it)) },
            tempatPenangkapan = tempatPenangkapan,
            fotoIkan = fotoIkan,
            beratIkan = beratIkan,
            panjangIkan = panjangIkan,
            umpan = umpan,
            dilepaskan = dilepaskan,
            catatan = catatan,
            sky = sky.ifBlank { null },
            tempC = tempC,
            windKmh = windKmh,
            pressureHpa = pressureHpa,
        )

    private fun MapEntity.toResponse() =
        MapResponse(
            id = id,
            email = null,
            logbookRef = logbookId?.let { DocumentReference(it) },
            placeName = placeName,
            latLong = if (lat != null && lon != null) GeoPoint(lat, lon) else null,
        )
}
