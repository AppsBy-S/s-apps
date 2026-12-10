package io.github.appsbys.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.appsbys.music.data.albumArtUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Album covers from MediaStore (taken from the files' embedded art), cached in memory. */
private object ArtworkCache {
    private val bitmaps = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val missing = HashSet<String>()

    fun cached(key: String): Bitmap? = bitmaps.get(key)

    fun load(context: Context, albumId: Long, sizePx: Int): Bitmap? {
        val key = "$albumId@$sizePx"
        bitmaps.get(key)?.let { return it }
        synchronized(missing) { if (key in missing) return null }
        val bitmap = runCatching {
            context.contentResolver.loadThumbnail(albumArtUri(albumId), Size(sizePx, sizePx), null)
        }.getOrNull()
        if (bitmap != null) {
            bitmaps.put(key, bitmap)
        } else {
            synchronized(missing) { missing += key }
        }
        return bitmap
    }
}

enum class ArtSize(val px: Int) { Small(160), Large(1024) }

@Composable
fun AlbumArt(
    albumId: Long?,
    modifier: Modifier = Modifier,
    size: ArtSize = ArtSize.Small,
    corner: Dp = 8.dp,
) {
    val context = LocalContext.current
    val bitmap by produceState(
        initialValue = albumId?.let { ArtworkCache.cached("$it@${size.px}") },
        albumId,
        size,
    ) {
        // produceState keeps its old value when the keys change, so always reset it here.
        value = albumId?.let { id ->
            ArtworkCache.cached("$id@${size.px}")
                ?: withContext(Dispatchers.IO) { ArtworkCache.load(context, id, size.px) }
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val art = bitmap
        if (art != null) {
            Image(
                bitmap = art.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                MusicIcons.Note,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxSize(0.45f),
            )
        }
    }
}
