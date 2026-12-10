package io.github.appsbys.recorder.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.appsbys.recorder.MainActivity
import io.github.appsbys.recorder.R
import io.github.appsbys.recorder.data.RecordingsStore
import io.github.appsbys.recorder.ui.formatDuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

enum class RecorderStatus { IDLE, RECORDING, PAUSED }

/** Current recorder state. Elapsed time is derived so the UI can tick without updates from here. */
data class RecorderState(
    val status: RecorderStatus = RecorderStatus.IDLE,
    /** Recorded time before the last resume. */
    val accumulatedMs: Long = 0,
    /** [SystemClock.elapsedRealtime] when recording last (re)started. */
    val resumedAt: Long = 0,
) {
    fun elapsedMs(now: Long = SystemClock.elapsedRealtime()): Long =
        accumulatedMs + if (status == RecorderStatus.RECORDING) now - resumedAt else 0
}

/**
 * Foreground service (type microphone) that owns the [MediaRecorder], so recording keeps going
 * with the app in the background or the screen locked. Controlled with the ACTION_* intents.
 */
class RecorderService : Service() {

    private var recorder: MediaRecorder? = null
    private var fd: ParcelFileDescriptor? = null
    private var uri: Uri? = null
    private val handler = Handler(Looper.getMainLooper())

    private val levelPoll = object : Runnable {
        override fun run() {
            val r = recorder ?: return
            if (_state.value.status == RecorderStatus.RECORDING) {
                _level.value = try {
                    (r.maxAmplitude / 32767f).coerceIn(0f, 1f)
                } catch (e: IllegalStateException) {
                    0f
                }
            }
            handler.postDelayed(this, LEVEL_POLL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start()
            ACTION_PAUSE -> pause()
            ACTION_RESUME -> resume()
            ACTION_STOP -> stop()
            else -> if (recorder == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun start() {
        if (recorder != null) return
        val starting = RecorderState(RecorderStatus.RECORDING, 0, SystemClock.elapsedRealtime())
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(starting),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } catch (e: Exception) {
            // Missing microphone permission, or started from the background.
            fail(R.string.error_start)
            return
        }

        try {
            val name = getString(R.string.file_name, LocalDateTime.now().format(FILE_DATE))
            val target = RecordingsStore.createPending(this, name) ?: throw IOException("insert failed")
            uri = target
            val descriptor = contentResolver.openFileDescriptor(target, "rw") ?: throw IOException("open failed")
            fd = descriptor
            recorder = MediaRecorder(this).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(48_000)
                setAudioEncodingBitRate(128_000)
                setOutputFile(descriptor.fileDescriptor)
                prepare()
                start()
            }
        } catch (e: Exception) {
            releaseRecorder()
            uri?.let { RecordingsStore.discard(this, it) }
            uri = null
            fail(R.string.error_start)
            return
        }

        _state.value = RecorderState(RecorderStatus.RECORDING, 0, SystemClock.elapsedRealtime())
        updateNotification()
        handler.post(levelPoll)
    }

    private fun pause() {
        val r = recorder ?: return
        val current = _state.value
        if (current.status != RecorderStatus.RECORDING) return
        try {
            r.pause()
        } catch (e: IllegalStateException) {
            return
        }
        _state.value = RecorderState(RecorderStatus.PAUSED, current.elapsedMs(), 0)
        _level.value = 0f
        updateNotification()
    }

    private fun resume() {
        val r = recorder ?: return
        val current = _state.value
        if (current.status != RecorderStatus.PAUSED) return
        try {
            r.resume()
        } catch (e: IllegalStateException) {
            return
        }
        _state.value = current.copy(status = RecorderStatus.RECORDING, resumedAt = SystemClock.elapsedRealtime())
        updateNotification()
    }

    private fun stop() {
        val target = uri
        if (recorder == null || target == null) {
            finish()
            return
        }
        val ok = try {
            recorder?.stop()
            true
        } catch (e: RuntimeException) {
            // Thrown when nothing was recorded (stopped right after starting).
            false
        }
        releaseRecorder()
        if (ok) {
            RecordingsStore.publish(this, target)
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
        } else {
            RecordingsStore.discard(this, target)
            Toast.makeText(this, R.string.error_save, Toast.LENGTH_SHORT).show()
        }
        uri = null
        finish()
    }

    private fun releaseRecorder() {
        handler.removeCallbacks(levelPoll)
        recorder?.release()
        recorder = null
        try {
            fd?.close()
        } catch (e: IOException) {
            // Nothing useful to do.
        }
        fd = null
    }

    private fun fail(message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun finish() {
        _state.value = RecorderState()
        _level.value = 0f
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        // Save whatever was recorded if the service is torn down unexpectedly.
        if (recorder != null) stop()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(_state.value))
    }

    private fun buildNotification(state: RecorderState): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.channel_recording), NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false) },
            )
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val recording = state.status == RecorderStatus.RECORDING
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (recording) {
            builder
                .setContentTitle(getString(R.string.notification_recording))
                .setUsesChronometer(true)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis() - state.elapsedMs())
                .addAction(0, getString(R.string.action_pause), serviceIntent(ACTION_PAUSE))
        } else {
            builder
                .setContentTitle(getString(R.string.notification_paused, formatDuration(state.elapsedMs())))
                .setUsesChronometer(false)
                .setShowWhen(false)
                .addAction(0, getString(R.string.action_resume), serviceIntent(ACTION_RESUME))
        }
        builder.addAction(0, getString(R.string.action_stop), serviceIntent(ACTION_STOP))
        return builder.build()
    }

    private fun serviceIntent(action: String): PendingIntent = PendingIntent.getService(
        this,
        action.hashCode(),
        Intent(this, RecorderService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val ACTION_START = "io.github.appsbys.recorder.START"
        const val ACTION_PAUSE = "io.github.appsbys.recorder.PAUSE"
        const val ACTION_RESUME = "io.github.appsbys.recorder.RESUME"
        const val ACTION_STOP = "io.github.appsbys.recorder.STOP"

        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1
        private const val LEVEL_POLL_MS = 80L
        private val FILE_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss")

        private val _state = MutableStateFlow(RecorderState())
        val state: StateFlow<RecorderState> = _state.asStateFlow()

        private val _level = MutableStateFlow(0f)
        /** Input level from 0 to 1, updated while recording. */
        val level: StateFlow<Float> = _level.asStateFlow()

        fun send(context: Context, action: String) {
            val intent = Intent(context, RecorderService::class.java).setAction(action)
            if (action == ACTION_START) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
