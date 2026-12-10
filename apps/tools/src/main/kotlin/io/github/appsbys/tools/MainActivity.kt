package io.github.appsbys.tools

import android.os.Bundle
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.appsbys.core.design.SAppsTheme
import io.github.appsbys.tools.ui.ToolsApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Long-pressing the Quick Settings tile lands here: open the flashlight directly.
        val fromTile = intent?.action == TileService.ACTION_QS_TILE_PREFERENCES
        setContent {
            SAppsTheme {
                ToolsApp(openFlashlight = fromTile)
            }
        }
    }
}
