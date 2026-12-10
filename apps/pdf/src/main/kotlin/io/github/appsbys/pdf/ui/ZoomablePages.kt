package io.github.appsbys.pdf.ui

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.appsbys.pdf.data.PageCache
import io.github.appsbys.pdf.data.PdfDocument
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 5f
private const val DOUBLE_TAP_SCALE = 2.5f
/** Widest page bitmap we render; sharper than the screen when zoomed in, without huge bitmaps. */
private const val MAX_RENDER_WIDTH = 3200

/**
 * All pages in a vertical list, with pinch / double-tap zoom over the whole document.
 *
 * At 1x the list scrolls and flings by itself. When zoomed in, one-finger drags are taken
 * over here: they pan sideways and scroll the list, scaled to match the zoom.
 */
@Composable
fun ZoomablePages(
    document: PdfDocument,
    cache: PageCache,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember(document) { mutableFloatStateOf(1f) }
    var offset by remember(document) { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val currentOnTap by rememberUpdatedState(onTap)
    var flingJob by remember { mutableStateOf<Job?>(null) }

    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val center = Offset(width / 2f, height / 2f)

        fun clampOffset(value: Offset, s: Float): Offset {
            val maxX = (s - 1f) * width / 2f
            val maxY = (s - 1f) * height / 2f
            return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
        }

        /** Moves the content by [delta] screen pixels. Returns true if anything moved. */
        fun panBy(delta: Offset): Boolean {
            val before = offset
            // Vertical movement scrolls the list first; what's left moves the zoomed view.
            val listConsumed = -listState.dispatchRawDelta(-delta.y / scale) * scale
            val rest = Offset(delta.x, delta.y - listConsumed)
            offset = clampOffset(offset + rest, scale)
            return abs(listConsumed) > 0.5f || offset != before
        }

        fun zoomAround(point: Offset, newScale: Float) {
            val s = newScale.coerceIn(MIN_SCALE, MAX_SCALE)
            // Keep the content under [point] in place while scaling around the center.
            val anchored = (point - center) - (point - center - offset) * (s / scale)
            scale = s
            offset = clampOffset(anchored, s)
        }

        val gestures = Modifier
            .pointerInput(document, width, height) {
                val decay = splineBasedDecay<Float>(this)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    flingJob?.cancel()
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var dragging = false
                    var lastWasOneFinger = true
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            lastWasOneFinger = false
                            tracker.resetTracking()
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid()
                            if (zoom != 1f) zoomAround(centroid, scale * zoom)
                            if (pan != Offset.Zero) panBy(pan)
                            event.changes.forEach { it.consume() }
                            dragging = true
                        } else if (pressed.size == 1 && scale > 1f) {
                            val change = pressed.first()
                            if (!lastWasOneFinger) {
                                lastWasOneFinger = true
                                tracker.resetTracking()
                            }
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!dragging &&
                                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                            ) {
                                dragging = true
                            }
                            if (dragging) {
                                panBy(change.positionChange())
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (dragging && lastWasOneFinger && scale > 1f) {
                        val velocity = tracker.calculateVelocity()
                        flingJob = scope.launch {
                            var lastX = 0f
                            var lastY = 0f
                            // One decay drives both axes, in the direction of the release.
                            val speed = kotlin.math.hypot(velocity.x, velocity.y)
                            if (speed < 50f) return@launch
                            val dirX = velocity.x / speed
                            val dirY = velocity.y / speed
                            AnimationState(initialValue = 0f, initialVelocity = speed).animateDecay(decay) {
                                val dx = (value * dirX) - lastX
                                val dy = (value * dirY) - lastY
                                lastX += dx
                                lastY += dy
                                if (!panBy(Offset(dx, dy))) cancelAnimation()
                            }
                        }
                    }
                }
            }
            .pointerInput(document, width, height) {
                detectTapGestures(
                    onTap = { currentOnTap() },
                    onDoubleTap = { point ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            zoomAround(point, DOUBLE_TAP_SCALE)
                        }
                    },
                )
            }

        // Re-render sharper pages once zoomed in, in steps to avoid re-rendering on every frame.
        val renderFactor = when {
            scale > 2.5f -> 3f
            scale > 1.25f -> 2f
            else -> 1f
        }
        val renderWidth = (width * renderFactor).toInt().coerceIn(1, MAX_RENDER_WIDTH)

        Box(gestures.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            ) {
                items(document.pageCount, key = { it }) { index ->
                    PdfPage(document, cache, index, renderWidth)
                }
            }
        }
    }
}

@Composable
private fun PdfPage(document: PdfDocument, cache: PageCache, index: Int, renderWidth: Int) {
    val size = document.pageSizes[index]
    val ratio = if (size.height > 0) size.width.toFloat() / size.height else 1f / 1.414f
    var bitmap by remember(document, index) {
        mutableStateOf<ImageBitmap?>(cache.get(index, renderWidth)?.asImageBitmap())
    }
    LaunchedEffect(document, index, renderWidth) {
        val cached = cache.get(index, renderWidth)
        if (cached != null) {
            bitmap = cached.asImageBitmap()
        } else {
            // Keeps showing the previous (blurrier) bitmap until the new one is ready.
            val rendered = document.render(index, renderWidth) ?: return@LaunchedEffect
            cache.put(index, renderWidth, rendered)
            bitmap = rendered.asImageBitmap()
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(ratio.coerceIn(0.05f, 20f))
            .background(Color.White),
    ) {
        bitmap?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
    }
}
