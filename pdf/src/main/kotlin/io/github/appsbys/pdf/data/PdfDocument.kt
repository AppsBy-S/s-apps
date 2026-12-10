package io.github.appsbys.pdf.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/** The file needs a password, or the one given was wrong. */
class PasswordRequiredException : Exception()

/**
 * An open PDF, rendered on the device with the platform [PdfRenderer] (no network, no
 * third-party parser). [PdfRenderer] can only work on one page at a time, so every call
 * goes through [mutex].
 */
class PdfDocument private constructor(
    private val renderer: PdfRenderer,
    /** Page sizes in PDF points (1/72 inch). */
    val pageSizes: List<IntSize>,
) {
    private val mutex = Mutex()
    private var closed = false

    val pageCount: Int get() = pageSizes.size

    /** Renders page [index] [width] pixels wide, on a white background. */
    suspend fun render(index: Int, width: Int): Bitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            // Skip pages that scrolled away while waiting for the lock.
            ensureActive()
            if (closed) return@withLock null
            val page = renderer.openPage(index)
            try {
                val size = renderSize(pageSizes[index], width)
                val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            } finally {
                page.close()
            }
        }
    }

    suspend fun close() {
        mutex.withLock {
            if (!closed) {
                closed = true
                renderer.close()
            }
        }
    }

    companion object {
        /** Biggest bitmap we render, in pixels, to keep memory in check on very large pages. */
        private const val MAX_PIXELS = 16_000_000L

        fun renderSize(page: IntSize, width: Int): IntSize {
            var w = width.coerceAtLeast(1)
            var h = (w.toLong() * page.height / page.width.coerceAtLeast(1)).coerceAtLeast(1)
            if (w * h > MAX_PIXELS) {
                val factor = kotlin.math.sqrt(MAX_PIXELS.toDouble() / (w * h))
                w = (w * factor).toInt().coerceAtLeast(1)
                h = (h * factor).toLong().coerceAtLeast(1)
            }
            return IntSize(w, h.toInt())
        }

        /**
         * Opens [uri]. Throws [FileNotFoundException] or [SecurityException] when the file
         * can't be read, [PasswordRequiredException] when it's encrypted, and
         * [java.io.IOException] when it isn't a valid PDF.
         */
        suspend fun open(context: Context, uri: Uri, password: String?): PdfDocument =
            withContext(Dispatchers.IO) {
                val fd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw FileNotFoundException(uri.toString())
                val renderer = try {
                    openRenderer(fd, password)
                } catch (e: SecurityException) {
                    runCatching { fd.close() }
                    throw PasswordRequiredException()
                } catch (e: Exception) {
                    runCatching { fd.close() }
                    throw e
                }
                try {
                    val sizes = List(renderer.pageCount) { i ->
                        val page = renderer.openPage(i)
                        try {
                            IntSize(page.width, page.height)
                        } finally {
                            page.close()
                        }
                    }
                    PdfDocument(renderer, sizes)
                } catch (e: Exception) {
                    renderer.close()
                    throw e
                }
            }

        private fun openRenderer(fd: ParcelFileDescriptor, password: String?): PdfRenderer =
            if (password != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                PdfRenderer(fd, LoadParams.Builder().setPassword(password).build())
            } else {
                PdfRenderer(fd)
            }

        /** Password protected files can only be opened on Android 15+. */
        val supportsPasswords: Boolean
            get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
    }
}
