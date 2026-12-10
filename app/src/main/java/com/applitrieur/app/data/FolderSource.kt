package com.applitrieur.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Un dossier du téléphone choisi avec le sélecteur système, et les médias qu'il contient. */
data class PhoneFolder(val treeUri: Uri, val name: String, val media: List<DeviceMedia>)

/**
 * Lit un dossier du stockage du téléphone (sélecteur « Ouvrir un dossier » d'Android) :
 * toutes ses photos et vidéos, sous-dossiers compris.
 */
class FolderSource(private val context: Context) {

    suspend fun scan(treeUri: Uri): PhoneFolder = withContext(Dispatchers.IO) {
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        val name = context.contentResolver.query(rootUri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?: rootId.substringAfterLast('/').substringAfterLast(':').ifBlank { "Dossier importé" }
        val found = mutableListOf<DeviceMedia>()
        walk(treeUri, rootId, name, found)
        PhoneFolder(treeUri, name, found)
    }

    private fun walk(treeUri: Uri, docId: String, folderName: String, out: MutableList<DeviceMedia>) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
        context.contentResolver.query(children, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val displayName = c.getString(1) ?: continue
                if (displayName.startsWith(".")) continue // fichiers cachés (.nomedia, .trashed…)
                var mime = c.getString(2) ?: ""
                if (mime == Document.MIME_TYPE_DIR) {
                    walk(treeUri, id, folderName, out)
                    continue
                }
                if (mime.isBlank() || mime == "application/octet-stream") {
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: mime
                }
                val isVideo = mime.startsWith("video/")
                if (!isVideo && !mime.startsWith("image/")) continue
                out += DeviceMedia(
                    uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id),
                    name = displayName,
                    mimeType = mime,
                    isVideo = isVideo,
                    sizeBytes = if (c.isNull(3)) 0 else c.getLong(3),
                    durationMs = 0,
                    dateTaken = if (c.isNull(4)) System.currentTimeMillis() else c.getLong(4),
                    album = folderName,
                )
            }
        }
    }

    /** Supprime l'original après une copie réussie. Retourne false si le téléphone refuse. */
    fun delete(uri: Uri): Boolean =
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
}
