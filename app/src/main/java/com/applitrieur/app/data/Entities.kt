package com.applitrieur.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Dossier / catégorie créé par l'utilisateur. */
@Entity(tableName = "folders")
data class Folder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** Média choisi comme couverture ; null = le plus récent du dossier. */
    val coverMediaId: Long? = null,
)

/**
 * Photo ou vidéo stockée dans l'espace privé de l'appli (filesDir/vault).
 * [folderId] null = « Non classés ».
 */
@Entity(tableName = "media", indices = [Index("folderId")])
data class MediaItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Nom du fichier dans filesDir/vault. */
    val fileName: String,
    /** Nom d'origine dans la galerie (utilisé lors d'une restauration). */
    val originalName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val durationMs: Long,
    /** Date de prise de vue (ms), ou date d'ajout à défaut. */
    val dateTaken: Long,
    val importedAt: Long = System.currentTimeMillis(),
    val folderId: Long?,
)

/** Dossier avec son nombre d'éléments et sa vignette de couverture. */
data class FolderWithStats(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val count: Int,
    val coverFile: String?,
)
