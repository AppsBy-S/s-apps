package io.github.appsbys.clock.ringing

import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.appsbys.clock.R
import io.github.appsbys.core.design.SAppsTheme
import io.github.appsbys.core.design.SIcons
import io.github.appsbys.core.design.SNumericStyles
import java.util.Date

/** Full-screen UI shown over the lock screen while an alarm or timer rings. */
class RingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SAppsTheme {
                val ringing by RingingService.current.collectAsStateWithLifecycle()
                LaunchedEffect(ringing) { if (ringing == null) finish() }
                ringing?.let { current ->
                    RingingScreen(
                        ringing = current,
                        onDismiss = { RingingService.send(this, RingingService.ACTION_DISMISS) },
                        onSnooze = { RingingService.send(this, RingingService.ACTION_SNOOZE) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RingingScreen(ringing: Ringing, onDismiss: () -> Unit, onSnooze: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val now = DateFormat.getTimeFormat(context).format(Date())
    val title = when (ringing.kind) {
        Ringing.Kind.ALARM -> ringing.label.ifBlank { stringResource(R.string.alarm_default_label) }
        Ringing.Kind.TIMER -> stringResource(R.string.timer_done)
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = if (ringing.kind == Ringing.Kind.ALARM) SIcons.AlarmSelected else SIcons.TimerSelected,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(24.dp))
            Text(now, style = SNumericStyles.Huge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(64.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (ringing.kind == Ringing.Kind.ALARM) {
                    FilledTonalButton(onClick = onSnooze, modifier = Modifier.height(64.dp)) {
                        Icon(SIcons.Snooze, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.ringing_snooze))
                    }
                }
                Button(onClick = onDismiss, modifier = Modifier.height(64.dp)) {
                    Icon(SIcons.Stop, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.ringing_dismiss))
                }
            }
        }
    }
}
