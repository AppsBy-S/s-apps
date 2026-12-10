package io.github.appsbys.tools.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.ExploreOff
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.ui.graphics.vector.ImageVector

/** Icons used by this app. Kept local so parallel app work doesn't clash in core-design's SIcons. */
object ToolsIcons {
    val Flashlight: ImageVector = Icons.Outlined.FlashlightOn
    val FlashlightSelected: ImageVector = Icons.Filled.FlashlightOn
    val FlashlightOn: ImageVector = Icons.Filled.FlashlightOn
    val FlashlightOff: ImageVector = Icons.Outlined.FlashlightOff
    val Compass: ImageVector = Icons.Outlined.Explore
    val CompassSelected: ImageVector = Icons.Filled.Explore
    val CompassOff: ImageVector = Icons.Outlined.ExploreOff
    val Level: ImageVector = Icons.Outlined.Straighten
    val LevelSelected: ImageVector = Icons.Filled.Straighten
    val BrightnessLow: ImageVector = Icons.Outlined.BrightnessLow
    val BrightnessHigh: ImageVector = Icons.Outlined.BrightnessHigh
    val Add: ImageVector = Icons.Outlined.Add
    val Calibrate: ImageVector = Icons.Outlined.GpsFixed
    val Reset: ImageVector = Icons.Outlined.RestartAlt
    val Warning: ImageVector = Icons.Outlined.WarningAmber
}
