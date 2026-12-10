package io.github.appsbys.calendar.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.appsbys.calendar.R
import io.github.appsbys.calendar.data.CalendarInfo
import kotlinx.coroutines.launch

private val calendarPermissions = arrayOf(
    Manifest.permission.READ_CALENDAR,
    Manifest.permission.WRITE_CALENDAR,
)

/** Asks for the calendar permission, then shows the screen on top of the navigation stack. */
@Composable
fun CalendarApp(vm: CalendarViewModel) {
    val context = LocalContext.current
    fun hasPermission() = calendarPermissions.all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }
    var granted by remember { mutableStateOf(hasPermission()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = hasPermission()
        vm.refreshToday()
    }

    if (!granted) {
        PermissionScreen(onResult = { granted = hasPermission() })
        return
    }
    LaunchedEffect(Unit) { vm.start() }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    BackHandler(enabled = vm.stack.size > 1 && vm.stack.last() != Screen.Edit) { vm.back() }

    AnimatedContent(
        targetState = vm.stack.last(),
        transitionSpec = {
            (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.97f)) togetherWith fadeOut(tween(120))
        },
        label = "screen",
    ) { screen ->
        when (screen) {
            Screen.Main -> MainScreen(vm, snackbar)
            is Screen.Detail -> EventDetailScreen(vm, screen, snackbar)
            Screen.Edit -> EventEditScreen(vm)
        }
    }

    vm.pendingImport?.let { ImportDialog(vm, it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(vm: CalendarViewModel, snackbar: SnackbarHostState) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val formats = rememberFormats()
    var pickDate by remember { mutableStateOf(false) }
    var modeMenu by remember { mutableStateOf(false) }
    var calendarDialog by remember { mutableStateOf<CalendarDialogState?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importFrom)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        uri?.let(vm::exportTo)
    }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            DrawerContent(
                vm = vm,
                onMode = { vm.changeMode(it); scope.launch { drawer.close() } },
                onEditCalendar = { calendarDialog = CalendarDialogState(it) },
                onNewCalendar = { calendarDialog = CalendarDialogState(null) },
                onImport = {
                    scope.launch { drawer.close() }
                    importLauncher.launch(arrayOf("text/calendar", "text/x-vcalendar", "application/ics", "application/octet-stream", "text/plain"))
                },
                onExport = {
                    scope.launch { drawer.close() }
                    exportLauncher.launch(vm.exportFileName())
                },
            )
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawer.open() } }) {
                            Icon(CalendarIcons.Menu, contentDescription = stringResource(R.string.menu))
                        }
                    },
                    title = {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { pickDate = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                vm.anchor.format(formats.monthYear).replaceFirstChar { it.uppercase() },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(CalendarIcons.Dropdown, contentDescription = null)
                        }
                    },
                    actions = {
                        IconButton(onClick = { vm.jumpTo(vm.today) }) {
                            TodayIcon(vm.today.dayOfMonth)
                        }
                        Box {
                            IconButton(onClick = { modeMenu = true }) {
                                Icon(modeIcon(vm.mode), contentDescription = stringResource(R.string.change_view))
                            }
                            DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                                ViewMode.entries.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(modeLabel(m))) },
                                        leadingIcon = { Icon(modeIcon(m), contentDescription = null) },
                                        trailingIcon = { if (m == vm.mode) Icon(CalendarIcons.Check, contentDescription = null) },
                                        onClick = { vm.changeMode(m); modeMenu = false },
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { vm.newEvent() },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(CalendarIcons.Add, contentDescription = stringResource(R.string.new_event))
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (vm.mode) {
                    ViewMode.Month -> MonthView(vm)
                    ViewMode.Week -> TimeGridView(vm, 7)
                    ViewMode.Day -> TimeGridView(vm, 1)
                    ViewMode.Agenda -> AgendaView(vm)
                }
            }
        }
    }

    if (pickDate) {
        DatePickDialog(vm.anchor, onPick = vm::jumpTo, onDismiss = { pickDate = false })
    }
    calendarDialog?.let { state ->
        val cal = state.calendar
        CalendarDialog(
            calendar = cal,
            canDelete = vm.calendars.count { it.ownedLocal } > 1,
            onSave = { name, color ->
                if (cal == null) vm.createCalendar(name, color) else vm.updateCalendar(cal.id, name, color)
            },
            onDelete = { cal?.let { vm.deleteCalendar(it.id) } },
            onDismiss = { calendarDialog = null },
        )
    }
}

