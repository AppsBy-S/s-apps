package io.github.appsbys.calendar.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import io.github.appsbys.calendar.MainActivity
import io.github.appsbys.calendar.R
import io.github.appsbys.calendar.data.CalendarRepository
import io.github.appsbys.calendar.data.utcDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Posts event reminders as notifications.
 *
 * The app computes the next reminder time itself and sets an exact alarm for it, so reminders
 * are on time even if the calendar provider delays its own broadcast. Each check posts every
 * reminder that came due since the previous check, then schedules the next one.
 */
object Reminders {

    const val CHANNEL = "reminders"
    private const val ACTION_CHECK = "io.github.appsbys.calendar.CHECK_REMINDERS"
    private const val LOOKAHEAD = 35L * 24 * 3_600_000 // reminders up to 5 weeks before an event
    private const val SLACK = 30_000L
    private val lock = Any()

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH),
            )
        }
    }

    /** Runs a check on a background thread. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        Thread { check(app) }.start()
    }

    fun check(context: Context) = synchronized(lock) {
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return
        val sp = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val until = now + SLACK
        val last = sp.getLong("lastCheck", -1L).let { if (it < 0 || it > until) until else it }

        val due = mutableListOf<Due>()
        var next = Long.MAX_VALUE
        for (d in upcoming(context, minOf(last, now), now + LOOKAHEAD)) {
            when {
                d.at in (last + 1)..until -> if (d.end >= now || d.at >= now - 60_000) due += d
                d.at > until -> next = minOf(next, d.at)
            }
        }
        sp.edit().putLong("lastCheck", until).apply()

        if (due.isNotEmpty()) notify(context, due.distinctBy { it.eventId to it.begin })
        schedule(context, if (next == Long.MAX_VALUE) null else next)
    }

    private class Due(
        val eventId: Long,
        val title: String,
        val begin: Long,
        val end: Long,
        val allDay: Boolean,
        val location: String,
        val color: Int,
        val at: Long,
    )

    private fun upcoming(context: Context, from: Long, to: Long): List<Due> {
        val resolver = context.contentResolver
        val projection = arrayOf(
            Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY,
            Instances.EVENT_LOCATION, Instances.DISPLAY_COLOR, Instances.HAS_ALARM,
        )
        class Inst(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val location: String, val color: Int)
        val instances = try {
            Instances.query(resolver, projection, from - CalendarRepository.DAY_MS, to)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        if (c.getInt(7) == 0) continue
                        add(Inst(c.getLong(0), c.getString(1).orEmpty(), c.getLong(2), c.getLong(3), c.getInt(4) != 0, c.getString(5).orEmpty(), c.getInt(6)))
                    }
                }
            }.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
        if (instances.isEmpty()) return emptyList()

        val minutes = mutableMapOf<Long, MutableList<Int>>()
        instances.map { it.id }.distinct().chunked(500).forEach { ids ->
            resolver.query(
                CalendarContract.Reminders.CONTENT_URI,
                arrayOf(CalendarContract.Reminders.EVENT_ID, CalendarContract.Reminders.MINUTES),
                "${CalendarContract.Reminders.EVENT_ID} IN (${ids.joinToString(",")}) AND " +
                    "${CalendarContract.Reminders.METHOD} IN (${CalendarContract.Reminders.METHOD_ALERT},${CalendarContract.Reminders.METHOD_DEFAULT})",
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val m = c.getInt(1).let { if (it < 0) CalendarRepository.DEFAULT_REMINDER else it }
                    minutes.getOrPut(c.getLong(0)) { mutableListOf() } += m
                }
            }
        }

        val zone = ZoneId.systemDefault()
        return instances.flatMap { inst ->
            // All-day reminders count back from local midnight of the first day.
            val start = if (inst.allDay) utcDate(inst.begin).atStartOfDay(zone).toInstant().toEpochMilli() else inst.begin
            minutes[inst.id].orEmpty().distinct().map { m ->
                Due(inst.id, inst.title, inst.begin, inst.end, inst.allDay, inst.location, inst.color, start - m * 60_000L)
            }
        }
    }

    private fun schedule(context: Context, at: Long?) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_CHECK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null) {
            am.cancel(pi)
            return
        }
        if (am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun notify(context: Context, due: List<Due>) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        createChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        for (d in due) {
            val open = Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_SHOW_EVENT)
                .putExtra(MainActivity.EXTRA_EVENT_ID, d.eventId)
                .putExtra(MainActivity.EXTRA_BEGIN, d.begin)
                .putExtra(MainActivity.EXTRA_END, d.end)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val id = (d.eventId * 31 + d.begin).hashCode()
            val pi = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(d.title.ifBlank { context.getString(R.string.no_title) })
                .setContentText(whenText(context, d))
                .setSubText(d.location.takeIf { it.isNotBlank() })
                .setColor(d.color)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setWhen(if (d.allDay) System.currentTimeMillis() else d.begin)
                .setShowWhen(!d.allDay)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(id, notification)
        }
    }

    private fun whenText(context: Context, d: Due): String {
        val zone = ZoneId.systemDefault()
        val locale = Locale.getDefault()
        val today = LocalDate.now(zone)
        val day = if (d.allDay) utcDate(d.begin) else Instant.ofEpochMilli(d.begin).atZone(zone).toLocalDate()
        val dayText = when (day) {
            today -> context.getString(R.string.today)
            today.plusDays(1) -> context.getString(R.string.tomorrow)
            else -> day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd"), locale))
        }
        if (d.allDay) return context.getString(R.string.day_all_day, dayText)
        val time = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", locale)
        val start = Instant.ofEpochMilli(d.begin).atZone(zone)
        val end = Instant.ofEpochMilli(d.end).atZone(zone)
        return context.getString(R.string.day_time_range, dayText, start.format(time), end.format(time))
    }
}
