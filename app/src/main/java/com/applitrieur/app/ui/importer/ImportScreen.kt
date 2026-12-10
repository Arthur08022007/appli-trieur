package com.applitrieur.app.ui.importer

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.applitrieur.app.data.DeviceMediaSource
import com.applitrieur.app.data.FolderSource
import com.applitrieur.app.data.VaultRepository
import com.applitrieur.app.ui.components.EmptyState
import com.applitrieur.app.ui.components.FolderPickerDialog
import com.applitrieur.app.ui.components.MediaThumb

private enum class Access { None, Partial, Full }

private fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun currentAccess(context: android.content.Context): Access {
    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    return when {
        Build.VERSION.SDK_INT >= 33 &&
            (granted(Manifest.permission.READ_MEDIA_IMAGES) || granted(Manifest.permission.READ_MEDIA_VIDEO)) -> Access.Full
        Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> Access.Partial
        Build.VERSION.SDK_INT < 33 && granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> Access.Full
        else -> Access.None
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    repo: VaultRepository,
    source: DeviceMediaSource,
    initialFolderId: Long?,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val vm: ImportViewModel = viewModel(
        factory = viewModelFactory { initializer {
            ImportViewModel(repo, source, FolderSource(context.applicationContext), initialFolderId)
        } },
    )
    val folders by repo.folders.collectAsStateWithLifecycle(emptyList())
    var access by remember { mutableStateOf(currentAccess(context)) }
    var pickingFolder by remember { mutableStateOf(false) }
    var confirmAlbum by remember { mutableStateOf<String?>(null) }

    // Sélecteur de dossier d'Android : n'importe quel dossier du stockage du téléphone.
    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.scanPhoneFolder(uri)
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = currentAccess(context)
        vm.reload()
    }

    // Recharge à chaque retour sur l'écran (droits modifiés dans les réglages, nouvelles photos…).
    LifecycleResumeEffect(Unit) {
        access = currentAccess(context)
        if (access != Access.None) vm.reload()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        if (currentAccess(context) == Access.None) permissionLauncher.launch(mediaPermissions())
    }

    // Retrait des originaux de la galerie : Android affiche sa propre confirmation.
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val n = vm.pendingDeletion.size
        val msg = if (res.resultCode == Activity.RESULT_OK) {
            "$n élément(s) importé(s) et retiré(s) de la galerie"
        } else {
            "$n élément(s) importé(s). Les originaux sont restés dans la galerie."
        }
        vm.deletionHandled()
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        onDone()
    }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.message = null
        }
    }

    LaunchedEffect(vm.pendingDeletion) {
        val uris = vm.pendingDeletion
        if (uris.isEmpty() || vm.deleteLaunched) return@LaunchedEffect
        vm.deleteLaunched = true
        val pending = MediaStore.createDeleteRequest(context.contentResolver, uris)
        deleteLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
    }

    val folderName = vm.folderId?.let { id -> folders.firstOrNull { it.id == id }?.name } ?: "Non classés"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.selection.isEmpty()) "Importer" else "${vm.selection.size} sélectionné(s)") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
                },
                actions = {
                    IconButton(
                        onClick = { treeLauncher.launch(null) },
                        enabled = vm.progress == null && !vm.scanning,
                    ) { Icon(Icons.Filled.FolderOpen, "Importer un dossier du téléphone") }
                    if (vm.visible.isNotEmpty()) {
                        IconButton(onClick = vm::selectAllVisible) { Icon(Icons.Filled.SelectAll, "Tout sélectionner") }
                    }
                },
            )
        },
        bottomBar = {
            if (access != Access.None) {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = { pickingFolder = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Folder, null)
                            Spacer(Modifier.width(8.dp))
                            Text(folderName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            enabled = vm.selection.isNotEmpty() && vm.progress == null,
                            onClick = vm::startImport,
                        ) { Text("Importer (${vm.selection.size})") }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when (access) {
                Access.None -> {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            Icons.Filled.PhotoLibrary,
                            "Accès à la galerie nécessaire",
                            "L'appli doit lire vos photos et vidéos pour que vous puissiez choisir celles à importer.",
                            Modifier.weight(1f, fill = false),
                        )
                        Button(onClick = { permissionLauncher.launch(mediaPermissions()) }) { Text("Autoriser l'accès") }
                    }
                    return@Column
                }
                Access.Partial -> {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Accès limité aux médias choisis.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { permissionLauncher.launch(mediaPermissions()) }) { Text("En choisir d'autres") }
                        }
                    }
                }
                Access.Full -> Unit
            }

            if (vm.albums.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = vm.album == null, onClick = { vm.album = null }, label = { Text("Tout") })
                    vm.albums.forEach { a ->
                        FilterChip(selected = vm.album == a, onClick = { vm.album = a }, label = { Text(a) })
                    }
                }
            }

            vm.album?.let { a ->
                val n = vm.visible.size
                OutlinedButton(
                    onClick = { confirmAlbum = a },
                    enabled = n > 0 && vm.progress == null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Filled.CreateNewFolder, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Importer tout « $a » comme dossier ($n)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Box(Modifier.fillMaxSize()) {
                if (vm.visible.isEmpty() && !vm.loading) {
                    EmptyState(Icons.Filled.PhotoLibrary, "Galerie vide", "Aucune photo ni vidéo à importer.")
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(100.dp),
                    contentPadding = PaddingValues(4.dp),
                ) {
                    items(vm.visible, key = { it.uri.toString() }) { m ->
                        MediaThumb(
                            model = m.uri,
                            isVideo = m.isVideo,
                            durationMs = m.durationMs,
                            selected = m.uri in vm.selection,
                            modifier = Modifier
                                .padding(2.dp)
                                .aspectRatio(1f)
                                .clickable { vm.toggle(m) },
                        )
                    }
                }
                if (vm.loading && vm.media.isEmpty()) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
            }
        }
    }

    vm.progress?.let { (done, total) ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Copie en cours…") },
            text = {
                Column {
                    Text("$done / $total")
                    Spacer(Modifier.padding(6.dp))
                    LinearProgressIndicator(progress = { if (total == 0) 0f else done / total.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {},
        )
    }

    if (vm.scanning) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Lecture du dossier…") },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
            confirmButton = {},
        )
    }

    vm.phoneFolder?.let { pf ->
        val exists = folders.any { it.name.equals(pf.name.trim(), ignoreCase = true) }
        val videos = pf.media.count { it.isVideo }
        AlertDialog(
            onDismissRequest = { vm.phoneFolder = null },
            title = { Text("Importer « ${pf.name} » ?") },
            text = {
                Text(
                    "${pf.media.size - videos} photo(s) et $videos vidéo(s) (sous-dossiers compris) seront copiées dans " +
                        (if (exists) "le dossier « ${pf.name} » existant" else "un nouveau dossier « ${pf.name} »") +
                        ", puis supprimées du téléphone, ainsi que le dossier « ${pf.name} » lui-même." +
                        (if (pf.otherFiles > 0) "\n\n${pf.otherFiles} autre(s) fichier(s) (ni photo ni vidéo) ne seront pas touchés : le dossier sera alors gardé avec eux." else "")
                )
            },
            confirmButton = { TextButton(onClick = vm::importPhoneFolder) { Text("Importer") } },
            dismissButton = { TextButton(onClick = { vm.phoneFolder = null }) { Text("Annuler") } },
        )
    }

    confirmAlbum?.let { a ->
        val n = vm.media.count { it.album == a }
        val exists = folders.any { it.name.equals(a.trim(), ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { confirmAlbum = null },
            title = { Text("Importer « $a » ?") },
            text = {
                Text(
                    "$n élément(s) seront copiés dans " +
                        (if (exists) "le dossier « $a » existant" else "un nouveau dossier « $a »") +
                        ", puis retirés de la galerie."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmAlbum = null; vm.importAlbum(a) }) { Text("Importer") }
            },
            dismissButton = { TextButton(onClick = { confirmAlbum = null }) { Text("Annuler") } },
        )
    }

    if (pickingFolder) {
        FolderPickerDialog(
            title = "Ranger dans…",
            folders = folders,
            onDismiss = { pickingFolder = false },
            onCreate = { name -> pickingFolder = false; vm.createFolder(name) },
            onPick = { id -> pickingFolder = false; vm.folderId = id },
        )
    }
}
