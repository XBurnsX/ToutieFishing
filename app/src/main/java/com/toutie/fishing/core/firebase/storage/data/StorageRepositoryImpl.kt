package com.toutie.fishing.core.firebase.storage.data

import android.content.Context
import android.net.Uri
import com.toutie.fishing.core.common.util.Resource
import com.toutie.fishing.core.firebase.storage.domain.StorageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Les photos restent dans le stockage privé de l'app, sur le téléphone. */
@Singleton
class StorageRepositoryImpl @Inject constructor(@ApplicationContext private val context: Context) :
    StorageRepository {

    private val dir: File
        get() = File(context.filesDir, "catch_photos").also { it.mkdirs() }

    override suspend fun uploadImage(image: ByteArray, fileName: String): Resource<String> =
        withContext(Dispatchers.IO) {
            try {
                val file = File(dir, "$fileName.jpg")
                file.writeBytes(image)
                Resource.Success(Uri.fromFile(file).toString())
            } catch (e: Exception) {
                Resource.Error(e.message ?: "Quelque chose a mal tourné!")
            }
        }

    override suspend fun updateImage(image: ByteArray, path: String): Resource<String> =
        withContext(Dispatchers.IO) {
            try {
                val file = File(dir, path.substringAfterLast('/').substringBefore('?'))
                file.writeBytes(image)
                // nouveau nom pour que Coil recharge la nouvelle image
                val fresh = File(dir, "${System.currentTimeMillis()}.jpg")
                file.renameTo(fresh)
                Resource.Success(Uri.fromFile(fresh).toString())
            } catch (e: Exception) {
                Resource.Error(e.message ?: "Quelque chose a mal tourné!")
            }
        }

    override suspend fun deleteImage(path: String): Resource<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                File(dir, path.substringAfterLast('/').substringBefore('?')).delete()
                Resource.Success(true)
            } catch (e: Exception) {
                Resource.Error(e.message ?: "Quelque chose a mal tourné!")
            }
        }
}
