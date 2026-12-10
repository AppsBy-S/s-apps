package io.github.appsbys.calendar.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

data class CalendarInfo(
    val id: Long,
    val name: String,
    val color: Int,
    val accountName: String,
    val accountType: String,
    val writable: Boolean,
    /** A calendar this app created on the device, so it can be renamed, recolored and deleted. */
    val ownedLocal: Boolean,
)

/** One occurrence of an event (a row of CalendarContract.Instances). */
data class Occurrence(
    val eventId: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val color: Int,
    val location: String,
    val calendarId: Long,
    val recurring: Boolean,
) {
    /** All-day events and anything 24 h or longer go in the all-day lane of the day and week views. */
    val spansDays: Boolean get() = allDay || end - begin >= Ics.DAY

    fun firstDay(zone: ZoneId): LocalDate =
        if (allDay) utcDate(begin) else Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()

    fun lastDay(zone: ZoneId): LocalDate {
        val last = if (allDay) utcDate(end).minusDays(1)
        else Instant.ofEpochMilli(maxOf(begin, end - 1)).atZone(zone).toLocalDate()
        val first = firstDay(zone)
        return if (last.isBefore(first)) first else last
    }

    fun covers(day: LocalDate, zone: ZoneId) = !day.isBefore(firstDay(zone)) && !day.isAfter(lastDay(zone))
}

fun utcDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

enum class Repeat(val rrule: String?) {
    None(null), Daily("FREQ=DAILY"), Weekly("FREQ=WEEKLY"), Monthly("FREQ=MONTHLY"), Yearly("FREQ=YEARLY"), Custom(null);

    companion object {
        /** Simple rules map to an option; anything with extra parts (BYDAY, COUNT, ...) is Custom. */
        fun of(rrule: String?): Repeat {
            if (rrule.isNullOrBlank()) return None
            val parts = rrule.split(';').filter { it.isNotBlank() }.associate {
                it.substringBefore('=').uppercase() to it.substringAfter('=').uppercase()
            }
            if (parts.keys.any { it != "FREQ" && it != "WKST" }) return Custom
            return entries.firstOrNull { it.rrule == "FREQ=${parts["FREQ"]}" } ?: Custom
        }
    }
}

/**
 * An event as shown in the editor and detail screens. For all-day events [start] and [end]
 * are at midnight and [end] is the last day (inclusive), as the user sees it.
 */
data class EventData(
    val id: Long?,
    val calendarId: Long,
    val title: String,
    val description: String,
    val location: String,
    val allDay: Boolean,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val rrule: String?,
    /** Own color, or null to use the calendar's. */
    val color: Int?,
    val reminders: List<Int>,
    val uid: String? = null,
    val exdate: String? = null,
)
