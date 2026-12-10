package io.github.appsbys.clock.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import io.github.appsbys.clock.R
import io.github.appsbys.clock.alarms.AlarmsScreen
import io.github.appsbys.clock.stopwatch.StopwatchScreen
import io.github.appsbys.clock.timer.TimerScreen
import io.github.appsbys.core.design.SIcons

private enum class Tab(@StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    Alarms(R.string.tab_alarms, SIcons.Alarm, SIcons.AlarmSelected),
    Timer(R.string.tab_timer, SIcons.Timer, SIcons.TimerSelected),
    Stopwatch(R.string.tab_stopwatch, SIcons.Stopwatch, SIcons.StopwatchSelected),
}

@Composable
fun ClockApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.Alarms) }
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { item ->
                    val selected = item == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { tab = item },
                        icon = { Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (tab) {
            Tab.Alarms -> AlarmsScreen(snackbar, modifier)
            Tab.Timer -> TimerScreen(modifier)
            Tab.Stopwatch -> StopwatchScreen(modifier)
        }
    }
}
