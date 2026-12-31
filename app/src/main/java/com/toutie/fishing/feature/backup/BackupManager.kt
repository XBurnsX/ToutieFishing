package com.toutie.fishing.feature.backup

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.toutie.fishing.core.local.db.ToutieDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class BackupSummary(val sessions: Int, val catches: Int, val spots: Int, val equipment: Int, val photos: Int)

/**
 * Sauvegarde complète dans un seul ZIP: base de données (sessions, prises, spots, équipement),
 * photos d'équipement et coffre de Sol. Aucune clé d'accès n'y est copiée.
 */
@Singleton
class BackupManager @Inject constructor(@ApplicationContext private val context: Context, private val db: ToutieDatabase) {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val dbFile: File get() = context.getDatabasePath(DB_NAME)
    private val equipmentDir: File get() = File(context.filesDir, "equipment")
    private val coffreFile: File get() = File(context.filesDir, "coffre_sol.json")

    fun lastBackupAt(): Long = prefs.getLong("lastBackupAt", 0L)

    fun lastSummary(): String = prefs.getString("lastSummary", "").orEmpty()

    private fun count(table: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { if (it.moveToFirst()) it.getInt(0) else 0 }

    suspend fun export(uri: Uri): Result<BackupSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                // Vide le journal WAL dans le fichier principal pour que la copie soit complète.
                db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
                val photos = equipmentDir.listFiles()?.filter { it.isFile } ?: emptyList()
                val summary = BackupSummary(count("sessions"), count("session_catches"), count("spots"), count("equipment"), photos.size)
                val manifest =
                    JSONObject()
                        .put("app", "ToutieFishing")
                        .put("format", 1)
                        .put("dbVersion", db.openHelper.readableDatabase.version)
                        .put("createdAt", System.currentTimeMillis())
                        .put("sessions", summary.sessions)
                        .put("catches", summary.catches)
                        .put("spots", summary.spots)
                        .put("equipment", summary.equipment)
                        .put("photos", summary.photos)
                val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Impossible d'écrire à cet endroit.")
                ZipOutputStream(BufferedOutputStream(out)).use { zip ->
                    zip.putNextEntry(ZipEntry(MANIFEST))
                    zip.write(manifest.toString().toByteArray())
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry(DB_ENTRY))
                    dbFile.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    photos.forEach { f ->
                        zip.putNextEntry(ZipEntry("$PHOTO_PREFIX${f.name}"))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                    if (coffreFile.exists()) {
                        zip.putNextEntry(ZipEntry(COFFRE_ENTRY))
                        coffreFile.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
                prefs.edit()
                    .putLong("lastBackupAt", System.currentTimeMillis())
                    .putString("lastSummary", "${summary.catches} prise(s), ${summary.sessions} session(s), ${summary.spots} spot(s), ${summary.equipment} équipement(s), ${summary.photos} photo(s)")
                    .apply()
                summary
            }
        }

    /**
     * Lit et vérifie le fichier avant de toucher aux données actuelles. Si quoi que ce soit cloche,
     * rien n'est remplacé. Après un succès, il faut relancer l'app (restartApp).
     */
    suspend fun restore(uri: Uri): Result<BackupSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tmp = File(context.cacheDir, "restore_tmp").apply { deleteRecursively(); mkdirs() }
                File(tmp, "photos").mkdirs()
                var manifest: JSONObject? = null
                val input = context.contentResolver.openInputStream(uri) ?: error("Impossible de lire ce fichier.")
                ZipInputStream(BufferedInputStream(input)).use { zip ->
                    while (true) {
                        val e = zip.nextEntry ?: break
                        if (e.isDirectory) continue
                        when {
                            e.name == MANIFEST -> manifest = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                            e.name == DB_ENTRY -> File(tmp, "db").outputStream().use { zip.copyTo(it) }
                            e.name == COFFRE_ENTRY -> File(tmp, "coffre").outputStream().use { zip.copyTo(it) }
                            // File(...).name enlève tout chemin: impossible de sortir du dossier.
                            e.name.startsWith(PHOTO_PREFIX) -> File(tmp, "photos/${File(e.name).name}").outputStream().use { zip.copyTo(it) }
                        }
                    }
                }
                val m = manifest
                val newDb = File(tmp, "db")
                if (m == null || m.optString("app") != "ToutieFishing" || !newDb.exists()) error("Ce fichier n'est pas une sauvegarde ToutieFishing.")
                val currentVersion = db.openHelper.readableDatabase.version
                val backupVersion = m.optInt("dbVersion", -1)
                if (backupVersion < 1) error("Sauvegarde illisible (version inconnue).")
                if (backupVersion > currentVersion) error("Cette sauvegarde vient d'une version plus récente de l'app. Mets l'app à jour d'abord.")
                // Ouvre la copie en lecture seule et vérifie son intégrité avant de remplacer quoi que ce soit.
                SQLiteDatabase.openDatabase(newDb.path, null, SQLiteDatabase.OPEN_READONLY).use { t ->
                    val ok = t.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
                    if (!ok || t.version != backupVersion) error("La base de la sauvegarde est abîmée.")
                }
                val photos = File(tmp, "photos").listFiles()?.toList().orEmpty()

                // Tout est bon: on remplace.
                db.close()
                dbFile.delete()
                File(dbFile.path + "-wal").delete()
                File(dbFile.path + "-shm").delete()
                newDb.copyTo(dbFile, overwrite = true)
                equipmentDir.mkdirs()
                equipmentDir.listFiles()?.forEach { it.delete() }
                photos.forEach { it.copyTo(File(equipmentDir, it.name), overwrite = true) }
                val coffre = File(tmp, "coffre")
                if (coffre.exists()) coffre.copyTo(coffreFile, overwrite = true) else coffreFile.delete()
                tmp.deleteRecursively()
                BackupSummary(m.optInt("sessions"), m.optInt("catches"), m.optInt("spots"), m.optInt("equipment"), photos.size)
            }
        }

    /** Relance l'app pour qu'elle recharge la base restaurée. */
    fun restartApp() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (intent != null) context.startActivity(intent)
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    private companion object {
        const val DB_NAME = "toutiefishing.db"
        const val MANIFEST = "manifest.json"
        const val DB_ENTRY = "toutiefishing.db"
        const val PHOTO_PREFIX = "files/equipment/"
        const val COFFRE_ENTRY = "files/coffre_sol.json"
    }
}
