package io.github.appsbys.calendar

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.appsbys.calendar.ui.CalendarApp
import io.github.appsbys.calendar.ui.CalendarViewModel
import io.github.appsbys.core.design.SAppsTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CalendarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) viewModel.handleIntent(intent)
        setContent {
            SAppsTheme {
                CalendarApp(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIntent(intent)
    }

    companion object {
        const val ACTION_SHOW_EVENT = "io.github.appsbys.calendar.SHOW_EVENT"
        const val EXTRA_EVENT_ID = "eventId"
        const val EXTRA_BEGIN = "begin"
        const val EXTRA_END = "end"
    }
}
