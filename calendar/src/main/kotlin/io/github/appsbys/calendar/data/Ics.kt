package io.github.appsbys.calendar.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * One event as read from or written to an iCalendar (.ics) file.
 *
 * Times use the same convention as CalendarContract: for all-day events [start] is
 * midnight UTC of the first day and [end] is midnight UTC after the last day.
 */
data class IcsEvent(
    val uid: String?,
    val summary: String,
    val description: String = "",
    val location: String = "",
    val allDay: Boolean,
    val start: Long,
    val end: Long,
    /** IANA time zone of a timed event, or null for UTC / unknown. */
    val timeZone: String? = null,
    val rrule: String? = null,
    val exdates: List<Long> = emptyList(),
    /** Minutes before the start, like CalendarContract.Reminders.MINUTES. */
    val reminders: List<Int> = emptyList(),
)

/** Small RFC 5545 reader/writer: enough for events, recurrence rules, exceptions and alarms. */
object Ics {

    private val DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    // ---------------------------------------------------------------- reading

    private class Line(val name: String, val params: Map<String, String>, val value: String)

    fun parse(text: String, defaultZone: ZoneId = ZoneId.systemDefault()): List<IcsEvent> {
        val events = mutableListOf<IcsEvent>()
        var props: MutableList<Line>? = null
        var alarms = mutableListOf<List<Line>>()
        var alarm: MutableList<Line>? = null
        var depth = 0 // nesting inside VEVENT (VALARM etc.)

        for (raw in unfold(text)) {
            val line = parseLine(raw) ?: continue
            when {
                line.name == "BEGIN" && line.value.equals("VEVENT", true) && props == null -> {
                    props = mutableListOf(); alarms = mutableListOf(); depth = 0
                }
                props == null -> Unit
                line.name == "BEGIN" -> {
                    depth++
                    if (line.value.equals("VALARM", true)) alarm = mutableListOf()
                }
                line.name == "END" && depth > 0 -> {
                    depth--
                    if (line.value.equals("VALARM", true)) alarm?.let { alarms += it }
                    alarm = null
                }
                line.name == "END" && line.value.equals("VEVENT", true) -> {
                    toEvent(props, alarms, defaultZone)?.let { events += it }
                    props = null
                }
                alarm != null -> alarm.add(line)
                depth == 0 -> props.add(line)
            }
        }
        return events
    }

    private fun toEvent(props: List<Line>, alarms: List<List<Line>>, zone: ZoneId): IcsEvent? {
        fun first(name: String) = props.firstOrNull { it.name == name }
        // Overrides of single occurrences and cancelled events are skipped.
        if (first("RECURRENCE-ID") != null) return null
        if (first("STATUS")?.value.equals("CANCELLED", true)) return null

        val dtStart = first("DTSTART") ?: return null
        val start = parseTime(dtStart, zone) ?: return null
        val allDay = start.allDay
        val endTime = first("DTEND")?.let { parseTime(it, zone) }
        val end = when {
            endTime != null && endTime.millis > start.millis -> endTime.millis
            first("DURATION") != null -> {
                val d = parseDuration(first("DURATION")!!.value)
                if (d != null && !d.isNegative) start.millis + d.toMillis() else defaultEnd(start)
            }
            else -> defaultEnd(start)
        }
        val allDayEnd = if (allDay) {
            // Round to whole days in UTC, at least one day long.
            val days = maxOf(1L, Math.floorDiv(end - start.millis + DAY - 1, DAY))
            start.millis + days * DAY
        } else end

        val exdates = props.filter { it.name == "EXDATE" }.flatMap { line ->
            line.value.split(',').mapNotNull { v ->
                parseTime(Line(line.name, line.params, v.trim()), zone, start.zone)?.millis
            }
        }

        val reminders = alarms.mapNotNull { alarm ->
            val trigger = alarm.firstOrNull { it.name == "TRIGGER" } ?: return@mapNotNull null
            if (trigger.params["VALUE"].equals("DATE-TIME", true)) {
                val at = parseTime(trigger, zone)?.millis ?: return@mapNotNull null
                val minutes = (start.millis - at) / 60_000
                if (minutes >= 0) minutes.toInt() else null
            } else {
                if (trigger.params["RELATED"].equals("END", true)) return@mapNotNull null
                val d = parseDuration(trigger.value) ?: return@mapNotNull null
                val minutes = -d.toMinutes()
                if (minutes >= 0) minutes.toInt() else null
            }
        }.distinct().sorted()

        return IcsEvent(
            uid = first("UID")?.value?.takeIf { it.isNotBlank() },
            summary = first("SUMMARY")?.value?.let(::unescape).orEmpty(),
            description = first("DESCRIPTION")?.value?.let(::unescape).orEmpty(),
            location = first("LOCATION")?.value?.let(::unescape).orEmpty(),
            allDay = allDay,
            start = start.millis,
            end = allDayEnd,
            timeZone = if (allDay) null else start.zone?.id,
            rrule = first("RRULE")?.value?.removePrefix("RRULE:")?.takeIf { it.isNotBlank() },
            exdates = exdates,
            reminders = reminders,
        )
    }

