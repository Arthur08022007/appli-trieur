package com.applitrieur.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.applitrieur.app.data.Folder
import com.applitrieur.app.data.normalizeUrl
import java.io.File

/** Vignette carrée d'une photo/vidéo, avec badge vidéo et coche de sélection. */
@Composable
fun MediaThumb(
    model: Any,
    isVideo: Boolean,
    durationMs: Long,
    selected: Boolean?,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (selected == true) 10.dp else 0.dp)
                .clip(RoundedCornerShape(if (selected == true) 6.dp else 0.dp)),
        )
        if (isVideo) {
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
                if (durationMs > 0) Text(formatDuration(durationMs), color = Color.White, fontSize = 11.sp)
            }
        }
        SelectionMark(selected)
    }
}

/** Vignette carrée d'un lien : favicon du site (ou icône de lien à défaut) et nom. */
@Composable
fun LinkThumb(icon: File?, name: String, selected: Boolean?, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Column(
            Modifier.fillMaxSize().padding(if (selected == true) 12.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (icon != null) {
                    AsyncImage(icon, null, contentScale = ContentScale.Fit, modifier = Modifier.size(48.dp))
                } else {
                    Icon(Icons.Filled.Link, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                name,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SelectionMark(selected)
    }
}

/** Coche de sélection ; rien si [selected] est null (pas de sélection en cours). */
@Composable
private fun BoxScope.SelectionMark(selected: Boolean?) {
    if (selected == null) return
    Icon(
        if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
        contentDescription = null,
        tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(4.dp)
            .then(if (selected) Modifier.background(Color.White, RoundedCornerShape(50)) else Modifier),
    )
}

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    else "%d:%02d".format(s / 60, s % 60)
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f Go".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f Mo".format(bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> "%.0f Ko".format(bytes / (1L shl 10).toDouble())
    else -> "$bytes o"
}

/** Saisie d'un nom de dossier (création ou renommage). */
@Composable
fun NameDialog(
    title: String,
    initial: String = "",
    confirmLabel: String = "OK",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Nom") },
            )
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()) }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Saisie d'un lien ; [onConfirm] reçoit une adresse valide et un nom éventuellement vide. */
@Composable
fun LinkDialog(onDismiss: () -> Unit, onConfirm: (url: String, name: String) -> Unit) {
    var address by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    val url = normalizeUrl(address)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter un lien") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    singleLine = true,
                    label = { Text("Adresse du site") },
                    placeholder = { Text("exemple.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Nom (facultatif)") },
                )
            }
        },
        confirmButton = {
            TextButton(enabled = url != null, onClick = { url?.let { onConfirm(it, name) } }) { Text("Ajouter") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Choix d'un dossier de destination (ou création d'un nouveau). */
@Composable
fun FolderPickerDialog(
    title: String,
    folders: List<Folder>,
    excludeId: Long? = null,
    excludeUnsorted: Boolean = false,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
    onPick: (Long?) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NameDialog(
            title = "Nouveau dossier",
            confirmLabel = "Créer",
            onDismiss = { creating = false },
            onConfirm = { creating = false; onCreate(it) },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn {
                item {
                    PickerRow(Icons.Filled.CreateNewFolder, "Nouveau dossier…") { creating = true }
                }
                if (!excludeUnsorted) {
                    item { PickerRow(Icons.Filled.FolderOff, "Non classés") { onPick(null) } }
                }
                items(folders.filter { it.id != excludeId }, key = { it.id }) { f ->
                    PickerRow(Icons.Filled.Folder, f.name) { onPick(f.id) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun PickerRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Écran vide avec un message centré. */
@Composable
fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.padding(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.padding(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