private class CalendarDialogState(val calendar: CalendarInfo?)

private fun modeIcon(mode: ViewMode) = when (mode) {
    ViewMode.Agenda -> CalendarIcons.ViewAgenda
    ViewMode.Day -> CalendarIcons.ViewDay
    ViewMode.Week -> CalendarIcons.ViewWeek
    ViewMode.Month -> CalendarIcons.ViewMonth
}

private fun modeLabel(mode: ViewMode) = when (mode) {
    ViewMode.Agenda -> R.string.view_agenda
    ViewMode.Day -> R.string.view_day
    ViewMode.Week -> R.string.view_week
    ViewMode.Month -> R.string.view_month
}

/** A small page with today's day number, like a desk calendar. */
@Composable
private fun TodayIcon(day: Int) {
    Box(
        Modifier
            .size(22.dp)
            .border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.toString(),
            fontSize = 11.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DrawerContent(
    vm: CalendarViewModel,
    onMode: (ViewMode) -> Unit,
    onEditCalendar: (CalendarInfo) -> Unit,
    onNewCalendar: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
) {
    ModalDrawerSheet {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                stringResource(R.string.app_name),
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            listOf(ViewMode.Agenda, ViewMode.Day, ViewMode.Week, ViewMode.Month).forEach { m ->
                NavigationDrawerItem(
                    label = { Text(stringResource(modeLabel(m))) },
                    icon = { Icon(modeIcon(m), contentDescription = null) },
                    selected = vm.mode == m,
                    onClick = { onMode(m) },
                )
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            Text(
                stringResource(R.string.calendars),
                modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            vm.calendars.forEach { cal ->
                CalendarRow(
                    cal,
                    checked = cal.id !in vm.hidden,
                    onToggle = { vm.toggleCalendar(cal.id) },
                    onEdit = if (cal.ownedLocal) ({ onEditCalendar(cal) }) else null,
                )
            }
            NavigationDrawerItem(
                label = { Text(stringResource(R.string.new_calendar)) },
                icon = { Icon(CalendarIcons.Add, contentDescription = null) },
                selected = false,
                onClick = onNewCalendar,
            )
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            NavigationDrawerItem(
                label = { Text(stringResource(R.string.import_ics)) },
                icon = { Icon(CalendarIcons.Import, contentDescription = null) },
                selected = false,
                onClick = onImport,
            )
            NavigationDrawerItem(
                label = { Text(stringResource(R.string.export_ics)) },
                icon = { Icon(CalendarIcons.Export, contentDescription = null) },
                selected = false,
                onClick = onExport,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CalendarRow(cal: CalendarInfo, checked: Boolean, onToggle: () -> Unit, onEdit: (() -> Unit)?) {
    val color = Color(cal.color)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = color, uncheckedColor = color, checkmarkColor = contentColorOn(color)),
        )
        Column(Modifier.weight(1f)) {
            Text(cal.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!cal.ownedLocal && cal.accountName.isNotBlank() && cal.accountName != cal.name) {
                Text(
                    cal.accountName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onEdit != null) {
            IconButton(onClick = onEdit) {
                Icon(CalendarIcons.Edit, contentDescription = stringResource(R.string.edit_calendar), modifier = Modifier.size(20.dp))
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun PermissionScreen(onResult: () -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onResult()
    }
    // Ask right away the first time; the button is there if the user said no.
    LaunchedEffect(Unit) {
        launcher.launch(calendarPermissions + Manifest.permission.POST_NOTIFICATIONS)
    }
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .safeDrawingPadding()
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                CalendarIcons.Calendar,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.permission_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.permission_body),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { launcher.launch(calendarPermissions + Manifest.permission.POST_NOTIFICATIONS) }) {
                Text(stringResource(R.string.permission_grant))
            }
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            }) {
                Text(stringResource(R.string.permission_settings))
            }
        }
    }
}