    private fun defaultEnd(start: Time) = if (start.allDay) start.millis + DAY else start.millis

    private class Time(val millis: Long, val allDay: Boolean, val zone: ZoneId?)

    /** Parses DATE, UTC, TZID and floating DATE-TIME values. */
    private fun parseTime(line: Line, defaultZone: ZoneId, fallbackZone: ZoneId? = null): Time? {
        val v = line.value.trim()
        return try {
            if (line.params["VALUE"].equals("DATE", true) || (v.length == 8 && v.all(Char::isDigit))) {
                val date = LocalDate.parse(v.take(8), DATE)
                Time(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), true, null)
            } else if (v.endsWith("Z", true)) {
                val ldt = LocalDateTime.parse(v.dropLast(1).take(15), DATE_TIME)
                Time(ldt.toInstant(ZoneOffset.UTC).toEpochMilli(), false, fallbackZone)
            } else {
                val zone = line.params["TZID"]?.let(::zoneOf) ?: fallbackZone ?: defaultZone
                val ldt = LocalDateTime.parse(v.take(15), DATE_TIME)
                Time(ldt.atZone(zone).toInstant().toEpochMilli(), false, zone)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun zoneOf(id: String): ZoneId? = try {
        ZoneId.of(id.trim('"').removePrefix("/"))
    } catch (_: Exception) {
        null
    }

    /** ISO 8601 / RFC 5545 duration such as "P1D", "PT1H30M", "-PT15M" or "P1W". */
    fun parseDuration(text: String): Duration? {
        var s = text.trim().uppercase()
        var negative = false
        if (s.startsWith("-")) { negative = true; s = s.substring(1) } else if (s.startsWith("+")) s = s.substring(1)
        if (!s.startsWith("P")) return null
        var total = Duration.ZERO
        var inTime = false
        val number = StringBuilder()
        for (c in s.substring(1)) {
            when {
                c == 'T' -> inTime = true
                c.isDigit() -> number.append(c)
                else -> {
                    val n = number.toString().toLongOrNull() ?: return null
                    number.clear()
                    total = total.plus(
                        when {
                            c == 'W' -> Duration.ofDays(7 * n)
                            c == 'D' -> Duration.ofDays(n)
                            c == 'H' && inTime -> Duration.ofHours(n)
                            c == 'M' && inTime -> Duration.ofMinutes(n)
                            c == 'S' && inTime -> Duration.ofSeconds(n)
                            else -> return null
                        },
                    )
                }
            }
        }
        if (number.isNotEmpty()) return null
        return if (negative) total.negated() else total
    }

    private fun unfold(text: String): List<String> {
        val out = mutableListOf<String>()
        for (line in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + line.substring(1)
            } else if (line.isNotEmpty()) {
                out += line
            }
        }
        return out
    }

    private fun parseLine(raw: String): Line? {
        var quoted = false
        var colon = -1
        for (i in raw.indices) {
            val c = raw[i]
            if (c == '"') quoted = !quoted
            if (c == ':' && !quoted) { colon = i; break }
        }
        if (colon <= 0) return null
        val head = splitOutsideQuotes(raw.substring(0, colon), ';')
        val params = head.drop(1).mapNotNull { p ->
            val eq = p.indexOf('=')
            if (eq <= 0) null else p.substring(0, eq).uppercase() to p.substring(eq + 1).trim('"')
        }.toMap()
        return Line(head[0].uppercase().substringAfterLast('.'), params, raw.substring(colon + 1))
    }

    private fun splitOutsideQuotes(s: String, sep: Char): List<String> {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var quoted = false
        for (c in s) {
            if (c == '"') quoted = !quoted
            if (c == sep && !quoted) { parts += cur.toString(); cur.clear() } else cur.append(c)
        }
        parts += cur.toString()
        return parts
    }

    private fun unescape(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n', 'N' -> out.append('\n')
                    else -> out.append(n)
                }
                i += 2
            } else {
                out.append(c); i++
            }
        }
        return out.toString()
    }

    // ---------------------------------------------------------------- writing

    fun write(events: List<IcsEvent>, now: Long = System.currentTimeMillis()): String {
        val sb = StringBuilder()
        fun line(s: String) = sb.append(fold(s)).append("\r\n")
        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//AppsBy-S//Calendar//EN")
        line("CALSCALE:GREGORIAN")
        val stamp = utc(now)
        for (e in events) {
            line("BEGIN:VEVENT")
            line("UID:" + (e.uid ?: "${e.start}-${e.summary.hashCode()}@appsbys.calendar"))
            line("DTSTAMP:$stamp")
            if (e.allDay) {
                line("DTSTART;VALUE=DATE:" + date(e.start))
                line("DTEND;VALUE=DATE:" + date(maxOf(e.end, e.start + DAY)))
            } else if (e.rrule != null && e.timeZone != null && zoneOf(e.timeZone) != null) {
                // Recurring events keep their zone so they follow daylight saving time.
                val zone = zoneOf(e.timeZone)!!
                line("DTSTART;TZID=${zone.id}:" + local(e.start, zone))
                line("DTEND;TZID=${zone.id}:" + local(e.end, zone))
            } else {
                line("DTSTART:" + utc(e.start))
                line("DTEND:" + utc(e.end))
            }
            if (e.summary.isNotEmpty()) line("SUMMARY:" + escape(e.summary))
            if (e.location.isNotEmpty()) line("LOCATION:" + escape(e.location))
            if (e.description.isNotEmpty()) line("DESCRIPTION:" + escape(e.description))
            e.rrule?.let { line("RRULE:$it") }
            if (e.exdates.isNotEmpty()) {
                line(
                    if (e.allDay) "EXDATE;VALUE=DATE:" + e.exdates.joinToString(",") { date(it) }
                    else "EXDATE:" + e.exdates.joinToString(",") { utc(it) },
                )
            }
            for (m in e.reminders) {
                line("BEGIN:VALARM")
                line("ACTION:DISPLAY")
                line("DESCRIPTION:" + escape(e.summary.ifEmpty { "Reminder" }))
                line("TRIGGER:" + if (m == 0) "PT0S" else "-PT${m}M")
                line("END:VALARM")
            }
            line("END:VEVENT")
        }
        line("END:VCALENDAR")
        return sb.toString()
    }

    private fun utc(millis: Long) =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC).format(DATE_TIME) + "Z"

    private fun local(millis: Long, zone: ZoneId) =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone).format(DATE_TIME)

    private fun date(millis: Long) =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC).toLocalDate().format(DATE)

    private fun escape(s: String) = s
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")

    /** Folds a content line at 75 octets without splitting UTF-8 sequences. */
    private fun fold(s: String): String {
        if (s.toByteArray(Charsets.UTF_8).size <= 75) return s
        val out = StringBuilder()
        var bytes = 0
        var limit = 75
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val chars = Character.charCount(cp)
            val size = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8).size
            if (bytes + size > limit) {
                out.append("\r\n ")
                bytes = 0
                limit = 74 // the leading space counts
            }
            out.appendCodePoint(cp)
            bytes += size
            i += chars
        }
        return out.toString()
    }

    const val DAY = 86_400_000L
}
