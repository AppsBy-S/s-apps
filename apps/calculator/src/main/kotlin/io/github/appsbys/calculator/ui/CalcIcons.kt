package io.github.appsbys.calculator.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.appsbys.core.design.SIcons

/** Icons used by this app. Kept local so parallel app work doesn't clash in core-design's SIcons. */
object CalcIcons {
    val Backspace: ImageVector = SIcons.Backspace
    val ClearHistory: ImageVector = Icons.Outlined.DeleteSweep
    val Copy: ImageVector = Icons.Outlined.ContentCopy
    val History: ImageVector = Icons.Outlined.History
    val More: ImageVector = Icons.Outlined.MoreVert
    val Paste: ImageVector = Icons.Outlined.ContentPaste
    val Scientific: ImageVector = Icons.Outlined.Functions
}
