package io.github.appsbys.music.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import io.github.appsbys.music.MainActivity
import io.github.appsbys.music.R
import io.github.appsbys.music.data.MusicRepository
import io.github.appsbys.music.data.songUri
import io.github.appsbys.music.data.toMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns the player. Media3 turns the session into the media notification, lock-screen
 * controls and headset/Bluetooth button handling, and keeps playing in the background.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** False until the saved queue was restored, so an empty player doesn't overwrite it. */
    private var restored = false

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            // Pause when headphones are unplugged or Bluetooth disconnects.
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (restored && events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_TIMELINE_CHANGED,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                        Player.EVENT_REPEAT_MODE_CHANGED,
                    )
                ) {
                    QueueStore.save(this@PlaybackService, player)
                }
            }
        })

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification)
            },
        )

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()

        restoreQueue(player)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // onTaskRemoved isn't overridden: Media3 keeps the service running while music plays
    // after the app is swiped away, and stops it otherwise.

    override fun onDestroy() {
        session?.let {
            if (restored) QueueStore.save(this, it.player)
            it.player.release()
            it.release()
        }
        session = null
        scope.cancel()
        super.onDestroy()
    }

    /** Loads the last queue into the player (paused, not prepared) so the app opens where it left off. */
    private fun restoreQueue(player: Player) {
        scope.launch {
            val saved = loadSavedQueue()
            if (saved != null && player.mediaItemCount == 0) {
                player.setMediaItems(saved.items.mediaItems, saved.items.startIndex, saved.items.startPositionMs)
                player.shuffleModeEnabled = saved.shuffle
                player.repeatMode = saved.repeatMode
            }
            restored = true
        }
    }

    private class RestoredQueue(
        val items: MediaSession.MediaItemsWithStartPosition,
        val shuffle: Boolean,
        val repeatMode: Int,
    )

    private suspend fun loadSavedQueue(): RestoredQueue? {
        val saved = QueueStore.load(this) ?: return null
        val library = withContext(Dispatchers.IO) {
            // Fails without the audio permission; then there is simply nothing to restore.
            runCatching { MusicRepository.load(this@PlaybackService) }.getOrNull()
        } ?: return null

        val savedCurrent = saved.ids.getOrNull(saved.index)
        val songs = saved.ids.mapNotNull { library.byId[it] }
        if (songs.isEmpty()) return null
        // Songs may have been deleted since, so find the current one again by ID.
        val index = songs.indexOfFirst { it.id == savedCurrent }
        val items = MediaSession.MediaItemsWithStartPosition(
            songs.map { it.toMediaItem() },
            index.coerceAtLeast(0),
            if (index >= 0) saved.positionMs else 0L,
        )
        return RestoredQueue(items, saved.shuffle, saved.repeatMode)
    }

    private inner class SessionCallback : MediaSession.Callback {

        /** Controllers send media items without their URI; rebuild it from the MediaStore ID. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.mapNotNull { item ->
                when {
                    item.localConfiguration != null -> item
                    else -> item.mediaId.toLongOrNull()?.let { id ->
                        item.buildUpon().setUri(songUri(id)).build()
                    }
                }
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }

        /** Play pressed on a headset or in the system media controls while the app wasn't running. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            scope.launch {
                val saved = loadSavedQueue()
                if (saved == null) {
                    future.setException(UnsupportedOperationException("Nothing to resume"))
                } else {
                    mediaSession.player.shuffleModeEnabled = saved.shuffle
                    mediaSession.player.repeatMode = saved.repeatMode
                    future.set(saved.items)
                }
            }
            return future
        }
    }
}
