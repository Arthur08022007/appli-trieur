package com.applitrieur.app.ui.folder

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.applitrieur.app.data.VaultRepository
import com.applitrieur.app.ui.components.EmptyState
import com.applitrieur.app.ui.components.FolderPickerDialog
import com.applitrieur.app.ui.components.LinkDialog
import com.applitrieur.app.ui.components.LinkThumb
import com.applitrieur.app.ui.components.MediaThumb
import com.applitrieur.app.ui.components.NameDialog
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private enum class Dialog { None, Rename, DeleteFolder, Move, Restore, DeleteItems, AddLink }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FolderScreen(
    repo: VaultRepository,
    folderId: Long?,
    onBack: () -> Unit,
    onImport: () -> Unit,
    onOpen: (Long) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folderFlow = remember(folderId) { if (folderId == null) flowOf(null) else repo.folder(folderId) }
    val folder by folderFlow.collectAsStateWithLifecycle(null)
    val items by remember(folderId) { repo.media(folderId) }.collectAsStateWithLifecycle(emptyList())
    val allFolders by repo.folders.collectAsStateWithLifecycle(emptyList())

    var selection by rememberSaveable { mutableStateOf(setOf<Long>()) }
    val selecting = selection.isNotEmpty()
    /** Photos et vidéos sélectionnées : un lien ne va ni dans la galerie, ni en couverture. */
    val selectedMedia = items.filter { it.id in selection && it.url == null }.map { it.id }
    var dialog by remember { mutableStateOf(Dialog.None) }
    var menu by remember { mutableStateOf(false) }

    BackHandler(enabled = selecting) { selection = emptySet() }

    val title = if (folderId == null) "Non classés" else folder?.name ?: ""

    Scaffold(
        topBar = {
            if (selecting) {
                TopAppBar(
                    title = { Text("${selection.size} sélectionné(s)") },
                    navigationIcon = {
                        IconButton(onClick = { selection = emptySet() }) { Icon(Icons.Filled.Close, "Annuler") }
                    },
                    actions = {
                        IconButton(onClick = { selection = items.map { it.id }.toSet() }) {
                            Icon(Icons.Filled.SelectAll, "Tout sélectionner")
                        }
                        if (folderId != null && selection.size == 1 && selectedMedia.size == 1) {
                            IconButton(onClick = {
                                val id = selection.first()
                                scope.launch {
                                    repo.setCover(folderId, id)
                                    Toast.makeText(context, "Couverture du dossier modifiée", Toast.LENGTH_SHORT).show()
                                }
                                selection = emptySet()
                            }) { Icon(Icons.Filled.Wallpaper, "Définir comme couverture") }
                        }
                        IconButton(onClick = { dialog = Dialog.Move }) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, "Déplacer")
                        }
                        if (selectedMedia.isNotEmpty()) {
                            IconButton(onClick = { dialog = Dialog.Restore }) {
                                Icon(Icons.Filled.PhotoLibrary, "Remettre dans la galerie")
                            }
                        }
                        IconButton(onClick = { dialog = Dialog.DeleteItems }) {
                            Icon(Icons.Filled.Delete, "Supprimer")
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
                    },
                    actions = {
                        IconButton(onClick = { dialog = Dialog.AddLink }) { Icon(Icons.Filled.AddLink, "Ajouter un lien") }
                        if (folderId != null) {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Options") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Renommer") },
                                    onClick = { menu = false; dialog = Dialog.Rename },
                                )
                                DropdownMenuItem(
                                    text = { Text("Supprimer le dossier") },
                                    onClick = { menu = false; dialog = Dialog.DeleteFolder },
                                )
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!selecting) {
                FloatingActionButton(onClick = onImport) { Icon(Icons.Filled.AddPhotoAlternate, "Importer ici") }
            }
        },
    ) { padding ->
        if (items.isEmpty()) {
            EmptyState(
                Icons.Filled.AddPhotoAlternate,
                "Dossier vide",
                "Importez des médias ici, ajoutez un lien internet, ou déplacez-y des éléments depuis un autre dossier (appui long pour sélectionner).",
                Modifier.padding(padding),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(4.dp, 4.dp, 4.dp, 88.dp),
                modifier = Modifier.padding(padding),
            ) {
                items(items, key = { it.id }) { item ->
                    val selected = item.id in selection
                    val mark = if (selecting) selected else null
                    val modifier = Modifier
                        .padding(2.dp)
                        .aspectRatio(1f)
                        .combinedClickable(
                            onClick = {
                                if (selecting) {
                                    selection = if (selected) selection - item.id else selection + item.id
                                } else if (item.url != null) {
                                    repo.loadIconIfMissing(item.id)
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                                    } catch (e: ActivityNotFoundException) {
                                        Toast.makeText(context, "Aucun navigateur pour ouvrir ce lien", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    onOpen(item.id)
                                }
                            },
                            onLongClick = { selection = selection + item.id },
                        )
                    if (item.url != null) {
                        LinkThumb(
                            icon = if (item.fileName.isEmpty()) null else repo.fileOf(item),
                            name = item.originalName,
                            selected = mark,
                            modifier = modifier,
                        )
                    } else {
                        MediaThumb(
                            model = repo.fileOf(item),
                            isVideo = item.isVideo,
                            durationMs = item.durationMs,
                            selected = mark,
                            modifier = modifier,
                        )
                    }
                }
            }
        }
    }

    val ids = selection.toList()
    when (dialog) {
        Dialog.None -> Unit
        Dialog.AddLink -> LinkDialog(
            onDismiss = { dialog = Dialog.None },
            onConfirm = { url, name ->
                dialog = Dialog.None
                scope.launch { repo.addLink(url, name, folderId) }
            },
        )
        Dialog.Rename -> NameDialog(
            title = "Renommer le dossier",
            initial = folder?.name ?: "",
            onDismiss = { dialog = Dialog.None },
            onConfirm = { name ->
                dialog = Dialog.None
                folderId?.let { scope.launch { repo.renameFolder(it, name) } }
            },
        )
        Dialog.DeleteFolder -> AlertDialog(
            onDismissRequest = { dialog = Dialog.None },
            title = { Text("Supprimer « $title » ?") },
            text = { Text("Le dossier est supprimé, mais pas son contenu : ses ${items.size} élément(s) passent dans « Non classés ».") },
            confirmButton = {
                TextButton(onClick = {
                    dialog = Dialog.None
                    folderId?.let { scope.launch { repo.deleteFolder(it); onBack() } }
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { dialog = Dialog.None }) { Text("Annuler") } },
        )
        Dialog.Move -> FolderPickerDialog(
            title = "Déplacer vers…",
            folders = allFolders,
            excludeId = folderId,
            excludeUnsorted = folderId == null,
            onDismiss = { dialog = Dialog.None },
            onCreate = { name ->
                dialog = Dialog.None
                scope.launch {
                    val newId = repo.createFolder(name)
                    repo.move(ids, newId)
                    selection = emptySet()
                }
            },
            onPick = { target ->
                dialog = Dialog.None
                scope.launch { repo.move(ids, target); selection = emptySet() }
            },
        )
        Dialog.Restore -> AlertDialog(
            onDismissRequest = { dialog = Dialog.None },
            title = { Text("Remettre dans la galerie ?") },
            text = {
                val links = if (selectedMedia.size < ids.size) " Les liens sélectionnés restent dans l'appli." else ""
                Text("${selectedMedia.size} élément(s) seront replacés dans la galerie du téléphone (dossier « Appli Trieur ») et retirés de l'appli.$links")
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = Dialog.None
                    scope.launch {
                        val ok = repo.restore(selectedMedia)
                        selection = emptySet()
                        val failed = selectedMedia.size - ok
                        Toast.makeText(
                            context,
                            if (failed == 0) "$ok élément(s) remis dans la galerie" else "$ok remis, $failed en échec",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) { Text("Restaurer") }
            },
            dismissButton = { TextButton(onClick = { dialog = Dialog.None }) { Text("Annuler") } },
        )
        Dialog.DeleteItems -> AlertDialog(
            onDismissRequest = { dialog = Dialog.None },
            title = { Text("Supprimer définitivement ?") },
            text = { Text("${ids.size} élément(s) seront effacés pour de bon. Les photos et vidéos ne sont plus dans la galerie : cette action est irréversible.") },
            confirmButton = {
                TextButton(onClick = {
                    dialog = Dialog.None
                    scope.launch { repo.deleteForever(ids); selection = emptySet() }
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { dialog = Dialog.None }) { Text("Annuler") } },
        )
    }
}
