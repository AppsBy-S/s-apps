package io.github.appsbys.clock.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.appsbys.clock.ringing.RingingService

/** Fired by AlarmManager when an alarm is due. */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
        val repository = AlarmRepository.get(context)
        val alarm = repository.get(id) ?: return

        if (alarm.isRepeating) {
            AlarmScheduler.schedule(context, alarm)
        } else {
            repository.upsert(alarm.copy(enabled = false))
        }

        RingingService.startAlarm(context, alarm)
    }

    companion object {
        const val ACTION_FIRE = "io.github.appsbys.clock.action.ALARM_FIRE"
    }
}
