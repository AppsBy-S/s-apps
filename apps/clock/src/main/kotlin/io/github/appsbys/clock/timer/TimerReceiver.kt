package io.github.appsbys.clock.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.appsbys.clock.ringing.RingingService

class TimerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DONE) return
        val repository = TimerRepository.get(context)
        if (repository.state.value !is TimerState.Running) return
        repository.reset()
        RingingService.startTimer(context)
    }

    companion object {
        const val ACTION_DONE = "io.github.appsbys.clock.action.TIMER_DONE"
    }
}
