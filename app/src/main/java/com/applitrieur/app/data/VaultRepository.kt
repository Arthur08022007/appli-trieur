package com.applitrieur.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Coffre de l'appli : copie les médias dans filesDir/vault (invisible pour la galerie),
 * les range dans des dossiers et peut les restaurer dans la galerie.
 */
class VaultRepository(private val context: Context, db: AppDatabase) {

    private val folderDao = db.folderDao()
    private val mediaDao = db.mediaDao()

    val vaultDir: File = File(context.filesDir, "vault").apply { mkdirs() }

    fun fileOf(item: MediaItem): File = File(vaultDir, item.fileName)
    fun fileOf(fileName: String): File = File(vaultDir, fileName)

    // ---- Dossiers ----
    val foldersWithStats: Flow<List<FolderWithStats>> = folderDao.observeWithStats()
    val folders: Flow<List<Folder>> = folderDao.observeAll()
    val unsortedCount: Flow<Int> = mediaDao.observeUnsortedCount()
    val unsortedCover: Flow<String?> = mediaDao.observeUnsortedCover()
    val totals: Flow<Totals> = mediaDao.observeTotals()

    fun folder(id: Long): Flow<Folder?> = folderDao.observe(id)

    suspend fun createFolder(name: String): Long = folderDao.insert(Folder(name = name.trim()))
    /** Dossier portant ce nom (sans tenir compte des majuscules), créé s'il n'existe pas. */
    suspend fun folderNamed(name: String): Long =
        folderDao.findByName(name.trim())?.id ?: createFolder(name)

    suspend fun setCover(folderId: Long, mediaId: Long) = folderDao.setCover(folderId, mediaId)
    suspend fun renameFolder(id: Long, name: String) = folderDao.rename(id, name.trim())
    suspend fun deleteFolder(id: Long) = folderDao.deleteKeepingMedia(id)

    // ---- Médias ----
    /** [folderId] null = « Non classés ». */
    fun media(folderId: Long?): Flow<List<MediaItem>> =
        if (folderId == null) mediaDao.observeUnsorted() else mediaDao.observeInFolder(folderId)

    suspend fun move(ids: List<Long>, folderId: Long?) = mediaDao.move(ids, folderId)

    /**
     * Copie un média de la galerie dans le coffre et l'enregistre.
     * Retourne false si la copie a échoué (l'original ne doit alors pas être supprimé).
     */
    suspend fun import(src: DeviceMedia, folderId: Long?): Boolean = withContext(Dispatchers.IO) {
        val ext = src.name.substringAfterLast('.', "").ifBlank {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(src.mimeType) ?: "bin"
        }
        val dest = File(vaultDir, "${UUID.randomUUID()}.$ext")
        try {
            val resolver = context.contentResolver
            val expected = resolver.openAssetFileDescriptor(src.uri, "r")?.use { it.length } ?: -1L
            val copied = resolver.openInputStream(src.uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output, 256 * 1024) }
            } ?: throw IOException("Lecture impossible : ${src.uri}")
            if (copied <= 0 || (expected > 0 && copied != expected)) {
                throw IOException("Copie incomplète ($copied / $expected octets)")
            }
            mediaDao.insert(
                MediaItem(
                    fileName = dest.name,
                    originalName = src.name,
                    mimeType = src.mimeType,
                    isVideo = src.isVideo,
                    sizeBytes = copied,
                    durationMs = src.durationMs,
                    dateTaken = src.dateTaken,
                    folderId = folderId,
                )
            )
            true
        } catch (e: Exception) {
            dest.delete()
            false
        }
    }

    /** Remet les éléments dans la galerie (Pictures/ ou Movies/Appli Trieur) puis les retire du coffre. */
    suspend fun restore(ids: List<Long>): Int = withContext(Dispatchers.IO) {
        var ok = 0
        for (item in mediaDao.getByIds(ids)) {
            if (restoreOne(item)) ok++
        }
        ok
    }

    private suspend fun restoreOne(item: MediaItem): Boolean {
        val resolver = context.contentResolver
        val collection: Uri
        val dir: String
        if (item.isVideo) {
            collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            dir = Environment.DIRECTORY_MOVIES
        } else {
            collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            dir = Environment.DIRECTORY_PICTURES
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.originalName)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/Appli Trieur")
            put(MediaStore.MediaColumns.DATE_TAKEN, item.dateTaken)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                fileOf(item).inputStream().use { it.copyTo(out, 256 * 1024) }
            } ?: throw IOException("Écriture impossible")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            mediaDao.delete(item)
            fileOf(item).delete()
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }

    /** Supprime définitivement les éléments (fichier + base). */
    suspend fun deleteForever(ids: List<Long>) = withContext(Dispatchers.IO) {
        for (item in mediaDao.getByIds(ids)) {
            fileOf(item).delete()
            mediaDao.delete(item)
        }
    }
}
