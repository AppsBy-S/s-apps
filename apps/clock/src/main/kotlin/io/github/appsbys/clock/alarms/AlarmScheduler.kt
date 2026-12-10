package io.github.appsbys.clock.alarms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.appsbys.clock.MainActivity
import java.time.ZonedDateTime

/** Schedules alarms with [AlarmManager.setAlarmClock], which is exact and shows in the status bar. */
object AlarmScheduler {

    const val EXTRA_ALARM_ID = "alarm_id"
    private const val SNOOZE_REQUEST_OFFSET = 1_000_000

    fun schedule(context: Context, alarm: Alarm, now: ZonedDateTime = ZonedDateTime.now()) {
        cancel(context, alarm.id)
        if (!alarm.enabled) return
        setAlarmClock(context, alarm.id, alarm.nextTrigger(now).toInstant().toEpochMilli(), snooze = false)
    }

    fun scheduleSnooze(context: Context, alarmId: Int, triggerAtMillis: Long) {
        setAlarmClock(context, alarmId, triggerAtMillis, snooze = true)
    }

    fun cancel(context: Context, alarmId: Int) {
        val manager = context.getSystemService(AlarmManager::class.java)
        manager.cancel(operation(context, alarmId, snooze = false))
        manager.cancel(operation(context, alarmId, snooze = true))
    }

    fun rescheduleAll(context: Context) {
        val now = ZonedDateTime.now()
        AlarmRepository.get(context).alarms.value.forEach { schedule(context, it, now) }
    }

    fun canScheduleExact(context: Context): Boolean =
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun setAlarmClock(context: Context, alarmId: Int, triggerAtMillis: Long, snooze: Boolean) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val showIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            manager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                operation(context, alarmId, snooze),
            )
        } catch (e: SecurityException) {
            // Exact alarm permission revoked; RescheduleReceiver retries when it is granted again.
        }
    }

    private fun operation(context: Context, alarmId: Int, snooze: Boolean): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_FIRE)
            .putExtra(EXTRA_ALARM_ID, alarmId)
        val requestCode = if (snooze) alarmId + SNOOZE_REQUEST_OFFSET else alarmId
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
