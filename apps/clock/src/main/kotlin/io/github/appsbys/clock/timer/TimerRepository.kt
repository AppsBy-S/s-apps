package io.github.appsbys.clock.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface TimerState {
    data object Idle : TimerState

    /** [endElapsed] is based on [SystemClock.elapsedRealtime]. */
    data class Running(val totalMs: Long, val endElapsed: Long) : TimerState {
        fun remainingMs(now: Long = SystemClock.elapsedRealtime()) = (endElapsed - now).coerceAtLeast(0)
    }

    data class Paused(val totalMs: Long, val remainingMs: Long) : TimerState
}

/** Single countdown timer. State is persisted so it survives the app process being killed. */
class TimerRepository private constructor(private val context: Context) {

    private val prefs = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("timer", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    fun start(durationMs: Long) {
        if (durationMs <= 0) return
        setState(TimerState.Running(durationMs, SystemClock.elapsedRealtime() + durationMs))
    }

    fun pause() {
        val current = _state.value as? TimerState.Running ?: return
        setState(TimerState.Paused(current.totalMs, current.remainingMs()))
    }

    fun resume() {
        val current = _state.value as? TimerState.Paused ?: return
        setState(TimerState.Running(current.totalMs, SystemClock.elapsedRealtime() + current.remainingMs))
    }

    fun addMinute() {
        when (val current = _state.value) {
            is TimerState.Running -> setState(current.copy(totalMs = current.totalMs + MINUTE, endElapsed = current.endElapsed + MINUTE))
            is TimerState.Paused -> setState(current.copy(totalMs = current.totalMs + MINUTE, remainingMs = current.remainingMs + MINUTE))
            TimerState.Idle -> Unit
        }
    }

    fun reset() = setState(TimerState.Idle)

    @Synchronized
    private fun setState(state: TimerState) {
        _state.value = state
        prefs.edit().apply {
            clear()
            when (state) {
                TimerState.Idle -> Unit
                is TimerState.Running -> putString(KEY_STATUS, "running").putLong(KEY_TOTAL, state.totalMs).putLong(KEY_END, state.endElapsed)
                is TimerState.Paused -> putString(KEY_STATUS, "paused").putLong(KEY_TOTAL, state.totalMs).putLong(KEY_REMAINING, state.remainingMs)
            }
        }.apply()
        updateAlarm(state)
    }

    private fun load(): TimerState = when (prefs.getString(KEY_STATUS, null)) {
        "running" -> TimerState.Running(prefs.getLong(KEY_TOTAL, 0), prefs.getLong(KEY_END, 0))
        "paused" -> TimerState.Paused(prefs.getLong(KEY_TOTAL, 0), prefs.getLong(KEY_REMAINING, 0))
        else -> TimerState.Idle
    }

    private fun updateAlarm(state: TimerState) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val operation = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_DONE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.cancel(operation)
        if (state is TimerState.Running) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, state.endElapsed, operation)
            } catch (e: SecurityException) {
                manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, state.endElapsed, operation)
            }
        }
    }

    companion object {
        private const val MINUTE = 60_000L
        private const val KEY_STATUS = "status"
        private const val KEY_TOTAL = "total"
        private const val KEY_END = "end"
        private const val KEY_REMAINING = "remaining"

        @Volatile private var instance: TimerRepository? = null

        fun get(context: Context): TimerRepository =
            instance ?: synchronized(this) {
                instance ?: TimerRepository(context.applicationContext).also { instance = it }
            }
    }
}
