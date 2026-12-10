package io.github.appsbys.clock.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.appsbys.clock.timer.TimerRepository

/** Re-registers alarms after reboot, app update, clock/time zone changes or permission changes. */
class RescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.rescheduleAll(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            // Timers are based on elapsed time, which resets on boot.
            TimerRepository.get(context).reset()
        }
    }
}
