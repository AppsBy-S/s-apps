package io.github.appsbys.gallery.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhotoLibrary as PhotoLibraryFilled
import androidx.compose.material.icons.filled.Photo as PhotoFilled
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.ui.graphics.vector.ImageVector

/** Gallery-specific icons. Generic ones can move to core-design's SIcons later. */
object GalleryIcons {
    val Back: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack
    val Photos: ImageVector = Icons.Outlined.Photo
    val PhotosSelected: ImageVector = Icons.Filled.PhotoFilled
    val Albums: ImageVector = Icons.Outlined.PhotoLibrary
    val AlbumsSelected: ImageVector = Icons.Filled.PhotoLibraryFilled
    val Play: ImageVector = Icons.Filled.PlayArrow
    val Share: ImageVector = Icons.Outlined.Share
    val Delete: ImageVector = Icons.Outlined.Delete
    val DeleteForever: ImageVector = Icons.Outlined.DeleteForever
    val Restore: ImageVector = Icons.Outlined.RestoreFromTrash
    val Info: ImageVector = Icons.Outlined.Info
    val Close: ImageVector = Icons.Outlined.Close
    val SelectAll: ImageVector = Icons.Outlined.SelectAll
    val Checked: ImageVector = Icons.Filled.CheckCircle
    val Unchecked: ImageVector = Icons.Outlined.RadioButtonUnchecked
    val Broken: ImageVector = Icons.Outlined.BrokenImage
}
