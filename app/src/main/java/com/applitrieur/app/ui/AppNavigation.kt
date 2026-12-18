package com.applitrieur.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.applitrieur.app.TrieurApp
import com.applitrieur.app.ui.folder.FolderScreen
import com.applitrieur.app.ui.home.HomeScreen
import com.applitrieur.app.ui.importer.ImportScreen
import com.applitrieur.app.ui.settings.SettingsScreen
import com.applitrieur.app.ui.viewer.ViewerScreen

/** Identifiant de route pour « Non classés ». */
const val UNSORTED = -1L

fun Long?.toRouteId(): Long = this ?: UNSORTED
fun Long.toFolderId(): Long? = if (this == UNSORTED) null else this

@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    val app = LocalContext.current.applicationContext as TrieurApp
    val repo = app.repository

    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                repo = repo,
                onOpenFolder = { nav.navigate("folder/${it.toRouteId()}") },
                onImport = { nav.navigate("import/$UNSORTED") },
                onSettings = { nav.navigate("settings") },
            )
        }
        composable(
            "folder/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments!!.getLong("id").toFolderId()
            FolderScreen(
                repo = repo,
                folderId = id,
                onBack = { nav.popBackStack() },
                onImport = { nav.navigate("import/${id.toRouteId()}") },
                onOpen = { mediaId -> nav.navigate("viewer/${id.toRouteId()}/$mediaId") },
            )
        }
        composable(
            "import/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            ImportScreen(
                repo = repo,
                source = app.deviceMedia,
                initialFolderId = entry.arguments!!.getLong("id").toFolderId(),
                onDone = { nav.popBackStack() },
            )
        }
        composable(
            "viewer/{folder}/{media}",
            arguments = listOf(
                navArgument("folder") { type = NavType.LongType },
                navArgument("media") { type = NavType.LongType },
            ),
        ) { entry ->
            ViewerScreen(
                repo = repo,
                folderId = entry.arguments!!.getLong("folder").toFolderId(),
                startMediaId = entry.arguments!!.getLong("media"),
                onBack = { nav.popBackStack() },
            )
        }
        composable("settings") {
            SettingsScreen(repo = repo, onBack = { nav.popBackStack() })
        }
    }
}
