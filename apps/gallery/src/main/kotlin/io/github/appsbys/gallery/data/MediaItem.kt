package io.github.appsbys.gallery.data

import android.net.Uri

/** One photo or video from MediaStore. */
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val mimeType: String,
    val name: String,
    val bucketId: String,
    /** Folder name, or null for files in the storage root. */
    val bucketName: String?,
    /** Milliseconds since epoch: when it was taken, or modified if unknown. */
    val dateMs: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
)

/** A folder that contains media. [cover] is its most recent item. */
data class Album(
    val id: String,
    val name: String?,
    val cover: MediaItem,
    val count: Int,
)
