package io.github.appsbys.files.ui

import android.app.Application
import android.content.Context
import android.media.MediaScannerConnection
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.appsbys.files.R
import io.github.appsbys.files.data.Entry
import io.github.appsbys.files.data.FileOps
import io.github.appsbys.files.data.IntoItselfException
import io.github.appsbys.files.data.SortBy
import io.github.appsbys.files.data.Volume
import io.github.appsbys.files.data.loadVolumes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The contents of [dir] as last read from disk. */
data class Listing(val dir: File, val entries: List<Entry>)

/** Files waiting to be pasted. [move] = cut instead of copy. */
data class Clip(val files: List<File>, val move: Boolean)

class FilesViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var volumes by mutableStateOf(loadVolumes(app))
        private set
    var dir by mutableStateOf(volumes.first().root)
        private set
    var listing by mutableStateOf<Listing?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var selection by mutableStateOf<Set<File>>(emptySet())
        private set
    var clip by mutableStateOf<Clip?>(null)
        private set
    var showHidden by mutableStateOf(prefs.getBoolean(KEY_HIDDEN, false))
        private set
    var sortBy by mutableStateOf(SortBy.entries.getOrElse(prefs.getInt(KEY_SORT, 0)) { SortBy.Name })
        private set

    private val _messages = Channel<Int>(Channel.BUFFERED)
    val messages: Flow<Int> = _messages.receiveAsFlow()

    private val scrollPositions = mutableMapOf<String, Pair<Int, Int>>()
    private var loadJob: Job? = null

    val volume: Volume get() = volumes.firstOrNull { it.contains(dir) } ?: volumes.first()
    val atRoot: Boolean get() = volumes.any { it.root.path == dir.path }

    init {
        reload()
    }

    // --- Navigation ---

    fun open(target: File) {
        if (target.path == dir.path) return
        dir = target
        selection = emptySet()
        reload()
    }

    /** Goes to the parent folder. Returns false at the top of a storage volume. */
    fun up(): Boolean {
        if (atRoot) return false
        dir.parentFile?.let { open(it) } ?: return false
        return true
    }

    fun refreshVolumes() {
        volumes = loadVolumes(getApplication())
        if (volumes.none { it.contains(dir) }) open(volumes.first().root)
    }

    fun reload() {
        val target = dir
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            val entries = withContext(Dispatchers.IO) { FileOps.list(target, showHidden, sortBy) }
            if (target.path == dir.path) {
                listing = Listing(target, entries)
                val existing = entries.mapTo(HashSet()) { it.file }
                selection = selection.filterTo(HashSet()) { it in existing }
            }
            loading = false
        }
    }

    fun scrollPosition(dir: File): Pair<Int, Int> = scrollPositions[dir.path] ?: (0 to 0)

    fun saveScrollPosition(dir: File, index: Int, offset: Int) {
        scrollPositions[dir.path] = index to offset
    }

    // --- View options ---

    fun setSort(value: SortBy) {
        sortBy = value
        prefs.edit().putInt(KEY_SORT, value.ordinal).apply()
        reload()
    }

    fun toggleHidden() {
        showHidden = !showHidden
        prefs.edit().putBoolean(KEY_HIDDEN, showHidden).apply()
        reload()
    }

    // --- Selection ---

    fun toggle(file: File) {
        selection = if (file in selection) selection - file else selection + file
    }

    fun selectAll() {
        selection = listing?.entries?.mapTo(HashSet()) { it.file } ?: emptySet()
    }

    fun clearSelection() {
        selection = emptySet()
    }

    // --- Operations ---

    fun putSelectionInClip(move: Boolean) {
        if (selection.isEmpty()) return
        clip = Clip(selection.toList(), move)
        selection = emptySet()
    }

    fun cancelClip() {
        clip = null
    }

    fun paste() {
        val c = clip ?: return
        val dest = dir
        clip = null
        operate(if (c.move) R.string.msg_moved else R.string.msg_copied) {
            c.files.flatMap { source ->
                if (c.move) {
                    val target = FileOps.move(source, dest)
                    listOf(source.path, target.path)
                } else {
                    listOf(FileOps.copy(source, dest).path)
                }
            }
        }
    }

    fun delete(files: Collection<File>) {
        selection = emptySet()
        operate(R.string.msg_deleted) {
            files.map { FileOps.delete(it); it.path }
        }
    }

    fun rename(file: File, newName: String) {
        selection = emptySet()
        operate(R.string.msg_renamed) {
            listOf(file.path, FileOps.rename(file, newName).path)
        }
    }

    fun createFolder(name: String) {
        val parent = dir
        operate(R.string.msg_folder_created) {
            FileOps.createFolder(parent, name)
            emptyList()
        }
    }

    /** Runs [block] on a background thread; it returns the paths it touched, for the media index. */
    private fun operate(@StringRes success: Int, block: suspend () -> List<String>) {
        viewModelScope.launch {
            busy = true
            val result = runCatching { withContext(Dispatchers.IO) { block() } }
            busy = false
            result
                .onSuccess { paths ->
                    if (paths.isNotEmpty()) {
                        // Keeps Gallery and other media apps in sync with the change.
                        MediaScannerConnection.scanFile(getApplication(), paths.toTypedArray(), null, null)
                    }
                    _messages.send(success)
                }
                .onFailure { e ->
                    _messages.send(if (e is IntoItselfException) R.string.error_into_itself else R.string.error_operation)
                }
            reload()
        }
    }

    private companion object {
        const val KEY_HIDDEN = "show_hidden"
        const val KEY_SORT = "sort_by"
    }
}
