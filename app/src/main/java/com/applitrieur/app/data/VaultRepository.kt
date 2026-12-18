package com.applitrieur.app.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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

    // ---- Liens ----
    /** Téléchargements de favicons : continuent même si l'utilisateur quitte l'écran. */
    private val iconScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val iconsLoading = ConcurrentHashMap.newKeySet<Long>()

    /**
     * Enregistre un lien ([url] issue de [normalizeUrl]). Il apparaît tout de suite ;
     * son favicon, et le titre de la page si [name] est vide, arrivent ensuite.
     */
    suspend fun addLink(url: String, name: String, folderId: Long?) {
        val id = mediaDao.insert(
            MediaItem(
                fileName = "",
                originalName = name.trim().ifEmpty { siteName(url) },
                mimeType = "text/uri-list",
                isVideo = false,
                sizeBytes = 0,
                durationMs = 0,
                dateTaken = System.currentTimeMillis(),
                folderId = folderId,
                url = url,
            )
        )
        loadIconIfMissing(id)
    }

    /** Cherche le favicon d'un lien qui n'en a pas encore (ajouté hors connexion par exemple). */
    fun loadIconIfMissing(id: Long) {
        if (!iconsLoading.add(id)) return
        iconScope.launch {
            try {
                val item = mediaDao.getByIds(listOf(id)).firstOrNull() ?: return@launch
                val url = item.url ?: return@launch
                if (item.fileName.isNotEmpty()) return@launch
                val info = runCatching { SiteInfoLoader.load(url) }.getOrNull() ?: return@launch
                val name = if (item.originalName == siteName(url)) info.title ?: item.originalName else item.originalName
                val file = info.icon?.let { saveIcon(it) }
                val updated = mediaDao.updateLink(id, name, file?.name ?: "", file?.length() ?: 0)
                if (updated == 0) file?.delete()
            } finally {
                iconsLoading.remove(id)
            }
        }
    }

    private fun saveIcon(icon: Bitmap): File? {
        val file = File(vaultDir, "${UUID.randomUUID()}.png")
        val ok = runCatching { file.outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            .getOrDefault(false)
        if (!ok) file.delete()
        return file.takeIf { ok }
    }

    /**
     * Remet les éléments dans la galerie (Pictures/ ou Movies/Appli Trieur) puis les retire du coffre.
     * Les liens sont ignorés : ils restent dans l'appli.
     */
    suspend fun restore(ids: List<Long>): Int = withContext(Dispatchers.IO) {
        var ok = 0
        for (item in mediaDao.getByIds(ids)) {
            if (item.url == null && restoreOne(item)) ok++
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
            // Lien sans favicon : fileOf désignerait le dossier du coffre lui-même.
            if (item.fileName.isNotEmpty()) fileOf(item).delete()
            mediaDao.delete(item)
        }
    }
}
