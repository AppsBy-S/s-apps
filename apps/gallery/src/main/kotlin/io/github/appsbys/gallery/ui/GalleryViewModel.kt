package io.github.appsbys.gallery.ui

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.appsbys.gallery.data.Album
import io.github.appsbys.gallery.data.MediaItem
import io.github.appsbys.gallery.data.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab { Photos, Albums }

/** Which list of media a grid or the viewer shows. */
sealed interface Source {
    data object All : Source
    data class InAlbum(val id: String, val name: String?) : Source
    data object Trash : Source
}

data class ViewerTarget(val source: Source, val itemId: Long)

class GalleryViewModel(app: Application) : AndroidViewModel(app) {

    var items by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var albums by mutableStateOf<List<Album>>(emptyList())
        private set
    var trash by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set

    // Navigation: tabs at the bottom, an album or the trash on top, and the viewer on top of that.
    var tab by mutableStateOf(Tab.Photos)
    var openSource by mutableStateOf<Source?>(null)
    var viewer by mutableStateOf<ViewerTarget?>(null)

    private var loadJob: Job? = null
    private var observer: ContentObserver? = null

    /** Starts watching MediaStore (once) and reloads everything. */
    fun refresh() {
        if (observer == null) {
            val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    // Changes often come in bursts (e.g. a camera burst), so wait a little.
                    reload(delayMs = 400)
                }
            }
            getApplication<Application>().contentResolver
                .registerContentObserver(MediaRepository.filesUri, true, o)
            observer = o
        }
        reload()
    }

    private fun reload(delayMs: Long = 0) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            delay(delayMs)
            val context = getApplication<Application>()
            val (all, trashed) = withContext(Dispatchers.IO) {
                MediaRepository.query(context, trashed = false) to MediaRepository.query(context, trashed = true)
            }
            val grouped = withContext(Dispatchers.Default) { MediaRepository.albums(all) }
            items = all
            albums = grouped
            trash = trashed
            loaded = true
        }
    }

    fun itemsFor(source: Source): List<MediaItem> = when (source) {
        Source.All -> items
        is Source.InAlbum -> items.filter { it.bucketId == source.id }
        Source.Trash -> trash
    }

    override fun onCleared() {
        observer?.let { getApplication<Application>().contentResolver.unregisterContentObserver(it) }
    }
}
