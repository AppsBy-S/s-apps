package io.github.appsbys.recorder.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Icons used by Recorder. Same style as SIcons (outlined); kept local while other apps
 * are being added, can move to core-design later.
 */
internal object RecorderIcons {
    val Delete: ImageVector = Icons.Outlined.Delete
    val Mic: ImageVector = Icons.Outlined.Mic
    val More: ImageVector = Icons.Outlined.MoreVert
    val Pause: ImageVector = Icons.Outlined.Pause
    val Play: ImageVector = Icons.Outlined.PlayArrow
    val Rename: ImageVector = Icons.Outlined.Edit
    val Share: ImageVector = Icons.Outlined.Share
    val Stop: ImageVector = Icons.Outlined.Stop
}
