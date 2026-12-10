package io.github.appsbys.files.data

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import io.github.appsbys.files.R
import java.io.File

/** A mounted storage: internal storage, an SD card or a USB drive. */
data class Volume(val label: String, val root: File, val removable: Boolean) {
    fun contains(file: File): Boolean =
        file.path == root.path || file.path.startsWith(root.path + File.separator)
}

fun loadVolumes(context: Context): List<Volume> {
    val storage = context.getSystemService(StorageManager::class.java)
    val volumes = storage.storageVolumes
        .filter { it.state == Environment.MEDIA_MOUNTED && it.directory != null }
        .sortedBy { !it.isPrimary }
        .map { v ->
            Volume(
                label = if (v.isPrimary) context.getString(R.string.internal_storage) else v.getDescription(context),
                root = v.directory!!,
                removable = v.isRemovable,
            )
        }
    return volumes.ifEmpty {
        @Suppress("DEPRECATION")
        listOf(Volume(context.getString(R.string.internal_storage), Environment.getExternalStorageDirectory(), false))
    }
}
