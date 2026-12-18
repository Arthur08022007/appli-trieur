package com.applitrieur.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Un dossier du téléphone choisi avec le sélecteur système, et les médias qu'il contient. */
data class PhoneFolder(
    val treeUri: Uri,
    val name: String,
    val media: List<DeviceMedia>,
    /** Fichiers qui ne sont ni photo ni vidéo : ils restent sur le téléphone. */
    val otherFiles: Int,
)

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
        val others = walk(treeUri, rootId, name, found)
        PhoneFolder(treeUri, name, found, others)
    }

    /** Ajoute les médias à [out] ; retourne le nombre d'autres fichiers rencontrés. */
    private fun walk(treeUri: Uri, docId: String, folderName: String, out: MutableList<DeviceMedia>): Int {
        var others = 0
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
                var mime = c.getString(2) ?: ""
                if (mime == Document.MIME_TYPE_DIR) {
                    others += walk(treeUri, id, folderName, out)
                    continue
                }
                if (displayName == NOMEDIA) continue
                if (displayName.startsWith(".")) { others++; continue } // autres fichiers cachés
                if (mime.isBlank() || mime == "application/octet-stream") {
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: mime
                }
                val isVideo = mime.startsWith("video/")
                if (!isVideo && !mime.startsWith("image/")) { others++; continue }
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
        return others
    }

    /**
     * Après l'import : supprime les sous-dossiers devenus vides puis le dossier choisi
     * lui-même. Un dossier qui contient encore un fichier (non-média, ou média dont la
     * copie a échoué) est conservé. Retourne true si le dossier choisi a disparu.
     */
    suspend fun removeIfEmpty(treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            prune(treeUri, rootId)
        }.getOrDefault(false)
    }

    /** Vide récursivement [docId] de ses dossiers vides ; le supprime s'il ne reste rien. */
    private fun prune(treeUri: Uri, docId: String): Boolean {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        var remaining = 0
        context.contentResolver.query(
            children,
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                val removed = when {
                    c.getString(2) == Document.MIME_TYPE_DIR -> prune(treeUri, id)
                    c.getString(1) == NOMEDIA -> delete(uri) // simple marqueur vide, sans contenu
                    else -> false
                }
                if (!removed) remaining++
            }
        } ?: return false
        if (remaining > 0) return false
        return delete(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
    }

    private companion object {
        const val NOMEDIA = ".nomedia"
    }

    /** Supprime l'original après une copie réussie. Retourne false si le téléphone refuse. */
    fun delete(uri: Uri): Boolean =
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
}
