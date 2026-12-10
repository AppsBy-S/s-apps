package io.github.appsbys.pdf.data

import android.graphics.Bitmap
import android.util.LruCache

/** Rendered pages of one document, keyed by page and width, limited to a share of the heap. */
class PageCache {
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 4).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun get(index: Int, width: Int): Bitmap? = cache.get(key(index, width))

    fun put(index: Int, width: Int, bitmap: Bitmap) {
        cache.put(key(index, width), bitmap)
    }

    fun clear() = cache.evictAll()

    private fun key(index: Int, width: Int) = "$index:$width"
}
