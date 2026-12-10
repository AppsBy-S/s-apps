package io.github.appsbys.files.data

import android.webkit.MimeTypeMap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.ui.graphics.vector.ImageVector
import java.io.File

private val archiveExtensions = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "zst")

fun mimeTypeOf(file: File): String {
    val ext = file.extension.lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
}

fun iconFor(entry: Entry): ImageVector {
    if (entry.isDirectory) return Icons.Outlined.Folder
    val ext = entry.file.extension.lowercase()
    val mime = mimeTypeOf(entry.file)
    return when {
        mime.startsWith("image/") -> Icons.Outlined.Image
        mime.startsWith("video/") -> Icons.Outlined.Movie
        mime.startsWith("audio/") -> Icons.Outlined.MusicNote
        mime == "application/pdf" -> Icons.Outlined.PictureAsPdf
        ext == "apk" -> Icons.Outlined.Android
        ext in archiveExtensions -> Icons.Outlined.FolderZip
        mime.startsWith("text/") || ext in setOf("md", "json", "xml", "csv", "log", "doc", "docx", "odt") -> Icons.Outlined.Description
        else -> Icons.Outlined.InsertDriveFile
    }
}
