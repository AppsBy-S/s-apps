package io.github.appsbys.clock

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import io.github.appsbys.clock.alarms.AlarmScheduler
import io.github.appsbys.clock.ui.ClockApp
import io.github.appsbys.core.design.SAppsTheme

class MainActivity : ComponentActivity() {

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            // Cheap safety net in case a system event was missed.
            AlarmScheduler.rescheduleAll(this)
        }
        setContent {
            SAppsTheme {
                ClockApp()
            }
        }
    }
}
