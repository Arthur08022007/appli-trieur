package com.applitrieur.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query(
        """
        SELECT f.id, f.name, f.createdAt,
            (SELECT COUNT(*) FROM media m WHERE m.folderId = f.id) AS count,
            COALESCE(
                (SELECT m.fileName FROM media m WHERE m.id = f.coverMediaId AND m.folderId = f.id),
                (SELECT m.fileName FROM media m WHERE m.folderId = f.id AND m.url IS NULL ORDER BY m.dateTaken DESC LIMIT 1)
            ) AS coverFile
        FROM folders f
        ORDER BY f.name COLLATE NOCASE
        """
    )
    fun observeWithStats(): Flow<List<FolderWithStats>>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Folder>>

    @Query("SELECT * FROM folders WHERE id = :id")
    fun observe(id: Long): Flow<Folder?>

    @Query("SELECT * FROM folders WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): Folder?

    @Insert
    suspend fun insert(folder: Folder): Long

    @Query("UPDATE folders SET coverMediaId = :mediaId WHERE id = :id")
    suspend fun setCover(id: Long, mediaId: Long?)

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE media SET folderId = NULL WHERE folderId = :id")
    suspend fun unassignMedia(id: Long)

    /** Supprime le dossier ; ses éléments repassent dans « Non classés ». */
    @Transaction
    suspend fun deleteKeepingMedia(id: Long) {
        unassignMedia(id)
        deleteById(id)
    }
}

/**
 * Ordre d'affichage dans un dossier : d'abord les liens, puis les vidéos, puis les WebM
 * et GIF, puis les photos. À type égal, du plus récent au plus ancien.
 */
const val TYPE_ORDER = """
    CASE
        WHEN url IS NOT NULL THEN -1
        WHEN mimeType IN ('video/webm', 'image/gif')
            OR LOWER(fileName) LIKE '%.webm' OR LOWER(fileName) LIKE '%.gif' THEN 1
        WHEN isVideo = 1 THEN 0
        ELSE 2
    END
"""

@Dao
interface MediaDao {
    @Query("SELECT * FROM media WHERE folderId = :folderId ORDER BY $TYPE_ORDER, dateTaken DESC, id DESC")
    fun observeInFolder(folderId: Long): Flow<List<MediaItem>>

    @Query("SELECT * FROM media WHERE folderId IS NULL ORDER BY $TYPE_ORDER, dateTaken DESC, id DESC")
    fun observeUnsorted(): Flow<List<MediaItem>>

    @Query("SELECT COUNT(*) FROM media WHERE folderId IS NULL")
    fun observeUnsortedCount(): Flow<Int>

    @Query("SELECT fileName FROM media WHERE folderId IS NULL AND url IS NULL ORDER BY dateTaken DESC LIMIT 1")
    fun observeUnsortedCover(): Flow<String?>

    @Query("SELECT COUNT(*) AS n, COALESCE(SUM(sizeBytes), 0) AS bytes FROM media")
    fun observeTotals(): Flow<Totals>

    @Query("SELECT * FROM media WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<MediaItem>

    @Insert
    suspend fun insert(item: MediaItem): Long

    @Query("UPDATE media SET folderId = :folderId WHERE id IN (:ids)")
    suspend fun move(ids: List<Long>, folderId: Long?)

    /** Retourne 0 si le lien a été supprimé entre-temps. */
    @Query("UPDATE media SET originalName = :name, fileName = :iconFile, sizeBytes = :iconSize WHERE id = :id")
    suspend fun updateLink(id: Long, name: String, iconFile: String, iconSize: Long): Int

    @Delete
    suspend fun delete(item: MediaItem)
}

data class Totals(val n: Int, val bytes: Long)
