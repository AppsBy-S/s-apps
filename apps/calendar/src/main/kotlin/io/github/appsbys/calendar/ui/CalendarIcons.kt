package io.github.appsbys.calendar.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarViewDay
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Icons used by Calendar. Same style as SIcons (outlined); kept local while other
 * apps are being added, can move to core-design later.
 */
object CalendarIcons {
    val Add: ImageVector = Icons.Outlined.Add
    val Back: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack
    val Calendar: ImageVector = Icons.Outlined.Event
    val Check: ImageVector = Icons.Outlined.Check
    val Close: ImageVector = Icons.Outlined.Close
    val Color: ImageVector = Icons.Outlined.Palette
    val Delete: ImageVector = Icons.Outlined.Delete
    val Description: ImageVector = Icons.AutoMirrored.Outlined.Notes
    val Dropdown: ImageVector = Icons.Outlined.ArrowDropDown
    val Edit: ImageVector = Icons.Outlined.Edit
    val Export: ImageVector = Icons.Outlined.FileUpload
    val Import: ImageVector = Icons.Outlined.FileDownload
    val Location: ImageVector = Icons.Outlined.Place
    val Menu: ImageVector = Icons.Outlined.Menu
    val Reminder: ImageVector = Icons.Outlined.NotificationsNone
    val Repeat: ImageVector = Icons.Outlined.Repeat
    val Share: ImageVector = Icons.Outlined.Share
    val Time: ImageVector = Icons.Outlined.Schedule
    val ViewAgenda: ImageVector = Icons.Outlined.ViewAgenda
    val ViewDay: ImageVector = Icons.Outlined.CalendarViewDay
    val ViewMonth: ImageVector = Icons.Outlined.CalendarMonth
    val ViewWeek: ImageVector = Icons.Outlined.CalendarViewWeek
}
