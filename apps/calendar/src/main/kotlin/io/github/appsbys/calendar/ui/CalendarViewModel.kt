package io.github.appsbys.calendar.ui

import android.app.Application
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.appsbys.calendar.MainActivity
import io.github.appsbys.calendar.R
import io.github.appsbys.calendar.data.CalendarInfo
import io.github.appsbys.calendar.data.CalendarRepository
import io.github.appsbys.calendar.data.EventData
import io.github.appsbys.calendar.data.Ics
import io.github.appsbys.calendar.data.IcsEvent
import io.github.appsbys.calendar.data.Occurrence
import io.github.appsbys.calendar.data.Prefs
import io.github.appsbys.calendar.data.utcDate
import io.github.appsbys.calendar.reminders.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

enum class ViewMode { Agenda, Day, Week, Month }

sealed interface Screen {
    data object Main : Screen
    /** One occurrence of an event; [begin] is -1 when only the event is known. */
    data class Detail(val eventId: Long, val begin: Long, val end: Long) : Screen
    data object Edit : Screen
}

data class PendingImport(val events: List<IcsEvent>, val calendarId: Long?)

class CalendarViewModel(private val app: Application) : AndroidViewModel(app) {

    private val repo = CalendarRepository(app)
    private val prefs = Prefs(app)

    val zone: ZoneId get() = ZoneId.systemDefault()
    val firstDayOfWeek: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek

    var stack by mutableStateOf<List<Screen>>(listOf(Screen.Main))
        private set
    var mode by mutableStateOf(prefs.mode?.let { m -> ViewMode.entries.firstOrNull { it.name == m } } ?: ViewMode.Month)
        private set
    /** The date the current view is about; the title shows its month. */
    var anchor by mutableStateOf(LocalDate.now())
    /** Bumped when the views should scroll to [anchor]. */
    var jumpToken by mutableIntStateOf(0)
        private set
    var today by mutableStateOf(LocalDate.now())
        private set
    var calendars by mutableStateOf<List<CalendarInfo>>(emptyList())
        private set
    var hidden by mutableStateOf(prefs.hidden)
        private set
    /** Bumped after every change in the calendar database, so open screens reload. */
    var version by mutableIntStateOf(0)
        private set
    /** Vertical scroll of the day/week grid, shared between pages; -1 until first shown. */
    var gridScroll by mutableIntStateOf(-1)

    var draft by mutableStateOf<EventData?>(null)
        private set
    private var draftOriginal: EventData? = null
    val draftDirty: Boolean get() = draft != draftOriginal

