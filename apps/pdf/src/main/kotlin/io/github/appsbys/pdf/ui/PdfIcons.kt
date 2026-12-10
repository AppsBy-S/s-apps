package io.github.appsbys.pdf.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pageview
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.ui.graphics.vector.ImageVector

/** PDF-specific icons. Generic ones can move to core-design's SIcons later. */
object PdfIcons {
    val Back: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack
    val Open: ImageVector = Icons.Outlined.FolderOpen
    val Pdf: ImageVector = Icons.Outlined.PictureAsPdf
    val Remove: ImageVector = Icons.Outlined.Close
    val ClearAll: ImageVector = Icons.Outlined.DeleteSweep
    val Share: ImageVector = Icons.Outlined.Share
    val GoToPage: ImageVector = Icons.Outlined.Pageview
    val Lock: ImageVector = Icons.Outlined.Lock
}
