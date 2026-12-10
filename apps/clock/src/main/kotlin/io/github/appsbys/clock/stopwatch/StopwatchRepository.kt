package io.github.appsbys.clock.stopwatch

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StopwatchState(
    val running: Boolean = false,
    /** elapsedRealtime when the current run started; only meaningful while running. */
    val startElapsed: Long = 0,
    /** Time accumulated by previous runs (before the last pause). */
    val accumulatedMs: Long = 0,
    /** Cumulative lap times, oldest first. */
    val laps: List<Long> = emptyList(),
) {
    fun elapsedMs(now: Long = SystemClock.elapsedRealtime()): Long =
        accumulatedMs + if (running) now - startElapsed else 0

    val isIdle: Boolean get() = !running && accumulatedMs == 0L
}

class StopwatchRepository private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("stopwatch", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<StopwatchState> = _state.asStateFlow()

    fun start() {
        val current = _state.value
        if (current.running) return
        save(current.copy(running = true, startElapsed = SystemClock.elapsedRealtime()))
    }

    fun pause() {
        val current = _state.value
        if (!current.running) return
        save(current.copy(running = false, accumulatedMs = current.elapsedMs()))
    }

    fun lap() {
        val current = _state.value
        if (!current.running) return
        save(current.copy(laps = current.laps + current.elapsedMs()))
    }

    fun reset() = save(StopwatchState())

    @Synchronized
    private fun save(state: StopwatchState) {
        _state.value = state
        prefs.edit()
            .putBoolean("running", state.running)
            .putLong("start", state.startElapsed)
            .putLong("accumulated", state.accumulatedMs)
            .putString("laps", state.laps.joinToString(","))
            .apply()
    }

    private fun load(): StopwatchState {
        val laps = prefs.getString("laps", "").orEmpty()
            .split(",").filter { it.isNotBlank() }.mapNotNull { it.toLongOrNull() }
        val state = StopwatchState(
            running = prefs.getBoolean("running", false),
            startElapsed = prefs.getLong("start", 0),
            accumulatedMs = prefs.getLong("accumulated", 0),
            laps = laps,
        )
        // elapsedRealtime resets on reboot; a start time in the future means we rebooted.
        return if (state.running && state.startElapsed > SystemClock.elapsedRealtime()) StopwatchState() else state
    }

    companion object {
        @Volatile private var instance: StopwatchRepository? = null

        fun get(context: Context): StopwatchRepository =
            instance ?: synchronized(this) {
                instance ?: StopwatchRepository(context.applicationContext).also { instance = it }
            }
    }
}
