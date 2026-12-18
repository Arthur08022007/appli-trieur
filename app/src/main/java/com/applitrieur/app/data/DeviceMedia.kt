package com.applitrieur.app.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Un média présent dans la galerie du téléphone (MediaStore). */
data class DeviceMedia(
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val durationMs: Long,
    val dateTaken: Long,
    val album: String,
)

/** Lit les photos et vidéos de la galerie via MediaStore. */
class DeviceMediaSource(private val context: Context) {

    suspend fun load(): List<DeviceMedia> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
        )
        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?)"
        val args = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
        )
        val sort = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        val result = mutableListOf<DeviceMedia>()
        context.contentResolver.query(collection, projection, selection, args, sort)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(projection[0])
            val typeCol = c.getColumnIndexOrThrow(projection[1])
            val nameCol = c.getColumnIndexOrThrow(projection[2])
            val mimeCol = c.getColumnIndexOrThrow(projection[3])
            val sizeCol = c.getColumnIndexOrThrow(projection[4])
            val durCol = c.getColumnIndexOrThrow(projection[5])
            val takenCol = c.getColumnIndexOrThrow(projection[6])
            val addedCol = c.getColumnIndexOrThrow(projection[7])
            val albumCol = c.getColumnIndexOrThrow(projection[8])
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val isVideo = c.getInt(typeCol) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                val base = if (isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                } else {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                }
                val taken = if (c.isNull(takenCol)) 0L else c.getLong(takenCol)
                result += DeviceMedia(
                    uri = ContentUris.withAppendedId(base, id),
                    name = c.getString(nameCol) ?: "media_$id",
                    mimeType = c.getString(mimeCol) ?: if (isVideo) "video/mp4" else "image/jpeg",
                    isVideo = isVideo,
                    sizeBytes = c.getLong(sizeCol),
                    durationMs = if (c.isNull(durCol)) 0L else c.getLong(durCol),
                    dateTaken = if (taken > 0) taken else c.getLong(addedCol) * 1000,
                    album = c.getString(albumCol) ?: "Autres",
                )
            }
        }
        result
    }
}
