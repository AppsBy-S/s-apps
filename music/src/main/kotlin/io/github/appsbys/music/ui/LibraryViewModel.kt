package io.github.appsbys.music.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.appsbys.music.data.Library
import io.github.appsbys.music.data.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LibraryViewModel(private val app: Application) : AndroidViewModel(app) {

    /** Null until the first scan finishes. */
    private val _library = MutableStateFlow<Library?>(null)
    val library: StateFlow<Library?> = _library.asStateFlow()

    private var loading: Job? = null

    fun refresh() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            _library.value = withContext(Dispatchers.IO) {
                runCatching { MusicRepository.load(app) }.getOrDefault(Library.Empty)
            }
        }
    }
}
