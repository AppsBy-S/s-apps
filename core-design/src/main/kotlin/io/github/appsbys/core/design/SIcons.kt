package io.github.appsbys.core.design

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.filled.Alarm as AlarmFilled
import androidx.compose.material.icons.filled.HourglassEmpty as HourglassFilled
import androidx.compose.material.icons.filled.Timer as TimerFilled
import androidx.compose.ui.graphics.vector.ImageVector

/** Single icon set shared by all apps, so the whole ecosystem looks consistent. */
object SIcons {
    val Add: ImageVector = Icons.Outlined.Add
    val Alarm: ImageVector = Icons.Outlined.Alarm
    val AlarmSelected: ImageVector = Icons.Filled.AlarmFilled
    val Backspace: ImageVector = Icons.AutoMirrored.Outlined.Backspace
    val Delete: ImageVector = Icons.Outlined.Delete
    val Lap: ImageVector = Icons.Outlined.Flag
    val Timer: ImageVector = Icons.Outlined.HourglassEmpty
    val TimerSelected: ImageVector = Icons.Filled.HourglassFilled
    val Stopwatch: ImageVector = Icons.Outlined.Timer
    val StopwatchSelected: ImageVector = Icons.Filled.TimerFilled
    val Pause: ImageVector = Icons.Outlined.Pause
    val Play: ImageVector = Icons.Outlined.PlayArrow
    val Reset: ImageVector = Icons.Outlined.Refresh
    val Snooze: ImageVector = Icons.Outlined.Snooze
    val Stop: ImageVector = Icons.Outlined.Stop
}
