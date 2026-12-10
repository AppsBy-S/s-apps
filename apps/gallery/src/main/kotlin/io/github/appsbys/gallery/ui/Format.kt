package io.github.appsbys.gallery.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** 1:02:03 or 2:03 */
fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.ROOT, "%d:%02d", m, s)
}

private val monthFormatter = DateTimeFormatter.ofPattern("LLLL yyyy")
private val dateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

/** Month key used to group the photo grid, e.g. 202612. */
fun monthKey(ms: Long): Int {
    val date = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return date.year * 100 + date.monthValue
}

/** "December 2026", in the device language. */
fun formatMonth(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(monthFormatter.withLocale(Locale.getDefault()))
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }

/** "Dec 10, 2026, 1:35 PM", in the device language. */
fun formatDateTime(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dateTimeFormatter.withLocale(Locale.getDefault()))
