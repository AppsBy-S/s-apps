package io.github.appsbys.files

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.appsbys.core.design.SAppsTheme
import io.github.appsbys.files.ui.FilesApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SAppsTheme {
                FilesApp()
            }
        }
    }
}
