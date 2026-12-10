package io.github.appsbys.clock.alarms

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import org.json.JSONArray
import org.json.JSONObject

data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    /** Empty means the alarm rings once and then disables itself. */
    val days: Set<DayOfWeek> = emptySet(),
    val label: String = "",
    val enabled: Boolean = true,
    val vibrate: Boolean = true,
) {
    val isRepeating: Boolean get() = days.isNotEmpty()

    /** Next time this alarm should ring, strictly after [now]. */
    fun nextTrigger(now: ZonedDateTime): ZonedDateTime {
        val time = LocalTime.of(hour, minute)
        for (offset in 0..7) {
            val date: LocalDate = now.toLocalDate().plusDays(offset.toLong())
            val candidate = ZonedDateTime.of(date, time, now.zone)
            if (!candidate.isAfter(now)) continue
            if (days.isEmpty() || candidate.dayOfWeek in days) return candidate
        }
        // Unreachable for valid input; fall back to tomorrow.
        return ZonedDateTime.of(now.toLocalDate().plusDays(1), time, now.zone)
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("hour", hour)
        .put("minute", minute)
        .put("days", JSONArray(days.map { it.value }))
        .put("label", label)
        .put("enabled", enabled)
        .put("vibrate", vibrate)

    companion object {
        fun fromJson(json: JSONObject): Alarm {
            val daysJson = json.optJSONArray("days") ?: JSONArray()
            val days = (0 until daysJson.length()).map { DayOfWeek.of(daysJson.getInt(it)) }.toSet()
            return Alarm(
                id = json.getInt("id"),
                hour = json.getInt("hour"),
                minute = json.getInt("minute"),
                days = days,
                label = json.optString("label", ""),
                enabled = json.optBoolean("enabled", true),
                vibrate = json.optBoolean("vibrate", true),
            )
        }
    }
}
