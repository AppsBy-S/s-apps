package io.github.appsbys.notes.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.filled.PushPin as PushPinFilled
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Icons used by Notes. Same style as SIcons (outlined, filled when selected);
 * kept local while other apps are being added, can move to core-design later.
 */
internal object NotesIcons {
    val Add: ImageVector = Icons.Outlined.Add
    val Back: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack
    val Clear: ImageVector = Icons.Outlined.Close
    val Delete: ImageVector = Icons.Outlined.Delete
    val Grid: ImageVector = Icons.Outlined.GridView
    val List: ImageVector = Icons.Outlined.ViewAgenda
    val More: ImageVector = Icons.Outlined.MoreVert
    val Pin: ImageVector = Icons.Outlined.PushPin
    val Pinned: ImageVector = Icons.Filled.PushPinFilled
    val Search: ImageVector = Icons.Outlined.Search
    val Share: ImageVector = Icons.Outlined.Share
}
