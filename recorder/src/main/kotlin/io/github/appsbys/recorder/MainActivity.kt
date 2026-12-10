package io.github.appsbys.recorder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.appsbys.core.design.SAppsTheme
import io.github.appsbys.recorder.ui.RecorderScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SAppsTheme {
                RecorderScreen()
            }
        }
    }
}
