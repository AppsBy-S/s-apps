package io.github.appsbys.clock.ringing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.appsbys.clock.R
import io.github.appsbys.clock.alarms.Alarm
import io.github.appsbys.clock.alarms.AlarmScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What is currently ringing. */
data class Ringing(
    val kind: Kind,
    val alarmId: Int = -1,
    val label: String = "",
    val vibrate: Boolean = true,
) {
    enum class Kind { ALARM, TIMER }
}

/**
 * Foreground service that plays the alarm sound and vibration, and shows a full-screen
 * notification that opens [RingingActivity] over the lock screen.
 */
class RingingService : Service() {

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopRinging() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val ringing = Ringing(
                    kind = Ringing.Kind.valueOf(intent.getStringExtra(EXTRA_KIND) ?: Ringing.Kind.ALARM.name),
                    alarmId = intent.getIntExtra(EXTRA_ALARM_ID, -1),
                    label = intent.getStringExtra(EXTRA_LABEL).orEmpty(),
                    vibrate = intent.getBooleanExtra(EXTRA_VIBRATE, true),
                )
                startRinging(ringing)
            }
            ACTION_DISMISS -> stopRinging()
            ACTION_SNOOZE -> {
                val ringing = _current.value
                if (ringing != null && ringing.kind == Ringing.Kind.ALARM) {
                    AlarmScheduler.scheduleSnooze(this, ringing.alarmId, System.currentTimeMillis() + SNOOZE_MS)
                }
                stopRinging()
            }
            else -> if (_current.value == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRinging(ringing: Ringing) {
        // A new alarm replaces whatever is ringing now.
        stopPlayback()
        _current.value = ringing

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(ringing),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
        )

        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SClock:ringing")
            .apply { acquire(MAX_RING_MS + 5_000) }

        startPlayback(ringing)
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, MAX_RING_MS)
    }

    private fun startPlayback(ringing: Ringing) {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attributes)
                setDataSource(this@RingingService, uri)
                isLooping = true
                prepare()
                start()
            }
        }.getOrNull()

        if (ringing.vibrate) {
            val vibrator = getSystemService(VibratorManager::class.java).defaultVibrator
            @Suppress("DEPRECATION")
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 800), 0), attributes)
        }
    }

    private fun stopPlayback() {
        player?.runCatching { stop(); release() }
        player = null
        getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    private fun stopRinging() {
        handler.removeCallbacks(autoStop)
        stopPlayback()
        _current.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoStop)
        stopPlayback()
        _current.value = null
        super.onDestroy()
    }

    private fun buildNotification(ringing: Ringing): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_ringing), NotificationManager.IMPORTANCE_HIGH).apply {
                description = getString(R.string.channel_ringing_description)
                setSound(null, null)
                enableVibration(false)
                setBypassDnd(true)
            },
        )

        val fullScreen = PendingIntent.getActivity(
            this,
            0,
            Intent(this, RingingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = when (ringing.kind) {
            Ringing.Kind.ALARM -> ringing.label.ifBlank { getString(R.string.alarm_default_label) }
            Ringing.Kind.TIMER -> getString(R.string.timer_done)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .apply {
                if (ringing.kind == Ringing.Kind.ALARM) {
                    addAction(0, getString(R.string.ringing_snooze), serviceAction(ACTION_SNOOZE))
                }
                addAction(0, getString(R.string.ringing_dismiss), serviceAction(ACTION_DISMISS))
            }
            .build()
    }

    private fun serviceAction(action: String): PendingIntent = PendingIntent.getService(
        this,
        action.hashCode(),
        Intent(this, RingingService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val ACTION_START = "io.github.appsbys.clock.action.RING_START"
        const val ACTION_DISMISS = "io.github.appsbys.clock.action.RING_DISMISS"
        const val ACTION_SNOOZE = "io.github.appsbys.clock.action.RING_SNOOZE"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ALARM_ID = "alarm_id"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_VIBRATE = "vibrate"
        private const val CHANNEL_ID = "ringing"
        private const val NOTIFICATION_ID = 1
        const val SNOOZE_MS = 10 * 60_000L
        private const val MAX_RING_MS = 10 * 60_000L

        private val _current = MutableStateFlow<Ringing?>(null)
        val current: StateFlow<Ringing?> = _current.asStateFlow()

        fun startAlarm(context: Context, alarm: Alarm) = start(
            context,
            Intent(context, RingingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_KIND, Ringing.Kind.ALARM.name)
                .putExtra(EXTRA_ALARM_ID, alarm.id)
                .putExtra(EXTRA_LABEL, alarm.label)
                .putExtra(EXTRA_VIBRATE, alarm.vibrate),
        )

        fun startTimer(context: Context) = start(
            context,
            Intent(context, RingingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_KIND, Ringing.Kind.TIMER.name),
        )

        fun send(context: Context, action: String) {
            context.startService(Intent(context, RingingService::class.java).setAction(action))
        }

        private fun start(context: Context, intent: Intent) {
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