    var pendingImport by mutableStateOf<PendingImport?>(null)
        private set

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    private var started = false
    private var queuedIntent: Intent? = null
    private var reloadJob: Job? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            reloadJob?.cancel()
            reloadJob = viewModelScope.launch {
                delay(300)
                reloadCalendars()
                version++
                Reminders.refresh(app)
            }
        }
    }

    /** Called once the calendar permission is granted. */
    fun start() {
        if (started) return
        started = true
        Reminders.createChannel(app)
        app.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (!prefs.createdDefault) {
                    if (repo.calendars().none { it.ownedLocal }) {
                        repo.createCalendar(app.getString(R.string.default_calendar_name), EventPalette[0])
                    }
                    prefs.createdDefault = true
                }
            }
            reloadCalendars()
            version++
            Reminders.refresh(app)
            queuedIntent?.let { queuedIntent = null; process(it) }
        }
    }

    override fun onCleared() {
        if (started) app.contentResolver.unregisterContentObserver(observer)
    }

    private suspend fun reloadCalendars() {
        calendars = withContext(Dispatchers.IO) { repo.calendars() }
    }

    fun refreshToday() {
        val now = LocalDate.now()
        if (now != today) today = now
    }

    private fun message(res: Int, vararg args: Any) {
        messageChannel.trySend(app.getString(res, *args))
    }

    // ------------------------------------------------------------- navigation

    fun push(screen: Screen) {
        stack = stack + screen
    }

    fun back() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    fun changeMode(newMode: ViewMode) {
        mode = newMode
        prefs.mode = newMode.name
    }

    fun jumpTo(date: LocalDate) {
        anchor = date
        jumpToken++
    }

    fun openDay(date: LocalDate) {
        anchor = date
        changeMode(ViewMode.Day)
    }

    /** A pager settled on the period [start, endExclusive); keeps [anchor] inside it. */
    fun onPeriodShown(start: LocalDate, endExclusive: LocalDate, preferred: LocalDate = start) {
        if (anchor.isBefore(start) || !anchor.isBefore(endExclusive)) {
            anchor = if (today >= start && today < endExclusive) today else preferred
        }
    }

    fun showOccurrence(o: Occurrence) = push(Screen.Detail(o.eventId, o.begin, o.end))

    // ------------------------------------------------------------- data

    suspend fun occurrences(from: LocalDate, toExclusive: LocalDate): List<Occurrence> = withContext(Dispatchers.IO) {
        val begin = from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = toExclusive.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val hiddenNow = hidden
        repo.instances(begin, end).filter { it.calendarId !in hiddenNow }
    }

    suspend fun loadEvent(id: Long): EventData? = withContext(Dispatchers.IO) { repo.event(id) }

    fun calendar(id: Long): CalendarInfo? = calendars.firstOrNull { it.id == id }

    val writableCalendars: List<CalendarInfo> get() = calendars.filter { it.writable }

    private fun defaultCalendar(): CalendarInfo? {
        val writable = writableCalendars
        return writable.firstOrNull { it.id == prefs.lastCalendar }
            ?: writable.firstOrNull { it.ownedLocal }
            ?: writable.firstOrNull()
    }

    fun toggleCalendar(id: Long) {
        hidden = if (id in hidden) hidden - id else hidden + id
        prefs.hidden = hidden
    }

    // ------------------------------------------------------------- editing

    fun newEvent(
        start: LocalDateTime? = null,
        end: LocalDateTime? = null,
        allDay: Boolean = false,
        title: String = "",
        location: String = "",
        description: String = "",
    ) {
        val calendar = defaultCalendar()
        if (calendar == null) {
            message(R.string.no_writable_calendar)
            return
        }
        val begin = start ?: run {
            val now = LocalTime.now()
            val hour = if (anchor == today) (now.hour + 1).coerceAtMost(23) else 9
            anchor.atTime(hour, 0)
        }
        val finish = end?.takeIf { !it.isBefore(begin) } ?: if (allDay) begin else begin.plusHours(1)
        val data = EventData(
            id = null,
            calendarId = calendar.id,
            title = title,
            description = description,
            location = location,
            allDay = allDay,
            start = if (allDay) begin.toLocalDate().atStartOfDay() else begin,
            end = if (allDay) finish.toLocalDate().atStartOfDay() else finish,
            rrule = null,
            color = null,
            reminders = if (allDay) emptyList() else listOf(CalendarRepository.DEFAULT_REMINDER),
        )
        draft = data
        draftOriginal = data
        push(Screen.Edit)
    }

    fun editEvent(id: Long) {
        viewModelScope.launch {
            val data = loadEvent(id) ?: return@launch
            draft = data
            draftOriginal = data
            push(Screen.Edit)
        }
    }

    fun updateDraft(change: (EventData) -> EventData) {
        draft = draft?.let(change)
    }

    fun discardDraft() {
        draft = null
        draftOriginal = null
        if (stack.lastOrNull() == Screen.Edit) back()
    }

    fun saveDraft() {
        val d = draft ?: return
        val fixed = if (d.end.isBefore(d.start)) d.copy(end = if (d.allDay) d.start else d.start.plusHours(1)) else d
        draft = null
        draftOriginal = null
        if (stack.lastOrNull() == Screen.Edit) back()
        prefs.lastCalendar = fixed.calendarId
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) { runCatching { repo.save(fixed) }.getOrNull() }
            if (id == null) {
                message(R.string.save_failed)
                return@launch
            }
            message(R.string.event_saved)
            // An event moved to another calendar gets a new id: leave its old detail screen.
            stack = stack.filterNot { it is Screen.Detail && it.eventId == fixed.id && id != fixed.id }
            Reminders.refresh(app)
        }
    }

    fun deleteEvent(eventId: Long, begin: Long, onlyThis: Boolean) {
        stack = stack.filterNot { it is Screen.Detail && it.eventId == eventId }.ifEmpty { listOf(Screen.Main) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (onlyThis) repo.deleteOccurrence(eventId, begin) else repo.deleteEvent(eventId)
            }
            message(R.string.event_deleted)
            Reminders.refresh(app)
        }
    }

    // ------------------------------------------------------------- calendars

    fun createCalendar(name: String, color: Int) = viewModelScope.launch {
        withContext(Dispatchers.IO) { repo.createCalendar(name, color) }
        reloadCalendars()
    }

    fun updateCalendar(id: Long, name: String, color: Int) = viewModelScope.launch {
        withContext(Dispatchers.IO) { repo.updateCalendar(id, name, color) }
        reloadCalendars()
        version++
    }

    fun deleteCalendar(id: Long) = viewModelScope.launch {
        withContext(Dispatchers.IO) { repo.deleteCalendar(id) }
        reloadCalendars()
        version++
        message(R.string.calendar_deleted)
    }

    // ------------------------------------------------------------- import / export

    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            val events = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                }.getOrNull()?.let { Ics.parse(it, zone) }
            }
            when {
                events == null -> message(R.string.import_failed)
                events.isEmpty() -> message(R.string.import_empty)
                else -> pendingImport = PendingImport(events, defaultCalendar()?.id)
            }
        }
    }

    fun chooseImportCalendar(id: Long) {
        pendingImport = pendingImport?.copy(calendarId = id)
    }

    fun confirmImport(confirm: Boolean) {
        val pending = pendingImport ?: return
        pendingImport = null
        val calendarId = pending.calendarId
        if (!confirm || calendarId == null) return
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { repo.import(pending.events, calendarId) }
            messageChannel.trySend(app.resources.getQuantityString(R.plurals.events_imported, count, count))
            Reminders.refresh(app)
        }
    }

    fun exportFileName(): String = "calendar-" + LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) + ".ics"

    /** Writes the events of the calendars shown in the drawer. */
    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    val ids = calendars.map { it.id }.filter { it !in hidden }
                    val events = repo.export(ids)
                    app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(Ics.write(events).toByteArray()) }
                    events.size
                }.getOrNull()
            }
            if (count == null) message(R.string.export_failed)
            else messageChannel.trySend(app.resources.getQuantityString(R.plurals.events_exported, count, count))
        }
    }

    /** An .ics file of one event, shared through the FileProvider. */
    suspend fun shareUri(eventId: Long, title: String): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val events = repo.export(emptyList(), eventId)
            if (events.isEmpty()) return@runCatching null
            val dir = File(app.cacheDir, "shared").apply { mkdirs() }
            val safe = title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(40).ifEmpty { "event" }
            val file = File(dir, "$safe.ics")
            file.writeText(Ics.write(events))
            FileProvider.getUriForFile(app, app.packageName + ".files", file)
        }.getOrNull()
    }

    // ------------------------------------------------------------- intents

    fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (!started) queuedIntent = intent else process(intent)
    }

    private fun process(intent: Intent) {
        val data = intent.data
        val action = intent.action
        when {
            action == MainActivity.ACTION_SHOW_EVENT -> {
                val id = intent.getLongExtra(MainActivity.EXTRA_EVENT_ID, -1)
                if (id >= 0) {
                    stack = listOf(
                        Screen.Main,
                        Screen.Detail(id, intent.getLongExtra(MainActivity.EXTRA_BEGIN, -1), intent.getLongExtra(MainActivity.EXTRA_END, -1)),
                    )
                }
            }
            data != null && data.authority == CalendarContract.AUTHORITY -> {
                val segments = data.pathSegments
                val id = segments.getOrNull(1)?.toLongOrNull()
                when {
                    segments.firstOrNull() == "time" && id != null -> {
                        stack = listOf(Screen.Main)
                        anchor = Instant.ofEpochMilli(id).atZone(zone).toLocalDate()
                        changeMode(ViewMode.Day)
                        jumpToken++
                    }
                    segments.firstOrNull() == "events" && id != null && action == Intent.ACTION_EDIT -> editEvent(id)
                    segments.firstOrNull() == "events" && id != null -> push(
                        Screen.Detail(
                            id,
                            intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1),
                            intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1),
                        ),
                    )
                    action == Intent.ACTION_INSERT || action == Intent.ACTION_EDIT -> newFromIntent(intent)
                }
            }
            action == Intent.ACTION_INSERT || action == Intent.ACTION_EDIT -> newFromIntent(intent)
            action == Intent.ACTION_VIEW && data != null -> importFrom(data)
        }
    }

    private fun newFromIntent(intent: Intent) {
        val allDay = intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
        fun time(key: String): LocalDateTime? {
            val millis = intent.getLongExtra(key, -1)
            if (millis < 0) return null
            return if (allDay && millis % Ics.DAY == 0L) utcDate(millis).atStartOfDay()
            else LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
        }
        var end = time(CalendarContract.EXTRA_EVENT_END_TIME)
        // For all-day events the end time is usually midnight after the last day.
        if (allDay && end != null) end = end.minusDays(1).takeIf { !it.isBefore(time(CalendarContract.EXTRA_EVENT_BEGIN_TIME) ?: it) } ?: end
        stack = listOf(Screen.Main)
        newEvent(
            start = time(CalendarContract.EXTRA_EVENT_BEGIN_TIME),
            end = end,
            allDay = allDay,
            title = intent.getStringExtra(Events.TITLE).orEmpty(),
            location = intent.getStringExtra(Events.EVENT_LOCATION).orEmpty(),
            description = intent.getStringExtra(Events.DESCRIPTION).orEmpty(),
        )
    }
}
