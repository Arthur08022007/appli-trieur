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
            (SELECT m.fileName FROM media m WHERE m.folderId = f.id ORDER BY m.dateTaken DESC LIMIT 1) AS coverFile
        FROM folders f
        ORDER BY f.name COLLATE NOCASE
        """
    )
    fun observeWithStats(): Flow<List<FolderWithStats>>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Folder>>

    @Query("SELECT * FROM folders WHERE id = :id")
    fun observe(id: Long): Flow<Folder?>

    @Insert
    suspend fun insert(folder: Folder): Long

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

@Dao
interface MediaDao {
    @Query("SELECT * FROM media WHERE folderId = :folderId ORDER BY dateTaken DESC, id DESC")
    fun observeInFolder(folderId: Long): Flow<List<MediaItem>>

    @Query("SELECT * FROM media WHERE folderId IS NULL ORDER BY dateTaken DESC, id DESC")
    fun observeUnsorted(): Flow<List<MediaItem>>

    @Query("SELECT COUNT(*) FROM media WHERE folderId IS NULL")
    fun observeUnsortedCount(): Flow<Int>

    @Query("SELECT fileName FROM media WHERE folderId IS NULL ORDER BY dateTaken DESC LIMIT 1")
    fun observeUnsortedCover(): Flow<String?>

    @Query("SELECT COUNT(*) AS n, COALESCE(SUM(sizeBytes), 0) AS bytes FROM media")
    fun observeTotals(): Flow<Totals>

    @Query("SELECT * FROM media WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<MediaItem>

    @Insert
    suspend fun insert(item: MediaItem): Long

    @Query("UPDATE media SET folderId = :folderId WHERE id IN (:ids)")
    suspend fun move(ids: List<Long>, folderId: Long?)

    @Delete
    suspend fun delete(item: MediaItem)
}

data class Totals(val n: Int, val bytes: Long)
