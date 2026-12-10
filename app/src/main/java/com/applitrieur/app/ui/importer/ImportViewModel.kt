package com.applitrieur.app.ui.importer

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.applitrieur.app.data.DeviceMedia
import com.applitrieur.app.data.DeviceMediaSource
import com.applitrieur.app.data.VaultRepository
import kotlinx.coroutines.launch

class ImportViewModel(
    private val repo: VaultRepository,
    private val source: DeviceMediaSource,
    initialFolderId: Long?,
) : ViewModel() {

    var media by mutableStateOf<List<DeviceMedia>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var album by mutableStateOf<String?>(null)
    var selection by mutableStateOf(setOf<Uri>())
        private set
    var folderId by mutableStateOf(initialFolderId)

    /** Progression de la copie : (fait, total), ou null hors import. */
    var progress by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    /** Originaux copiés avec succès, en attente de suppression de la galerie. */
    var pendingDeletion by mutableStateOf<List<Uri>>(emptyList())
        private set
    var failedCount by mutableIntStateOf(0)
        private set
    /** Message ponctuel à afficher (puis effacé par l'écran). */
    var message by mutableStateOf<String?>(null)
    /** Vrai une fois la demande de suppression lancée (évite de la relancer après rotation). */
    var deleteLaunched = false

    val albums: List<String> get() = media.map { it.album }.distinct().sorted()
    val visible: List<DeviceMedia> get() = album?.let { a -> media.filter { it.album == a } } ?: media

    fun reload() {
        viewModelScope.launch {
            loading = true
            media = runCatching { source.load() }.getOrDefault(emptyList())
            val present = media.map { it.uri }.toSet()
            selection = selection intersect present
            if (album != null && album !in albums) album = null
            loading = false
        }
    }

    fun toggle(m: DeviceMedia) {
        selection = if (m.uri in selection) selection - m.uri else selection + m.uri
    }

    fun selectAllVisible() {
        val v = visible.map { it.uri }.toSet()
        selection = if (selection.containsAll(v)) selection - v else selection + v
    }

    fun createFolder(name: String) {
        viewModelScope.launch { folderId = repo.createFolder(name) }
    }

    /**
     * Importe tout un dossier (album) du téléphone dans un dossier du même nom,
     * créé s'il n'existe pas encore dans l'appli.
     */
    fun importAlbum(name: String) {
        if (progress != null) return
        viewModelScope.launch {
            folderId = repo.folderNamed(name)
            selection = media.filter { it.album == name }.map { it.uri }.toSet()
            startImport()
        }
    }

    /** Copie la sélection dans le coffre ; les originaux copiés passent dans [pendingDeletion]. */
    fun startImport() {
        val chosen = media.filter { it.uri in selection }
        if (chosen.isEmpty() || progress != null) return
        viewModelScope.launch {
            val done = mutableListOf<Uri>()
            var failed = 0
            progress = 0 to chosen.size
            chosen.forEachIndexed { i, m ->
                if (repo.import(m, folderId)) done += m.uri else failed++
                progress = (i + 1) to chosen.size
            }
            progress = null
            failedCount = failed
            selection = emptySet()
            if (failed > 0) {
                message = if (done.isEmpty()) "Aucun fichier n'a pu être copié"
                else "$failed fichier(s) n'ont pas pu être copiés : ils restent dans la galerie"
            }
            deleteLaunched = false
            pendingDeletion = done
        }
    }

    fun deletionHandled() {
        pendingDeletion = emptyList()
    }
}
