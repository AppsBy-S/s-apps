package io.github.appsbys.recorder.ui

import android.app.Application
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.appsbys.recorder.R
import io.github.appsbys.recorder.data.Recording
import io.github.appsbys.recorder.data.RecordingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The recording that is loaded in the player. */
data class Playback(
    val id: Long,
    val playing: Boolean,
    val positionMs: Int,
    val durationMs: Int,
)

class RecorderViewModel(app: Application) : AndroidViewModel(app) {

    private val _recordings = MutableStateFlow<List<Recording>>(emptyList())
    val recordings: StateFlow<List<Recording>> = _recordings.asStateFlow()

    private val _playback = MutableStateFlow<Playback?>(null)
    val playback: StateFlow<Playback?> = _playback.asStateFlow()

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    /** One-off messages for a snackbar, as string resource ids. */
    val messages: SharedFlow<Int> = _messages.asSharedFlow()

    private var player: MediaPlayer? = null
    private var progressJob: Job? = null
    private var refreshJob: Job? = null

    // Reload when recordings are added, renamed, deleted or scanned (duration filled in).
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    init {
        app.contentResolver.registerContentObserver(RecordingsStore.collection, true, observer)
        refresh()
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { RecordingsStore.query(getApplication()) }
            _recordings.value = list
            val current = _playback.value
            if (current != null && list.none { it.id == current.id }) stopPlayback()
        }
    }

    fun togglePlay(recording: Recording) {
        val current = _playback.value
        val p = player
        if (current != null && current.id == recording.id && p != null) {
            if (p.isPlaying) {
                p.pause()
                _playback.value = current.copy(playing = false, positionMs = p.currentPosition)
            } else {
                p.start()
                _playback.value = current.copy(playing = true)
                trackProgress()
            }
            return
        }
        stopPlayback()
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setDataSource(getApplication(), recording.uri)
                prepare()
                setOnCompletionListener {
                    it.seekTo(0)
                    _playback.value = _playback.value?.copy(playing = false, positionMs = 0)
                }
                start()
            }
            player = mp
            _playback.value = Playback(recording.id, playing = true, positionMs = 0, durationMs = mp.duration)
            trackProgress()
        } catch (e: Exception) {
            stopPlayback()
            message(R.string.error_play)
        }
    }

    fun seekTo(positionMs: Int) {
        val p = player ?: return
        p.seekTo(positionMs)
        _playback.value = _playback.value?.copy(positionMs = positionMs)
    }

    fun stopPlayback() {
        progressJob?.cancel()
        player?.release()
        player = null
        _playback.value = null
    }

    private fun trackProgress() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                val p = player ?: break
                if (!p.isPlaying) break
                _playback.value = _playback.value?.copy(positionMs = p.currentPosition)
                delay(200)
            }
        }
    }

    fun rename(recording: Recording, newName: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { RecordingsStore.rename(getApplication(), recording, newName) }
            if (!ok) message(R.string.error_rename)
        }
    }

    fun delete(recording: Recording) {
        if (_playback.value?.id == recording.id) stopPlayback()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { RecordingsStore.delete(getApplication(), recording) }
            if (!ok) message(R.string.error_delete)
        }
    }

    fun message(@StringRes res: Int) {
        _messages.tryEmit(res)
    }

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(observer)
        stopPlayback()
    }
}
