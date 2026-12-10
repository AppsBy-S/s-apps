package io.github.appsbys.notes

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.appsbys.notes.data.Note
import io.github.appsbys.notes.data.NoteDatabase
import io.github.appsbys.notes.data.asText
import io.github.appsbys.notes.data.isBlank
import io.github.appsbys.notes.data.matches
import io.github.appsbys.notes.data.noteText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The note currently open in the editor. */
data class EditorState(
    val id: Long,
    val title: String,
    val content: String,
    val pinned: Boolean,
    val updatedAt: Long,
) {
    val isBlank: Boolean get() = title.isBlank() && content.isBlank()
    val text: String get() = noteText(title, content)

    constructor(note: Note) : this(note.id, note.title, note.content, note.pinned, note.updatedAt)
}

sealed interface NotesEvent {
    data class Deleted(val note: Note) : NotesEvent
    data class Exported(val count: Int) : NotesEvent
    data object ExportFailed : NotesEvent
}

class NotesViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = NoteDatabase.get(app).notes()
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val writeLock = Mutex()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Notes matching the search, pinned first; null while loading. */
    val notes: StateFlow<List<Note>?> = combine(dao.observeAll(), _query) { all, q ->
        all.filter { !it.isBlank() && it.matches(q) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _grid = MutableStateFlow(prefs.getBoolean(KEY_GRID, true))
    val grid: StateFlow<Boolean> = _grid.asStateFlow()

    var editor by mutableStateOf<EditorState?>(null)
        private set

    private var saveJob: Job? = null

    private val _events = Channel<NotesEvent>(Channel.BUFFERED)
    val events: Flow<NotesEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch { writeLock.withLock { dao.deleteBlank() } }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun toggleLayout() {
        val value = !_grid.value
        _grid.value = value
        prefs.edit { putBoolean(KEY_GRID, value) }
    }

    // ---- Editor ----

    /** Creates a note right away so every later save is a simple update. */
    fun newNote(title: String = "", content: String = "") {
        viewModelScope.launch {
            val note = Note(title = title, content = content)
            val id = writeLock.withLock { dao.insert(note) }
            editor = EditorState(note.copy(id = id))
        }
    }

    fun openNote(id: Long) {
        viewModelScope.launch {
            dao.get(id)?.let { editor = EditorState(it) }
        }
    }

    fun onTitleChange(value: String) {
        editor = editor?.copy(title = value)
        scheduleSave()
    }

    fun onContentChange(value: String) {
        editor = editor?.copy(content = value)
        scheduleSave()
    }

    fun toggleEditorPin() {
        val state = editor ?: return
        editor = state.copy(pinned = !state.pinned)
        setPinned(state.id, !state.pinned)
    }

    fun closeEditor() {
        val state = editor ?: return
        saveJob?.cancel()
        editor = null
        viewModelScope.launch {
            if (state.isBlank) {
                writeLock.withLock { dao.delete(state.id) }
            } else {
                save(state)
            }
        }
    }

    fun deleteFromEditor() {
        val state = editor ?: return
        saveJob?.cancel()
        editor = null
        viewModelScope.launch {
            val note = writeLock.withLock {
                val saved = dao.get(state.id)
                dao.delete(state.id)
                saved?.copy(title = state.title, content = state.content)
            }
            if (note != null && !note.isBlank()) _events.send(NotesEvent.Deleted(note))
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            editor?.let { save(it) }
        }
    }

    private suspend fun save(state: EditorState) = writeLock.withLock {
        val saved = dao.get(state.id) ?: return@withLock
        if (saved.title != state.title || saved.content != state.content) {
            val now = System.currentTimeMillis()
            dao.update(saved.copy(title = state.title, content = state.content, updatedAt = now))
            if (editor?.id == state.id) editor = editor?.copy(updatedAt = now)
        }
    }

    // ---- List actions ----

    fun setPinned(id: Long, pinned: Boolean) {
        viewModelScope.launch { writeLock.withLock { dao.setPinned(id, pinned) } }
    }

    fun delete(note: Note) {
        viewModelScope.launch {
            writeLock.withLock { dao.delete(note.id) }
            _events.send(NotesEvent.Deleted(note))
        }
    }

    fun restore(note: Note) {
        viewModelScope.launch { writeLock.withLock { dao.insert(note) } }
    }

    fun exportAll(uri: Uri) {
        viewModelScope.launch {
            val event = runCatching {
                val all = dao.getAll().filterNot { it.isBlank() }
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    val stream = resolver.openOutputStream(uri, "wt") ?: error("Cannot open $uri")
                    stream.bufferedWriter().use { writer ->
                        writer.write(all.joinToString(separator = "\n\n---\n\n") { it.asText() })
                        writer.write("\n")
                    }
                }
                NotesEvent.Exported(all.size)
            }.getOrElse { NotesEvent.ExportFailed }
            _events.send(event)
        }
    }

    private companion object {
        const val KEY_GRID = "grid"
        const val SAVE_DELAY_MS = 600L
    }
}
