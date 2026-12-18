package com.applitrieur.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.applitrieur.app.data.Totals
import com.applitrieur.app.data.VaultRepository
import com.applitrieur.app.ui.components.formatSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(repo: VaultRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val totals by repo.totals.collectAsStateWithLifecycle(Totals(0, 0))
    var canManage by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        canManage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(context)
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Réglages") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Section("Stockage") {
                Text("${totals.n} élément(s) dans l'appli, ${formatSize(totals.bytes)} au total.")
                Text(
                    "Les fichiers sont dans l'espace privé de l'appli : ni la galerie ni les autres applis ne les voient.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Section("Retrait de la galerie sans confirmation") {
                    Text(
                        if (canManage) {
                            "Activé : les originaux sont retirés de la galerie sans fenêtre de confirmation."
                        } else {
                            "Par défaut, Android demande de confirmer chaque retrait de la galerie. " +
                                "Avec l'accès « Gestion des médias », cette étape est sautée."
                        },
                    )
                    Button(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:${context.packageName}")),
                        )
                    }) { Text(if (canManage) "Modifier l'accès" else "Activer l'accès") }
                }
            }

            Section("Important") {
                Text(
                    "Désinstaller l'appli ou effacer ses données supprime définitivement les photos et vidéos qu'elle contient. " +
                        "Avant de désinstaller ou de changer de téléphone, remettez-les dans la galerie " +
                        "(appui long sur les éléments, puis l'icône galerie). " +
                        "Les liens, eux, sont perdus : notez-les ailleurs.",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
