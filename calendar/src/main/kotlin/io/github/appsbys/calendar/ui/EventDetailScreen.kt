package io.github.appsbys.calendar.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.appsbys.calendar.R
import io.github.appsbys.calendar.data.EventData
import io.github.appsbys.calendar.data.Repeat
import io.github.appsbys.calendar.data.utcDate
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime

private class Loaded(val event: EventData?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailScreen(vm: CalendarViewModel, screen: Screen.Detail, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val formats = rememberFormats()
    val scope = rememberCoroutineScope()
    val loaded by produceState<Loaded?>(null, screen.eventId, vm.version) {
        value = Loaded(vm.loadEvent(screen.eventId))
    }
    var confirmDelete by remember { mutableStateOf(false) }

    val event = loaded?.event
    if (loaded != null && event == null) {
        // Deleted elsewhere (or a stale notification).
        LaunchedEffect(Unit) { if (vm.stack.lastOrNull() == screen) vm.back() }
        return
    }
    val calendar = event?.let { vm.calendar(it.calendarId) }
    val writable = calendar?.writable == true

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = vm::back) { Icon(CalendarIcons.Back, contentDescription = stringResource(R.string.back)) }
                },
                title = {},
                actions = {
                    if (event != null) {
                        IconButton(onClick = {
                            scope.launch {
                                val uri = vm.shareUri(screen.eventId, event.title) ?: return@launch
                                val send = Intent(Intent.ACTION_SEND)
                                    .setType("text/calendar")
                                    .putExtra(Intent.EXTRA_STREAM, uri)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(Intent.createChooser(send, null))
                            }
                        }) { Icon(CalendarIcons.Share, contentDescription = stringResource(R.string.share)) }
                    }
                    if (event != null && writable) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(CalendarIcons.Delete, contentDescription = stringResource(R.string.delete))
                        }
                        IconButton(onClick = { vm.editEvent(screen.eventId) }) {
                            Icon(CalendarIcons.Edit, contentDescription = stringResource(R.string.edit))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (event == null) return@Scaffold
        val color = event.color ?: calendar?.color ?: MaterialTheme.colorScheme.primary.toArgb()

        // The occurrence that was opened, or the event itself.
        val (start, end) = occurrenceTimes(vm, screen, event)
        val today = vm.today
        val firstDay = start.toLocalDate()
        val lastDay = end.toLocalDate()
        val line1: String
        val line2: String?
        if (event.allDay) {
            line1 = if (firstDay == lastDay) formats.longDate(firstDay, today).replaceFirstChar { it.uppercase() }
            else "${formats.mediumDate(firstDay, today)} – ${formats.mediumDate(lastDay, today)}"
            line2 = stringResource(R.string.all_day)
        } else if (firstDay == lastDay) {
            line1 = formats.longDate(firstDay, today).replaceFirstChar { it.uppercase() }
            line2 = "${formats.time(start.toLocalTime())} – ${formats.time(end.toLocalTime())}"
        } else {
            line1 = "${formats.mediumDate(firstDay, today)}, ${formats.time(start.toLocalTime())} –"
            line2 = "${formats.mediumDate(lastDay, today)}, ${formats.time(end.toLocalTime())}"
        }
        val repeat = Repeat.of(event.rrule)

        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            Row(Modifier.padding(start = 20.dp, end = 24.dp, top = 8.dp, bottom = 16.dp)) {
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .size(22.dp)
                        .background(Color(color), RoundedCornerShape(7.dp)),
                )
                Spacer(Modifier.width(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SelectionContainer {
                        Text(
                            event.title.ifBlank { stringResource(R.string.no_title) },
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(line1, style = MaterialTheme.typography.bodyLarge)
                    line2?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (repeat != Repeat.None) {
                        Text(
                            repeatLabel(context, repeat),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (event.location.isNotBlank()) {
                DetailRow(CalendarIcons.Location, onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(event.location))))
                    } catch (_: ActivityNotFoundException) {
                        scope.launch { snackbar.showSnackbar(context.getString(R.string.no_maps_app)) }
                    }
                }) {
                    Text(event.location, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (event.reminders.isNotEmpty()) {
                DetailRow(CalendarIcons.Reminder) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        event.reminders.forEach {
                            Text(reminderLabel(context, it, event.allDay, formats), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            if (calendar != null) {
                DetailRow(CalendarIcons.Calendar) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(calendar.color, 12.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(calendar.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            if (event.description.isNotBlank()) {
                DetailRow(CalendarIcons.Description) {
                    SelectionContainer {
                        Text(event.description, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }

    if (confirmDelete && event != null) {
        val recurring = event.rrule != null && screen.begin >= 0
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(if (recurring) R.string.delete_recurring_title else R.string.delete_event_title)) },
            text = { Text(event.title.ifBlank { stringResource(R.string.no_title) }) },
            confirmButton = {
                Row {
                    if (recurring) {
                        TextButton(onClick = {
                            confirmDelete = false
                            vm.deleteEvent(screen.eventId, screen.begin, onlyThis = true)
                        }) { Text(stringResource(R.string.delete_this_event)) }
                    }
                    TextButton(onClick = {
                        confirmDelete = false
                        vm.deleteEvent(screen.eventId, screen.begin, onlyThis = false)
                    }) {
                        Text(
                            stringResource(if (recurring) R.string.delete_all_events else R.string.delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun occurrenceTimes(vm: CalendarViewModel, screen: Screen.Detail, event: EventData): Pair<LocalDateTime, LocalDateTime> {
    if (screen.begin < 0 || screen.end < 0) return event.start to event.end
    return if (event.allDay) {
        val first = utcDate(screen.begin)
        val last = utcDate(screen.end).minusDays(1).let { if (it.isBefore(first)) first else it }
        first.atStartOfDay() to last.atStartOfDay()
    } else {
        LocalDateTime.ofInstant(Instant.ofEpochMilli(screen.begin), vm.zone) to
            LocalDateTime.ofInstant(Instant.ofEpochMilli(screen.end), vm.zone)
    }
}

@Composable
private fun DetailRow(icon: ImageVector, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 1.dp))
        Spacer(Modifier.width(20.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}
