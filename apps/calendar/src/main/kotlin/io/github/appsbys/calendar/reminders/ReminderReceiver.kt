package io.github.appsbys.calendar.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Wakes up for due reminders, boot, time changes and the calendar provider's own reminder broadcast. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                Reminders.check(app)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
