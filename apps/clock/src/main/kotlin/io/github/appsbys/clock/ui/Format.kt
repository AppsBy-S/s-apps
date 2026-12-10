package io.github.appsbys.clock.ui

import java.util.Locale

/** 1:02:03 or 02:03 */
fun formatCountdown(ms: Long): String {
    val totalSeconds = (ms + 999) / 1000 // round up so the timer never shows 0 while running
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.ROOT, "%02d:%02d", m, s)
}

/** 1:02:03.45 or 02:03.45 */
fun formatStopwatch(ms: Long): String {
    val h = ms / 3_600_000
    val m = (ms % 3_600_000) / 60_000
    val s = (ms % 60_000) / 1000
    val cs = (ms % 1000) / 10
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d.%02d", h, m, s, cs)
    else String.format(Locale.ROOT, "%02d:%02d.%02d", m, s, cs)
}
