package io.github.appsbys.gallery

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.appsbys.core.design.SAppsTheme
import io.github.appsbys.gallery.data.MediaRepository
import io.github.appsbys.gallery.data.rememberMediaActions
import io.github.appsbys.gallery.viewer.ViewerMode
import io.github.appsbys.gallery.viewer.ViewerScreen

/** Shows one image or video that another app asked us to open. */
class ViewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        if (uri == null) {
            finish()
            return
        }
        val item = MediaRepository.external(this, uri, intent.type)
        enableEdgeToEdge()
        setContent {
            SAppsTheme {
                val actions = rememberMediaActions { }
                ViewerScreen(
                    items = listOf(item),
                    startId = item.id,
                    mode = ViewerMode.External,
                    actions = actions,
                    onClose = { finish() },
                )
            }
        }
    }
}
