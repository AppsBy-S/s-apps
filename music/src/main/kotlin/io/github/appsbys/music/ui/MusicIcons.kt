package io.github.appsbys.music.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.filled.Album as AlbumFilled
import androidx.compose.material.icons.filled.Folder as FolderFilled
import androidx.compose.material.icons.filled.MusicNote as MusicNoteFilled
import androidx.compose.material.icons.filled.Person as PersonFilled
import androidx.compose.ui.graphics.vector.ImageVector

/** Music-specific icons. Generic ones can move to core-design's SIcons later. */
object MusicIcons {
    val Songs: ImageVector = Icons.Outlined.MusicNote
    val SongsSelected: ImageVector = Icons.Filled.MusicNoteFilled
    val Albums: ImageVector = Icons.Outlined.Album
    val AlbumsSelected: ImageVector = Icons.Filled.AlbumFilled
    val Artists: ImageVector = Icons.Outlined.Person
    val ArtistsSelected: ImageVector = Icons.Filled.PersonFilled
    val Folders: ImageVector = Icons.Outlined.Folder
    val FoldersSelected: ImageVector = Icons.Filled.FolderFilled
    val Note: ImageVector = Icons.Outlined.MusicNote

    val Play: ImageVector = Icons.Filled.PlayArrow
    val Pause: ImageVector = Icons.Filled.Pause
    val Next: ImageVector = Icons.Filled.SkipNext
    val Previous: ImageVector = Icons.Filled.SkipPrevious
    val Shuffle: ImageVector = Icons.Filled.Shuffle
    val Repeat: ImageVector = Icons.Filled.Repeat
    val RepeatOne: ImageVector = Icons.Filled.RepeatOne
    val Queue: ImageVector = Icons.AutoMirrored.Filled.QueueMusic

    val Back: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack
    val Collapse: ImageVector = Icons.Outlined.KeyboardArrowDown
    val Search: ImageVector = Icons.Outlined.Search
    val Close: ImageVector = Icons.Outlined.Close
    val More: ImageVector = Icons.Outlined.MoreVert
    val PlayNext: ImageVector = Icons.AutoMirrored.Outlined.PlaylistPlay
    val AddToQueue: ImageVector = Icons.AutoMirrored.Outlined.PlaylistAdd
}
