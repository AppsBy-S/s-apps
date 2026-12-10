package io.github.appsbys.clock.stopwatch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.appsbys.clock.R
import io.github.appsbys.clock.ui.formatStopwatch
import io.github.appsbys.clock.ui.rememberElapsedRealtime
import io.github.appsbys.core.design.SIcons
import io.github.appsbys.core.design.SNumericStyles

@Composable
fun StopwatchScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember { StopwatchRepository.get(context) }
    val state by repository.state.collectAsStateWithLifecycle()
    val now by rememberElapsedRealtime(active = state.running)
    val elapsed = state.elapsedMs(now)

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(64.dp))
        Text(formatStopwatch(elapsed), style = SNumericStyles.Huge)
        Spacer(Modifier.height(32.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = if (state.running) repository::lap else repository::reset,
                enabled = !state.isIdle,
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    imageVector = if (state.running) SIcons.Lap else SIcons.Reset,
                    contentDescription = stringResource(if (state.running) R.string.stopwatch_lap else R.string.stopwatch_reset),
                )
            }
            FloatingActionButton(
                onClick = if (state.running) repository::pause else repository::start,
                modifier = Modifier.size(72.dp),
            ) {
                Icon(
                    imageVector = if (state.running) SIcons.Pause else SIcons.Play,
                    contentDescription = stringResource(if (state.running) R.string.stopwatch_pause else R.string.stopwatch_start),
                )
            }
            Spacer(Modifier.size(56.dp))
        }

        Spacer(Modifier.height(24.dp))
        val laps = state.laps
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            // Newest lap first.
            itemsIndexed(laps.reversed()) { reversedIndex, lapTotal ->
                val index = laps.size - 1 - reversedIndex
                val split = lapTotal - (laps.getOrNull(index - 1) ?: 0L)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.stopwatch_lap_number, index + 1),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(formatStopwatch(split), style = SNumericStyles.Medium)
                    Spacer(Modifier.size(24.dp))
                    Text(
                        formatStopwatch(lapTotal),
                        style = SNumericStyles.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
            }
        }
    }
}
