package io.github.appsbys.gallery.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Thumbnail size for grid cells, in pixels. */
const val GRID_THUMB_PX = 320

/** Thumbnail size for album covers and the viewer placeholder, in pixels. */
const val LARGE_THUMB_PX = 640

private object ThumbnailCache {
    private val maxBytes = (Runtime.getRuntime().maxMemory() / 6).toInt()

    val cache = object : LruCache<String, Bitmap>(maxBytes) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** Limits parallel decoding so fast scrolling doesn't queue hundreds of decodes. */
    val decoding = Semaphore(4)
}

/** Loads (and caches) a MediaStore thumbnail. Returns null while loading or if it fails. */
@Composable
fun rememberThumbnail(uri: Uri, sizePx: Int): State<ImageBitmap?> {
    val context = LocalContext.current
    val key = "$uri@$sizePx"
    return produceState(ThumbnailCache.cache.get(key)?.asImageBitmap(), key) {
        if (value != null) return@produceState
        val bitmap = ThumbnailCache.decoding.withPermit {
            withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null) }.getOrNull()
            }
        }
        if (bitmap != null) {
            ThumbnailCache.cache.put(key, bitmap)
            value = bitmap.asImageBitmap()
        }
    }
}

/** Decodes a full image, scaled down so its longest side is at most [maxDim]. */
suspend fun loadFullImage(context: Context, uri: Uri, maxDim: Int = 4096): Bitmap? =
    withContext(Dispatchers.IO) {
        runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = min(1f, maxDim.toFloat() / max(w, h))
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (w * scale).roundToInt().coerceAtLeast(1),
                        (h * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        }.getOrNull()
    }
