package io.github.appsbys.clock.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis

/** Current [SystemClock.elapsedRealtime], refreshed every frame while [active]. */
@Composable
fun rememberElapsedRealtime(active: Boolean): State<Long> {
    val now = remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(active) {
        now.longValue = SystemClock.elapsedRealtime()
        while (active) {
            withFrameMillis { now.longValue = SystemClock.elapsedRealtime() }
        }
    }
    return now
}
