package io.github.appsbys.calendar.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import io.github.appsbys.calendar.R
import io.github.appsbys.calendar.data.Repeat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Locale-aware formatters; the time format follows the system 12/24-hour setting. */
class Formats(context: Context) {
    private val locale: Locale = Locale.getDefault()
    val is24h: Boolean = DateFormat.is24HourFormat(context)

    private fun skeleton(s: String) = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, s), locale)

    val time: DateTimeFormatter = DateTimeFormatter.ofPattern(if (is24h) "HH:mm" else "h:mm a", locale)
    val hour: DateTimeFormatter = DateTimeFormatter.ofPattern(if (is24h) "HH:mm" else "h a", locale)
    val monthYear: DateTimeFormatter = skeleton("MMMMyyyy")
    val month: DateTimeFormatter = skeleton("LLLL")
    val longDate: DateTimeFormatter = skeleton("EEEEMMMMd")
    val longDateYear: DateTimeFormatter = skeleton("EEEEMMMMdyyyy")
    val mediumDate: DateTimeFormatter = skeleton("EEEMMMd")
    val mediumDateYear: DateTimeFormatter = skeleton("EEEMMMdyyyy")
    val weekdayShort: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", locale)
    val weekdayNarrow: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEEE", locale)

    fun time(t: LocalTime): String = t.format(time)

    /** Long date, with the year only when it isn't the current one. */
    fun longDate(d: LocalDate, today: LocalDate = LocalDate.now()): String =
        d.format(if (d.year == today.year) longDate else longDateYear)

    fun mediumDate(d: LocalDate, today: LocalDate = LocalDate.now()): String =
        d.format(if (d.year == today.year) mediumDate else mediumDateYear)
}

@Composable
fun rememberFormats(): Formats {
    val context = LocalContext.current
    return remember(context) { Formats(context) }
}

/** Readable text color on top of an event color. */
fun contentColorOn(color: Color): Color = if (color.luminance() > 0.5f) Color(0xFF1B1B1B) else Color.White

/** Label of a reminder, relative to the start (timed) or to midnight of the first day (all-day). */
fun reminderLabel(context: Context, minutes: Int, allDay: Boolean, formats: Formats): String {
    val res = context.resources
    if (allDay) {
        val days = (minutes + 1439) / 1440
        val at = LocalTime.MIDNIGHT.minusMinutes((minutes % 1440).toLong())
        val time = formats.time(at)
        return if (days == 0) context.getString(R.string.reminder_on_day, time)
        else res.getQuantityString(R.plurals.reminder_days_before_at, days, days, time)
    }
    return when {
        minutes == 0 -> context.getString(R.string.reminder_at_start)
        minutes % 10080 == 0 -> res.getQuantityString(R.plurals.reminder_weeks, minutes / 10080, minutes / 10080)
        minutes % 1440 == 0 -> res.getQuantityString(R.plurals.reminder_days, minutes / 1440, minutes / 1440)
        minutes % 60 == 0 -> res.getQuantityString(R.plurals.reminder_hours, minutes / 60, minutes / 60)
        else -> res.getQuantityString(R.plurals.reminder_minutes, minutes, minutes)
    }
}

/** Choices offered when adding a reminder. */
fun reminderChoices(allDay: Boolean): List<Int> =
    if (allDay) listOf(0, 900, 420, 2340, 9540) // on the day 00:00, day before 09:00 / 17:00, 2 days before 09:00, 1 week before 09:00
    else listOf(0, 5, 10, 15, 30, 60, 120, 1440, 2880, 10080)

fun repeatLabel(context: Context, repeat: Repeat): String = context.getString(
    when (repeat) {
        Repeat.None -> R.string.repeat_none
        Repeat.Daily -> R.string.repeat_daily
        Repeat.Weekly -> R.string.repeat_weekly
        Repeat.Monthly -> R.string.repeat_monthly
        Repeat.Yearly -> R.string.repeat_yearly
        Repeat.Custom -> R.string.repeat_custom
    },
)

/** Colors offered for calendars and events. */
val EventPalette: List<Int> = listOf(
    0xFF2E7D7A.toInt(), // teal
    0xFF1E88C7.toInt(), // sky
    0xFF3F5FD8.toInt(), // blue
    0xFF7A5AF8.toInt(), // violet
    0xFFB455C9.toInt(), // orchid
    0xFFE0567A.toInt(), // rose
    0xFFE5533D.toInt(), // tomato
    0xFFF08C2E.toInt(), // tangerine
    0xFFE2B33C.toInt(), // mustard
    0xFF5A9E3A.toInt(), // green
    0xFF8D6E63.toInt(), // cocoa
    0xFF6F7A86.toInt(), // graphite
)
