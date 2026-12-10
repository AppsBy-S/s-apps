package io.github.appsbys.gallery.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import android.provider.MediaStore.MediaColumns
import android.provider.OpenableColumns

/** Reads photos and videos from MediaStore. All functions block: call them off the main thread. */
object MediaRepository {

    /** Observe this URI to be told about any media change. */
    val filesUri: Uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

    private val projection = arrayOf(
        FileColumns._ID,
        FileColumns.MEDIA_TYPE,
        MediaColumns.MIME_TYPE,
        MediaColumns.DISPLAY_NAME,
        MediaColumns.BUCKET_ID,
        MediaColumns.BUCKET_DISPLAY_NAME,
        MediaColumns.DATE_TAKEN,
        MediaColumns.DATE_MODIFIED,
        MediaColumns.DURATION,
        MediaColumns.WIDTH,
        MediaColumns.HEIGHT,
        MediaColumns.SIZE,
    )

    /** All photos and videos, newest first. With [trashed], only items in the trash. */
    fun query(context: Context, trashed: Boolean): List<MediaItem> {
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${FileColumns.MEDIA_TYPE} IN (?, ?)")
            putStringArray(
                ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                arrayOf(
                    FileColumns.MEDIA_TYPE_IMAGE.toString(),
                    FileColumns.MEDIA_TYPE_VIDEO.toString(),
                ),
            )
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, if (trashed) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE)
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
        }
        val result = ArrayList<MediaItem>()
        val cursor = runCatching { context.contentResolver.query(filesUri, projection, args, null) }.getOrNull()
        cursor?.use { c ->
            val idCol = c.getColumnIndexOrThrow(FileColumns._ID)
            val typeCol = c.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
            val mimeCol = c.getColumnIndexOrThrow(MediaColumns.MIME_TYPE)
            val nameCol = c.getColumnIndexOrThrow(MediaColumns.DISPLAY_NAME)
            val bucketIdCol = c.getColumnIndexOrThrow(MediaColumns.BUCKET_ID)
            val bucketNameCol = c.getColumnIndexOrThrow(MediaColumns.BUCKET_DISPLAY_NAME)
            val takenCol = c.getColumnIndexOrThrow(MediaColumns.DATE_TAKEN)
            val modifiedCol = c.getColumnIndexOrThrow(MediaColumns.DATE_MODIFIED)
            val durationCol = c.getColumnIndexOrThrow(MediaColumns.DURATION)
            val widthCol = c.getColumnIndexOrThrow(MediaColumns.WIDTH)
            val heightCol = c.getColumnIndexOrThrow(MediaColumns.HEIGHT)
            val sizeCol = c.getColumnIndexOrThrow(MediaColumns.SIZE)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val isVideo = c.getInt(typeCol) == FileColumns.MEDIA_TYPE_VIDEO
                val base = if (isVideo) {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val taken = if (c.isNull(takenCol)) 0L else c.getLong(takenCol)
                result += MediaItem(
                    id = id,
                    uri = ContentUris.withAppendedId(base, id),
                    isVideo = isVideo,
                    mimeType = c.getString(mimeCol) ?: if (isVideo) "video/*" else "image/*",
                    name = c.getString(nameCol) ?: "",
                    bucketId = c.getString(bucketIdCol) ?: "",
                    bucketName = c.getString(bucketNameCol),
                    dateMs = if (taken > 0) taken else c.getLong(modifiedCol) * 1000,
                    durationMs = if (c.isNull(durationCol)) 0L else c.getLong(durationCol),
                    width = c.getInt(widthCol),
                    height = c.getInt(heightCol),
                    sizeBytes = c.getLong(sizeCol),
                )
            }
        }
        result.sortByDescending { it.dateMs }
        return result
    }

    /** Groups items (already sorted newest first) into albums, most recently updated first. */
    fun albums(items: List<MediaItem>): List<Album> =
        items.groupBy { it.bucketId }.map { (id, list) ->
            Album(id = id, name = list.first().bucketName, cover = list.first(), count = list.size)
        }

    /** Builds an item for a file another app asked us to open. */
    fun external(context: Context, uri: Uri, type: String?): MediaItem {
        val mime = type ?: context.contentResolver.getType(uri) ?: "image/*"
        var name = uri.lastPathSegment ?: ""
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        return MediaItem(
            id = 0L,
            uri = uri,
            isVideo = mime.startsWith("video/"),
            mimeType = mime,
            name = name,
            bucketId = "",
            bucketName = null,
            dateMs = 0L,
            durationMs = 0L,
            width = 0,
            height = 0,
            sizeBytes = size,
        )
    }
}
