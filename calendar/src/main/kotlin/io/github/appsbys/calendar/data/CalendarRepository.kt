package io.github.appsbys.calendar.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Reads and writes the system calendar database (CalendarContract).
 *
 * The profile has no Google account, so events live in calendars of a device-local
 * account owned by this app. Calendars from other apps (e.g. DAVx5) are shown too.
 */
class CalendarRepository(context: Context) {

    private val resolver = context.contentResolver
    private val zone: ZoneId get() = ZoneId.systemDefault()

    // ------------------------------------------------------------- calendars

    fun calendars(): List<CalendarInfo> {
        val projection = arrayOf(
            Calendars._ID,
            Calendars.CALENDAR_DISPLAY_NAME,
            Calendars.CALENDAR_COLOR,
            Calendars.ACCOUNT_NAME,
            Calendars.ACCOUNT_TYPE,
            Calendars.CALENDAR_ACCESS_LEVEL,
        )
        return resolver.query(Calendars.CONTENT_URI, projection, null, null, "${Calendars._ID} ASC")?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val accountName = c.getString(3).orEmpty()
                    val accountType = c.getString(4).orEmpty()
                    add(
                        CalendarInfo(
                            id = c.getLong(0),
                            name = c.getString(1)?.takeIf { it.isNotBlank() } ?: accountName,
                            color = c.getInt(2),
                            accountName = accountName,
                            accountType = accountType,
                            writable = c.getInt(5) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                            ownedLocal = accountType == CalendarContract.ACCOUNT_TYPE_LOCAL && accountName == ACCOUNT,
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    fun createCalendar(name: String, color: Int): Long? {
        val values = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, ACCOUNT)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, name)
            put(Calendars.CALENDAR_DISPLAY_NAME, name)
            put(Calendars.CALENDAR_COLOR, color)
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, ACCOUNT)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.CALENDAR_TIME_ZONE, zone.id)
            put(Calendars.ALLOWED_REMINDERS, "${Reminders.METHOD_ALERT}")
        }
        return resolver.insert(asSyncAdapter(Calendars.CONTENT_URI), values)?.let(ContentUris::parseId)
    }

    fun updateCalendar(id: Long, name: String, color: Int) {
        val values = ContentValues().apply {
            put(Calendars.NAME, name)
            put(Calendars.CALENDAR_DISPLAY_NAME, name)
            put(Calendars.CALENDAR_COLOR, color)
        }
        resolver.update(asSyncAdapter(ContentUris.withAppendedId(Calendars.CONTENT_URI, id)), values, null, null)
    }

    fun deleteCalendar(id: Long) {
        resolver.delete(asSyncAdapter(ContentUris.withAppendedId(Calendars.CONTENT_URI, id)), null, null)
    }

    private fun asSyncAdapter(uri: Uri): Uri = uri.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, ACCOUNT)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()

    // ------------------------------------------------------------- instances

    fun instances(begin: Long, end: Long): List<Occurrence> {
        val projection = arrayOf(
            Instances.EVENT_ID,
            Instances.TITLE,
            Instances.BEGIN,
            Instances.END,
            Instances.ALL_DAY,
            Instances.DISPLAY_COLOR,
            Instances.EVENT_LOCATION,
            Instances.CALENDAR_ID,
            Instances.RRULE,
        )
        val cursor = try {
            Instances.query(resolver, projection, begin, end)
        } catch (_: SecurityException) {
            null
        }
        return cursor?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Occurrence(
                            eventId = c.getLong(0),
                            title = c.getString(1).orEmpty(),
                            begin = c.getLong(2),
                            end = c.getLong(3),
                            allDay = c.getInt(4) != 0,
                            color = c.getInt(5),
                            location = c.getString(6).orEmpty(),
                            calendarId = c.getLong(7),
                            recurring = !c.getString(8).isNullOrBlank(),
                        ),
                    )
                }
            }
        }.orEmpty().sortedWith(compareBy<Occurrence>({ !it.spansDays }, { it.begin }, { -it.end }))
    }

    // ------------------------------------------------------------- events

    private val eventProjection = arrayOf(
        Events._ID,
        Events.CALENDAR_ID,
        Events.TITLE,
        Events.DESCRIPTION,
        Events.EVENT_LOCATION,
        Events.DTSTART,
        Events.DTEND,
        Events.DURATION,
        Events.ALL_DAY,
        Events.RRULE,
        Events.EVENT_COLOR,
        Events.EXDATE,
        Events.UID_2445,
        Events.EVENT_TIMEZONE,
    )

    private class Row(
        val id: Long,
        val calendarId: Long,
        val title: String,
        val description: String,
        val location: String,
        val start: Long,
        val end: Long,
        val allDay: Boolean,
        val rrule: String?,
        val color: Int?,
        val exdate: String?,
        val uid: String?,
        val timeZone: String?,
    )

    private fun readRow(c: Cursor): Row {
        val start = c.getLong(5)
        val allDay = c.getInt(8) != 0
        val end = if (!c.isNull(6) && c.getLong(6) > 0) c.getLong(6) else {
            val d = c.getString(7)?.let { Ics.parseDuration(it) }
            start + (d?.toMillis() ?: if (allDay) Ics.DAY else 3_600_000L)
        }
        return Row(
            id = c.getLong(0),
            calendarId = c.getLong(1),
            title = c.getString(2).orEmpty(),
            description = c.getString(3).orEmpty(),
            location = c.getString(4).orEmpty(),
            start = start,
            end = end,
            allDay = allDay,
            rrule = c.getString(9)?.takeIf { it.isNotBlank() },
            color = if (c.isNull(10)) null else c.getInt(10).takeIf { it != 0 },
            exdate = c.getString(11)?.takeIf { it.isNotBlank() },
            uid = c.getString(12)?.takeIf { it.isNotBlank() },
            timeZone = c.getString(13),
        )
    }

    fun event(id: Long): EventData? {
        val row = resolver.query(
            ContentUris.withAppendedId(Events.CONTENT_URI, id), eventProjection, null, null, null,
        )?.use { c -> if (c.moveToFirst()) readRow(c) else null } ?: return null
        val (start, end) = if (row.allDay) {
            val first = utcDate(row.start)
            val last = utcDate(row.end).minusDays(1).let { if (it.isBefore(first)) first else it }
            first.atStartOfDay() to last.atStartOfDay()
        } else {
            local(row.start) to local(row.end)
        }
        return EventData(
            id = row.id,
            calendarId = row.calendarId,
            title = row.title,
            description = row.description,
            location = row.location,
            allDay = row.allDay,
            start = start,
            end = end,
            rrule = row.rrule,
            color = row.color,
            reminders = reminders(id),
            uid = row.uid,
            exdate = row.exdate,
        )
    }

    private fun local(millis: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)

    fun reminders(eventId: Long): List<Int> = resolver.query(
        Reminders.CONTENT_URI,
        arrayOf(Reminders.MINUTES),
        "${Reminders.EVENT_ID}=? AND ${Reminders.METHOD} IN (${Reminders.METHOD_ALERT},${Reminders.METHOD_DEFAULT})",
        arrayOf(eventId.toString()),
        null,
    )?.use { c ->
        buildList { while (c.moveToNext()) add(c.getInt(0)) }
    }.orEmpty().map { if (it < 0) DEFAULT_REMINDER else it }.distinct().sorted()

    /** Inserts or updates [data]; returns the event id. */
    fun save(data: EventData): Long? {
        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, data.calendarId)
            put(Events.TITLE, data.title)
            put(Events.DESCRIPTION, data.description)
            put(Events.EVENT_LOCATION, data.location)
            put(Events.ALL_DAY, if (data.allDay) 1 else 0)
            val start: Long
            val end: Long
            if (data.allDay) {
                start = data.start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                val last = maxOf(data.end.toLocalDate(), data.start.toLocalDate())
                end = last.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                put(Events.EVENT_TIMEZONE, "UTC")
            } else {
                start = data.start.atZone(zone).toInstant().toEpochMilli()
                end = maxOf(start, data.end.atZone(zone).toInstant().toEpochMilli())
                put(Events.EVENT_TIMEZONE, zone.id)
            }
            put(Events.DTSTART, start)
            if (data.rrule != null) {
                // Recurring events are stored with a duration instead of an end time.
                put(Events.RRULE, data.rrule)
                put(Events.DURATION, duration(start, end, data.allDay))
                putNull(Events.DTEND)
            } else {
                put(Events.DTEND, end)
                putNull(Events.DURATION)
                putNull(Events.RRULE)
            }
            if (data.color != null) put(Events.EVENT_COLOR, data.color) else putNull(Events.EVENT_COLOR)
            putNull(Events.EVENT_COLOR_KEY)
            put(Events.HAS_ALARM, if (data.reminders.isEmpty()) 0 else 1)
            data.exdate?.let { put(Events.EXDATE, it) }
            data.uid?.let { put(Events.UID_2445, it) }
        }

        val id: Long = if (data.id == null) {
            resolver.insert(Events.CONTENT_URI, values)?.let(ContentUris::parseId) ?: return null
        } else {
            val current = currentCalendar(data.id)
            if (current != null && current != data.calendarId) {
                // Moving to another calendar: copy the event there and remove the original.
                val newId = resolver.insert(Events.CONTENT_URI, values)?.let(ContentUris::parseId) ?: return null
                resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, data.id), null, null)
                newId
            } else {
                resolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, data.id), values, null, null)
                resolver.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID}=?", arrayOf(data.id.toString()))
                data.id
            }
        }
        for (minutes in data.reminders.distinct()) {
            resolver.insert(
                Reminders.CONTENT_URI,
                ContentValues().apply {
                    put(Reminders.EVENT_ID, id)
                    put(Reminders.MINUTES, minutes)
                    put(Reminders.METHOD, Reminders.METHOD_ALERT)
                },
            )
        }
        return id
    }

    private fun currentCalendar(id: Long): Long? = resolver.query(
        ContentUris.withAppendedId(Events.CONTENT_URI, id), arrayOf(Events.CALENDAR_ID), null, null, null,
    )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }

    private fun duration(start: Long, end: Long, allDay: Boolean): String =
        if (allDay) "P${maxOf(1L, (end - start) / Ics.DAY)}D" else "P${maxOf(0L, (end - start) / 1000)}S"

    fun deleteEvent(id: Long) {
        resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, id), null, null)
    }

    /** Removes one occurrence of a recurring event by adding a cancelled exception. */
    fun deleteOccurrence(eventId: Long, begin: Long) {
        val values = ContentValues().apply {
            put(Events.ORIGINAL_INSTANCE_TIME, begin)
            put(Events.STATUS, Events.STATUS_CANCELED)
        }
        resolver.insert(ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, eventId), values)
    }

    // ------------------------------------------------------------- iCalendar

    /** Events of the given calendars, ready to be written as .ics. */
    fun export(calendarIds: Collection<Long>, eventId: Long? = null): List<IcsEvent> {
        if (calendarIds.isEmpty() && eventId == null) return emptyList()
        val selection = if (eventId != null) "${Events._ID}=?" else
            "${Events.CALENDAR_ID} IN (${calendarIds.joinToString(",")}) AND ${Events.DELETED}=0 AND ${Events.ORIGINAL_ID} IS NULL"
        val args = eventId?.let { arrayOf(it.toString()) }
        val rows = resolver.query(Events.CONTENT_URI, eventProjection, selection, args, "${Events.DTSTART} ASC")
            ?.use { c -> buildList { while (c.moveToNext()) add(readRow(c)) } }.orEmpty()
        if (rows.isEmpty()) return emptyList()

        // Cancelled occurrences of recurring events become EXDATEs.
        val cancelled = mutableMapOf<Long, MutableList<Long>>()
        resolver.query(
            Events.CONTENT_URI,
            arrayOf(Events.ORIGINAL_ID, Events.ORIGINAL_INSTANCE_TIME),
            "${Events.ORIGINAL_ID} IN (${rows.joinToString(",") { it.id.toString() }}) AND ${Events.STATUS}=${Events.STATUS_CANCELED}",
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) cancelled.getOrPut(c.getLong(0)) { mutableListOf() } += c.getLong(1)
        }

        return rows.map { row ->
            val exdates = cancelled[row.id].orEmpty() + parseExdate(row.exdate)
            IcsEvent(
                uid = row.uid ?: "event-${row.id}@appsbys.calendar",
                summary = row.title,
                description = row.description,
                location = row.location,
                allDay = row.allDay,
                start = row.start,
                end = row.end,
                timeZone = if (row.allDay) null else row.timeZone,
                rrule = row.rrule,
                exdates = exdates.distinct().sorted(),
                reminders = reminders(row.id),
            )
        }
    }

    /** Adds imported events to [calendarId]; returns how many were added. */
    fun import(events: List<IcsEvent>, calendarId: Long): Int {
        var count = 0
        for (e in events) {
            val values = ContentValues().apply {
                put(Events.CALENDAR_ID, calendarId)
                put(Events.TITLE, e.summary)
                put(Events.DESCRIPTION, e.description)
                put(Events.EVENT_LOCATION, e.location)
                put(Events.ALL_DAY, if (e.allDay) 1 else 0)
                put(Events.EVENT_TIMEZONE, if (e.allDay) "UTC" else e.timeZone ?: zone.id)
                put(Events.DTSTART, e.start)
                if (e.rrule != null) {
                    put(Events.RRULE, e.rrule)
                    put(Events.DURATION, duration(e.start, e.end, e.allDay))
                } else {
                    put(Events.DTEND, e.end)
                }
                if (e.exdates.isNotEmpty()) put(Events.EXDATE, formatExdate(e.exdates, e.allDay))
                e.uid?.let { put(Events.UID_2445, it) }
                put(Events.HAS_ALARM, if (e.reminders.isEmpty()) 0 else 1)
            }
            val id = try {
                resolver.insert(Events.CONTENT_URI, values)?.let(ContentUris::parseId)
            } catch (_: Exception) {
                null
            } ?: continue
            for (m in e.reminders) {
                resolver.insert(
                    Reminders.CONTENT_URI,
                    ContentValues().apply {
                        put(Reminders.EVENT_ID, id)
                        put(Reminders.MINUTES, m)
                        put(Reminders.METHOD, Reminders.METHOD_ALERT)
                    },
                )
            }
            count++
        }
        return count
    }

    private fun formatExdate(dates: List<Long>, allDay: Boolean): String {
        val fmt = java.time.format.DateTimeFormatter.ofPattern(if (allDay) "yyyyMMdd" else "yyyyMMdd'T'HHmmss'Z'")
        return dates.joinToString(",") { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneOffset.UTC).format(fmt) }
    }

    private fun parseExdate(text: String?): List<Long> {
        if (text.isNullOrBlank()) return emptyList()
        val lines = "EXDATE:" + text.split('\n', ',').map { it.substringAfterLast(':').trim() }.filter { it.isNotEmpty() }.joinToString(",")
        val ics = "BEGIN:VEVENT\r\nDTSTART:20000101T000000Z\r\n$lines\r\nEND:VEVENT"
        return Ics.parse(ics, zone).firstOrNull()?.exdates.orEmpty()
    }

    companion object {
        /** Account name of the calendars this app creates on the device. */
        const val ACCOUNT = "Device"
        const val DEFAULT_REMINDER = 10
        const val DAY_MS = Ics.DAY
    }
}
