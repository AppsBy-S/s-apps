package io.github.appsbys.recorder.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore

/** A saved recording in the shared "Recordings" folder. */
data class Recording(
    val id: Long,
    val uri: Uri,
    /** File name without the .m4a extension. */
    val name: String,
    val dateMs: Long,
    val durationMs: Long,
    val sizeBytes: Long,
)

/**
 * Recordings are stored through MediaStore in the public `Recordings/` folder, so other apps
 * (Files, music players) can see them and they survive uninstalling the app.
 * Files created by this app can be listed, renamed and deleted without any storage permission.
 */
object RecordingsStore {
    val collection: Uri = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val relativePath = Environment.DIRECTORY_RECORDINGS + "/"
    const val MIME_TYPE = "audio/mp4"
    const val EXTENSION = ".m4a"

    fun query(context: Context): List<Recording> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.SIZE,
        )
        // Without storage permissions MediaStore only returns files this app created.
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val args = arrayOf(relativePath)
        val sort = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        val result = mutableListOf<Recording>()
        context.contentResolver.query(collection, projection, selection, args, sort)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val dateCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val durCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
            val sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)
                var duration = c.getLong(durCol)
                // The media scanner may not have filled in the duration yet.
                if (duration <= 0) duration = readDuration(context, uri)
                result += Recording(
                    id = id,
                    uri = uri,
                    name = c.getString(nameCol).orEmpty().removeSuffix(EXTENSION),
                    dateMs = c.getLong(dateCol) * 1000,
                    durationMs = duration,
                    sizeBytes = c.getLong(sizeCol),
                )
            }
        }
        return result
    }

    private fun readDuration(context: Context, uri: Uri): Long = try {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }
    } catch (e: Exception) {
        0L
    }

    /** Creates a hidden (pending) entry to record into. Call [publish] or [discard] afterwards. */
    fun createPending(context: Context, name: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name + EXTENSION)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return context.contentResolver.insert(collection, values)
    }

    fun publish(context: Context, uri: Uri) {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        context.contentResolver.update(uri, values, null, null)
    }

    fun discard(context: Context, uri: Uri) {
        try {
            context.contentResolver.delete(uri, null, null)
        } catch (e: Exception) {
            // Pending files are cleaned up by the system after a while anyway.
        }
    }

    fun rename(context: Context, recording: Recording, newName: String): Boolean = try {
        val clean = newName.trim().removeSuffix(EXTENSION).replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (clean.isEmpty()) {
            false
        } else {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, clean + EXTENSION) }
            context.contentResolver.update(recording.uri, values, null, null) > 0
        }
    } catch (e: Exception) {
        false
    }

    fun delete(context: Context, recording: Recording): Boolean = try {
        context.contentResolver.delete(recording.uri, null, null) > 0
    } catch (e: Exception) {
        false
    }
}
