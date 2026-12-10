package io.github.appsbys.clock.alarms

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.appsbys.clock.R
import io.github.appsbys.core.design.SIcons
import io.github.appsbys.core.design.SNumericStyles
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.launch

/** Sentinel id used while the time picker is creating a new alarm. */
private const val NEW_ALARM = 0

@Composable
fun AlarmsScreen(snackbar: SnackbarHostState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember { AlarmRepository.get(context) }
    val alarms by repository.alarms.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // Id of the alarm whose time is being edited (NEW_ALARM for a new one), or null.
    var pickingFor by rememberSaveable { mutableStateOf<Int?>(null) }
    var expandedId by rememberSaveable { mutableIntStateOf(-1) }

    var notificationsOk by remember { mutableStateOf(true) }
    var fullScreenOk by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        notificationsOk = NotificationManagerCompat.from(context).areNotificationsEnabled()
        fullScreenOk = Build.VERSION.SDK_INT < 34 ||
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        onPauseOrDispose { }
    }

    fun save(alarm: Alarm, announce: Boolean) {
        repository.upsert(alarm)
        AlarmScheduler.schedule(context, alarm)
        if (announce && alarm.enabled) {
            val message = context.getString(R.string.alarm_set_for, timeUntil(context, alarm))
            scope.launch { snackbar.showSnackbar(message) }
        }
    }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!notificationsOk) {
                item {
                    PermissionCard(
                        title = stringResource(R.string.permission_notifications_title),
                        body = stringResource(R.string.permission_notifications_body),
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        },
                    )
                }
            }
            if (!fullScreenOk && Build.VERSION.SDK_INT >= 34) {
                item {
                    PermissionCard(
                        title = stringResource(R.string.permission_full_screen_title),
                        body = stringResource(R.string.permission_full_screen_body),
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    Uri.parse("package:${context.packageName}"),
                                ),
                            )
                        },
                    )
                }
            }
            if (alarms.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.alarms_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
                    )
                }
            }
            items(alarms, key = { it.id }) { alarm ->
                AlarmCard(
                    alarm = alarm,
                    expanded = expandedId == alarm.id,
                    onToggleExpanded = { expandedId = if (expandedId == alarm.id) -1 else alarm.id },
                    onTimeClick = { pickingFor = alarm.id },
                    onEnabledChange = { save(alarm.copy(enabled = it), announce = it) },
                    onDaysChange = { save(alarm.copy(days = it), announce = false) },
                    onLabelChange = { repository.upsert(alarm.copy(label = it)) },
                    onDelete = {
                        AlarmScheduler.cancel(context, alarm.id)
                        repository.delete(alarm.id)
                    },
                )
            }
        }

        FloatingActionButton(
            onClick = { pickingFor = NEW_ALARM },
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        ) {
            Icon(SIcons.Add, contentDescription = stringResource(R.string.alarm_add))
        }
    }

    pickingFor?.let { id ->
        val existing = repository.get(id)
        val initial = existing?.let { LocalTime.of(it.hour, it.minute) } ?: LocalTime.now().plusHours(1).withMinute(0)
        AlarmTimePicker(
            initial = initial,
            onDismiss = { pickingFor = null },
            onConfirm = { hour, minute ->
                pickingFor = null
                val alarm = existing?.copy(hour = hour, minute = minute, enabled = true)
                    ?: Alarm(id = repository.newId(), hour = hour, minute = minute)
                save(alarm, announce = true)
            },
        )
    }
}

@Composable
private fun AlarmCard(
    alarm: Alarm,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onTimeClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onDaysChange: (Set<DayOfWeek>) -> Unit,
    onLabelChange: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val contentAlpha = if (alarm.enabled) 1f else 0.6f
    Card(
        onClick = onToggleExpanded,
        colors = CardDefaults.cardColors(
            containerColor = if (alarm.enabled) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (alarm.label.isNotBlank()) {
                        Text(alarm.label, style = MaterialTheme.typography.labelLarge)
                    }
                    Text(
                        text = formatTime(context, alarm.hour, alarm.minute),
                        style = SNumericStyles.Large,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                        modifier = Modifier.clickable(onClick = onTimeClick),
                    )
                    Text(
                        text = daysSummary(alarm.days),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = alarm.enabled, onCheckedChange = onEnabledChange)
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.height(16.dp))
                    DaySelector(selected = alarm.days, onChange = onDaysChange)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = alarm.label,
                            onValueChange = onLabelChange,
                            label = { Text(stringResource(R.string.alarm_label_hint)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDelete) {
                            Icon(SIcons.Delete, contentDescription = stringResource(R.string.alarm_delete))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DaySelector(selected: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    val locale = Locale.getDefault()
    val first = WeekFields.of(locale).firstDayOfWeek
    val days = (0L until 7L).map { first.plus(it) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        days.forEach { day ->
            val isOn = day in selected
            Surface(
                onClick = { onChange(if (isOn) selected - day else selected + day) },
                shape = CircleShape,
                color = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                contentColor = if (isOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(day.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(title: String, body: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onClick, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.permission_open_settings))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmTimePicker(initial: LocalTime, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.time_picker_title)) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private fun formatTime(context: Context, hour: Int, minute: Int): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

@Composable
private fun daysSummary(days: Set<DayOfWeek>): String {
    val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    return when {
        days.isEmpty() -> stringResource(R.string.alarm_once)
        days.size == 7 -> stringResource(R.string.alarm_every_day)
        days == DayOfWeek.entries.toSet() - weekend -> stringResource(R.string.alarm_weekdays)
        days == weekend -> stringResource(R.string.alarm_weekends)
        else -> {
            val locale = Locale.getDefault()
            val first = WeekFields.of(locale).firstDayOfWeek
            (0L until 7L).map { first.plus(it) }.filter { it in days }
                .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
        }
    }
}

private fun timeUntil(context: Context, alarm: Alarm): String {
    val now = ZonedDateTime.now()
    val minutes = Duration.between(now, alarm.nextTrigger(now)).toMinutes()
    val hours = minutes / 60
    val mins = minutes % 60
    return when {
        minutes < 1 -> context.getString(R.string.duration_less_than_minute)
        hours > 0 -> context.getString(R.string.duration_hm, hours.toInt(), mins.toInt())
        else -> context.getString(R.string.duration_m, mins.toInt())
    }
}
