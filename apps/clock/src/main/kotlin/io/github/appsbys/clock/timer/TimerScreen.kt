package io.github.appsbys.clock.timer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.appsbys.clock.R
import io.github.appsbys.clock.ui.formatCountdown
import io.github.appsbys.clock.ui.rememberElapsedRealtime
import io.github.appsbys.core.design.SIcons
import io.github.appsbys.core.design.SNumericStyles

@Composable
fun TimerScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember { TimerRepository.get(context) }
    val state by repository.state.collectAsStateWithLifecycle()

    when (val current = state) {
        TimerState.Idle -> TimerInput(onStart = repository::start, modifier = modifier)
        is TimerState.Running, is TimerState.Paused -> TimerRunning(
            state = current,
            onPause = repository::pause,
            onResume = repository::resume,
            onReset = repository::reset,
            onAddMinute = repository::addMinute,
            modifier = modifier,
        )
    }
}

/** Keypad entry: digits fill from the right, like hh mm ss. */
@Composable
private fun TimerInput(onStart: (Long) -> Unit, modifier: Modifier = Modifier) {
    var digits by rememberSaveable { mutableStateOf("") }
    val padded = digits.padStart(6, '0')
    val h = padded.substring(0, 2).toInt()
    val m = padded.substring(2, 4).toInt()
    val s = padded.substring(4, 6).toInt()
    val durationMs = ((h * 3600L) + (m * 60L) + s) * 1000L

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        val active = MaterialTheme.colorScheme.primary
        val inactive = MaterialTheme.colorScheme.onSurfaceVariant
        Text(
            text = buildAnnotatedString {
                listOf(padded.substring(0, 2) to "h ", padded.substring(2, 4) to "m ", padded.substring(4, 6) to "s")
                    .forEachIndexed { index, (value, unit) ->
                        // A group is "active" once the user has typed into it.
                        val color = if (digits.length > 4 - index * 2) active else inactive
                        withStyle(SpanStyle(color = color)) { append(value) }
                        withStyle(SpanStyle(color = color, fontSize = SNumericStyles.Medium.fontSize)) { append(unit) }
                    }
            },
            style = SNumericStyles.Large,
        )
        Spacer(Modifier.weight(1f))

        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "⌫")
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { key ->
                        FilledTonalButton(
                            onClick = {
                                digits = when (key) {
                                    "⌫" -> digits.dropLast(1)
                                    else -> (digits + key).trimStart('0').let { if (it.length > 6) digits else it }
                                }
                            },
                            modifier = Modifier.weight(1f).height(64.dp),
                        ) {
                            if (key == "⌫") {
                                Icon(SIcons.Backspace, contentDescription = stringResource(R.string.timer_delete_digit))
                            } else {
                                Text(key, style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(72.dp)) {
            if (durationMs > 0) {
                FloatingActionButton(
                    onClick = {
                        onStart(durationMs)
                        digits = ""
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Icon(SIcons.Play, contentDescription = stringResource(R.string.timer_start))
                }
            }
        }
    }
}

@Composable
private fun TimerRunning(
    state: TimerState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onReset: () -> Unit,
    onAddMinute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = state is TimerState.Running
    val now by rememberElapsedRealtime(active = running)
    val (total, remaining) = when (state) {
        is TimerState.Running -> state.totalMs to state.remainingMs(now)
        is TimerState.Paused -> state.totalMs to state.remainingMs
        TimerState.Idle -> 0L to 0L
    }
    val progress = if (total > 0) remaining.toFloat() / total else 0f

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp).aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxSize(),
                strokeWidth = 8.dp,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formatCountdown(remaining), style = SNumericStyles.Huge)
                TextButton(onClick = onAddMinute) { Text(stringResource(R.string.timer_add_minute)) }
            }
        }
        Spacer(Modifier.height(48.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onReset, modifier = Modifier.size(56.dp)) {
                Icon(SIcons.Reset, contentDescription = stringResource(R.string.timer_reset))
            }
            FloatingActionButton(
                onClick = if (running) onPause else onResume,
                modifier = Modifier.size(72.dp),
            ) {
                Icon(
                    imageVector = if (running) SIcons.Pause else SIcons.Play,
                    contentDescription = stringResource(if (running) R.string.timer_pause else R.string.timer_resume),
                )
            }
            Spacer(Modifier.size(56.dp))
        }
    }
}
