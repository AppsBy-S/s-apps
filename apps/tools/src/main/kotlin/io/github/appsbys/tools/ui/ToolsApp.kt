package io.github.appsbys.tools.ui

import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import io.github.appsbys.tools.R
import io.github.appsbys.tools.ToolsPrefs
import io.github.appsbys.tools.compass.CompassScreen
import io.github.appsbys.tools.flashlight.FlashlightScreen
import io.github.appsbys.tools.level.LevelScreen

private enum class Tool(@StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    Flashlight(R.string.tab_flashlight, ToolsIcons.Flashlight, ToolsIcons.FlashlightSelected),
    Compass(R.string.tab_compass, ToolsIcons.Compass, ToolsIcons.CompassSelected),
    Level(R.string.tab_level, ToolsIcons.Level, ToolsIcons.LevelSelected),
}

@Composable
fun ToolsApp(openFlashlight: Boolean) {
    val context = LocalContext.current
    val prefs = remember { ToolsPrefs.of(context) }
    var tool by rememberSaveable {
        mutableStateOf(
            if (openFlashlight) {
                Tool.Flashlight
            } else {
                Tool.entries.getOrNull(prefs.getInt(ToolsPrefs.KEY_LAST_TOOL, 0)) ?: Tool.Flashlight
            },
        )
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tool.entries.forEach { item ->
                    val selected = item == tool
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            tool = item
                            prefs.edit { putInt(ToolsPrefs.KEY_LAST_TOOL, item.ordinal) }
                        },
                        icon = { Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
    ) { padding ->
        Crossfade(targetState = tool, modifier = Modifier.padding(padding), label = "tool") { current ->
            when (current) {
                Tool.Flashlight -> FlashlightScreen()
                Tool.Compass -> CompassScreen()
                Tool.Level -> LevelScreen()
            }
        }
    }
}
