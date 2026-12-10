package io.github.appsbys.calendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.appsbys.calendar.R
import io.github.appsbys.calendar.data.CalendarRepository
import io.github.appsbys.calendar.data.EventData
import io.github.appsbys.calendar.data.Repeat
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

private enum class Pick { StartDate, StartTime, EndDate, EndTime }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditScreen(vm: CalendarViewModel) {
    val d = vm.draft
    if (d == null) {
        LaunchedEffect(Unit) { vm.discardDraft() }
        return
    }
    val context = LocalContext.current
    val formats = rememberFormats()
    var confirmDiscard by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<Pick?>(null) }

    fun close() {
        if (vm.draftDirty) confirmDiscard = true else vm.discardDraft()
    }
    BackHandler { close() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = ::close) { Icon(CalendarIcons.Close, contentDescription = stringResource(R.string.cancel)) }
                },
                title = { Text(stringResource(if (d.id == null) R.string.new_event else R.string.edit_event)) },
                actions = {
                    Button(onClick = vm::saveDraft, modifier = Modifier.padding(end = 8.dp)) {
                        Text(stringResource(R.string.save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            PlainField(
                value = d.title,
                onChange = { t -> vm.updateDraft { it.copy(title = t) } },
                placeholder = stringResource(R.string.add_title),
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 56.dp, end = 8.dp),
                capitalize = true,
            )
            Divider()

            CalendarPicker(vm, d)
            Divider()

            // When
            FieldRow(CalendarIcons.Time) {
                Text(stringResource(R.string.all_day), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = d.allDay, onCheckedChange = { allDay -> vm.updateDraft { toggleAllDay(it, allDay) } })
            }
            DateTimeRow(
                date = formats.mediumDate(d.start.toLocalDate()),
                time = if (d.allDay) null else formats.time(d.start.toLocalTime()),
                onDate = { pick = Pick.StartDate },
                onTime = { pick = Pick.StartTime },
                error = false,
            )
            DateTimeRow(
                date = formats.mediumDate(d.end.toLocalDate()),
                time = if (d.allDay) null else formats.time(d.end.toLocalTime()),
                onDate = { pick = Pick.EndDate },
                onTime = { pick = Pick.EndTime },
                error = d.end.isBefore(d.start),
            )
            run {
                val current = Repeat.of(d.rrule)
                var open by remember { mutableStateOf(false) }
                FieldRow(CalendarIcons.Repeat, onClick = { open = true }) {
                    Text(repeatLabel(context, current), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        Repeat.entries.filter { it != Repeat.Custom || current == Repeat.Custom }.forEach { r ->
                            DropdownMenuItem(
                                text = { Text(repeatLabel(context, r)) },
                                trailingIcon = { if (r == current) Icon(CalendarIcons.Check, contentDescription = null) },
                                onClick = {
                                    open = false
                                    if (r != Repeat.Custom) vm.updateDraft { it.copy(rrule = r.rrule) }
                                },
                            )
                        }
                    }
                }
            }
            Divider()

            FieldRow(CalendarIcons.Location) {
                PlainField(
                    value = d.location,
                    onChange = { t -> vm.updateDraft { it.copy(location = t) } },
                    placeholder = stringResource(R.string.add_location),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                    capitalize = true,
                    compact = true,
                )
            }
            Divider()

            Reminders(vm, d)
            Divider()

            ColorRow(vm, d)
            Divider()

            FieldRow(CalendarIcons.Description) {
                PlainField(
                    value = d.description,
                    onChange = { t -> vm.updateDraft { it.copy(description = t) } },
                    placeholder = stringResource(R.string.add_description),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                    singleLine = false,
                    capitalize = true,
                    compact = true,
                )
            }
        }
    }

    when (pick) {
        Pick.StartDate -> DatePickDialog(d.start.toLocalDate(), { date -> vm.updateDraft { moveStart(it, date.atTime(it.start.toLocalTime())) } }, { pick = null })
        Pick.StartTime -> TimePickDialog(d.start.toLocalTime(), { t -> vm.updateDraft { moveStart(it, it.start.toLocalDate().atTime(t)) } }, { pick = null })
        Pick.EndDate -> DatePickDialog(d.end.toLocalDate(), { date -> vm.updateDraft { setEnd(it, date.atTime(it.end.toLocalTime())) } }, { pick = null })
        Pick.EndTime -> TimePickDialog(d.end.toLocalTime(), { t -> vm.updateDraft { setEnd(it, it.end.toLocalDate().atTime(t)) } }, { pick = null })
        null -> Unit
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.discard_title)) },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; vm.discardDraft() }) { Text(stringResource(R.string.discard)) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.keep_editing)) } },
        )
    }
}

// ---------------------------------------------------------------- draft changes

/** Moving the start keeps the duration, like most calendars do. */
private fun moveStart(d: EventData, start: LocalDateTime): EventData {
    val length = Duration.between(d.start, d.end).let { if (it.isNegative) Duration.ZERO else it }
    return d.copy(start = start, end = start.plus(length))
}

private fun setEnd(d: EventData, end: LocalDateTime): EventData =
    if (end.isBefore(d.start)) {
        // Picking an end before the start moves the start back, keeping the duration.
        val length = Duration.between(d.start, d.end).let { if (it.isNegative) Duration.ZERO else it }
        d.copy(start = end.minus(length), end = end)
    } else d.copy(end = end)

