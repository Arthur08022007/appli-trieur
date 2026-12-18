package com.applitrieur.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.applitrieur.app.data.VaultRepository
import com.applitrieur.app.ui.components.EmptyState
import com.applitrieur.app.ui.components.NameDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repo: VaultRepository,
    onOpenFolder: (Long?) -> Unit,
    onImport: () -> Unit,
    onSettings: () -> Unit,
) {
    val folders by repo.foldersWithStats.collectAsStateWithLifecycle(emptyList())
    val unsortedCount by repo.unsortedCount.collectAsStateWithLifecycle(0)
    val unsortedCover by repo.unsortedCover.collectAsStateWithLifecycle(null)
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mes dossiers") },
                actions = {
                    IconButton(onClick = { creating = true }) {
                        Icon(Icons.Filled.CreateNewFolder, "Nouveau dossier")
                    }
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Réglages") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onImport,
                icon = { Icon(Icons.Filled.AddPhotoAlternate, null) },
                text = { Text("Importer") },
            )
        },
    ) { padding ->
        if (folders.isEmpty() && unsortedCount == 0) {
            EmptyState(
                Icons.Filled.AddPhotoAlternate,
                "Rien ici pour l'instant",
                "Importez des photos et vidéos : elles quitteront la galerie du téléphone et seront rangées ici.",
                Modifier.padding(padding),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 96.dp),
                modifier = Modifier.padding(padding),
            ) {
                if (unsortedCount > 0) {
                    item(key = "unsorted") {
                        FolderCard("Non classés", unsortedCount, unsortedCover?.let { repo.fileOf(it) }, Icons.Filled.FolderOff) {
                            onOpenFolder(null)
                        }
                    }
                }
                items(folders, key = { it.id }) { f ->
                    FolderCard(f.name, f.count, f.coverFile?.let { repo.fileOf(it) }, Icons.Filled.Folder) {
                        onOpenFolder(f.id)
                    }
                }
            }
        }
    }

    if (creating) {
        NameDialog(
            title = "Nouveau dossier",
            confirmLabel = "Créer",
            onDismiss = { creating = false },
            onConfirm = { name -> creating = false; scope.launch { repo.createFolder(name) } },
        )
    }
}

@Composable
private fun FolderCard(name: String, count: Int, cover: Any?, icon: ImageVector, onClick: () -> Unit) {
    Column(
        Modifier
            .padding(6.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        Text(
            name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp),
        )
        Text(
            if (count <= 1) "$count élément" else "$count éléments",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp),
        )
    }
}
