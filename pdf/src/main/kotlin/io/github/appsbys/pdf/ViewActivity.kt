package io.github.appsbys.pdf

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.appsbys.core.design.SAppsTheme
import io.github.appsbys.pdf.ui.PdfViewModel
import io.github.appsbys.pdf.ui.ViewerScreen
import io.github.appsbys.pdf.ui.ViewerState

/** Shows a single PDF handed over by another app; back returns to that app. */
class ViewActivity : ComponentActivity() {
    private val vm: PdfViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        if (uri == null) {
            finish()
            return
        }
        // After a configuration change the ViewModel still holds the open document.
        if (vm.viewer == ViewerState.Closed) vm.open(uri)
        enableEdgeToEdge()
        setContent {
            SAppsTheme {
                ViewerScreen(
                    state = vm.viewer,
                    onBack = { finish() },
                    onPassword = vm::submitPassword,
                    onPageChanged = vm::onPageChanged,
                )
            }
        }
    }
}