private fun toggleAllDay(d: EventData, allDay: Boolean): EventData {
    if (allDay == d.allDay) return d
    return if (allDay) {
        d.copy(
            allDay = true,
            start = d.start.toLocalDate().atStartOfDay(),
            end = d.end.toLocalDate().atStartOfDay(),
            // Reminders count from midnight for all-day events, so the old ones wouldn't mean the same.
            reminders = emptyList(),
        )
    } else {
        val start = d.start.toLocalDate().atTime(LocalTime.of(9, 0))
        val end = if (d.end.toLocalDate() == d.start.toLocalDate()) start.plusHours(1) else d.end.toLocalDate().atTime(10, 0)
        d.copy(allDay = false, start = start, end = end, reminders = listOf(CalendarRepository.DEFAULT_REMINDER))
    }
}

// ---------------------------------------------------------------- pieces

@Composable
private fun Divider() = HorizontalDivider(
    Modifier.padding(start = 56.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
)

@Composable
private fun FieldRow(icon: ImageVector?, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(40.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
    }
}

@Composable
private fun PlainField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    capitalize: Boolean = false,
    compact: Boolean = false,
) {
    val transparent = Color.Transparent
    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, style = textStyle) },
        textStyle = textStyle,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = if (capitalize) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
        ),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = transparent,
            unfocusedContainerColor = transparent,
            focusedIndicatorColor = transparent,
            unfocusedIndicatorColor = transparent,
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(if (compact) Modifier.padding(start = 0.dp) else Modifier.padding(vertical = 8.dp)),
    )
}

@Composable
private fun DateTimeRow(date: String, time: String?, onDate: () -> Unit, onTime: () -> Unit, error: Boolean) {
    val color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    FieldRow(null) {
        Text(
            date,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onDate)
                .padding(horizontal = 6.dp, vertical = 10.dp),
        )
        if (time != null) {
            Text(
                time,
                style = MaterialTheme.typography.bodyLarge,
                color = color,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onTime)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun CalendarPicker(vm: CalendarViewModel, d: EventData) {
    val calendar = vm.calendar(d.calendarId)
    val choices = vm.writableCalendars
    var open by remember { mutableStateOf(false) }
    FieldRow(CalendarIcons.Calendar, onClick = { if (choices.size > 1) open = true }) {
        ColorDot(calendar?.color ?: EventPalette[0], 12.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            calendar?.name.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (choices.size > 1) Icon(CalendarIcons.Dropdown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { cal ->
                DropdownMenuItem(
                    text = { Text(cal.name) },
                    leadingIcon = { ColorDot(cal.color, 12.dp) },
                    onClick = {
                        open = false
                        vm.updateDraft { it.copy(calendarId = cal.id) }
                    },
                )
            }
        }
    }
}

@Composable
private fun Reminders(vm: CalendarViewModel, d: EventData) {
    val context = LocalContext.current
    val formats = rememberFormats()
    var open by remember { mutableStateOf(false) }
    d.reminders.sorted().forEachIndexed { i, minutes ->
        FieldRow(if (i == 0) CalendarIcons.Reminder else null) {
            Text(
                reminderLabel(context, minutes, d.allDay, formats),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).padding(start = 6.dp),
            )
            IconButton(onClick = { vm.updateDraft { it.copy(reminders = it.reminders - minutes) } }) {
                Icon(CalendarIcons.Close, contentDescription = stringResource(R.string.remove_reminder), modifier = Modifier.size(20.dp))
            }
        }
    }
    FieldRow(if (d.reminders.isEmpty()) CalendarIcons.Reminder else null, onClick = { open = true }) {
        Text(
            stringResource(R.string.add_reminder),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(start = 6.dp),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            reminderChoices(d.allDay).filter { it !in d.reminders }.forEach { minutes ->
                DropdownMenuItem(
                    text = { Text(reminderLabel(context, minutes, d.allDay, formats)) },
                    onClick = {
                        open = false
                        vm.updateDraft { it.copy(reminders = (it.reminders + minutes).sorted()) }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorRow(vm: CalendarViewModel, d: EventData) {
    val calendarColor = vm.calendar(d.calendarId)?.color ?: EventPalette[0]
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
        Box(Modifier.width(40.dp)) {
            Icon(CalendarIcons.Color, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // First swatch: follow the calendar's color.
                val auto = d.color == null
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(calendarColor))
                        .border(2.dp, if (auto) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                        .clickable { vm.updateDraft { it.copy(color = null) } },
                    contentAlignment = Alignment.Center,
                ) {
                    if (auto) Icon(CalendarIcons.Check, contentDescription = null, tint = contentColorOn(Color(calendarColor)), modifier = Modifier.size(20.dp))
                }
                EventPalette.filter { it != calendarColor }.forEach { c ->
                    val selected = d.color == c
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .clickable { vm.updateDraft { it.copy(color = c) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(CalendarIcons.Check, contentDescription = null, tint = contentColorOn(Color(c)), modifier = Modifier.size(20.dp))
                    }
                }
            }
            Text(
                stringResource(if (d.color == null) R.string.color_calendar else R.string.color_custom),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
