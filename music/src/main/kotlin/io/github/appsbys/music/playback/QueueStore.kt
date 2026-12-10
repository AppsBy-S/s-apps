package io.github.appsbys.music.playback

import android.content.Context
import androidx.core.content.edit
import androidx.media3.common.Player

/** Remembers the queue between runs, so the app (and a headset button) can pick up where it left off. */
object QueueStore {

    data class Saved(
        val ids: List<Long>,
        val index: Int,
        val positionMs: Long,
        val shuffle: Boolean,
        val repeatMode: Int,
    )

    private const val PREFS = "queue"

    fun save(context: Context, player: Player) {
        val ids = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).mediaId.toLongOrNull() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("ids", ids.joinToString(","))
            putInt("index", player.currentMediaItemIndex)
            putLong("position", player.currentPosition.coerceAtLeast(0))
            putBoolean("shuffle", player.shuffleModeEnabled)
            putInt("repeat", player.repeatMode)
        }
    }

    fun load(context: Context): Saved? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ids = prefs.getString("ids", null)
            ?.split(',')
            ?.mapNotNull { it.toLongOrNull() }
            .orEmpty()
        if (ids.isEmpty()) return null
        return Saved(
            ids = ids,
            index = prefs.getInt("index", 0),
            positionMs = prefs.getLong("position", 0),
            shuffle = prefs.getBoolean("shuffle", false),
            repeatMode = prefs.getInt("repeat", Player.REPEAT_MODE_OFF),
        )
    }
}
