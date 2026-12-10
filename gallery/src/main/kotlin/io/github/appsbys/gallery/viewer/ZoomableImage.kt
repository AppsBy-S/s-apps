package io.github.appsbys.gallery.viewer

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs

private const val MAX_SCALE = 5f
private const val DOUBLE_TAP_SCALE = 2.5f

/**
 * An image that can be pinched, panned and double-tapped to zoom. At normal size, one-finger
 * horizontal drags are left alone so the surrounding pager can swipe between items. When zoomed
 * in and already at the left or right edge, a new drag outwards also goes to the pager.
 */
@Composable
fun ZoomableImage(
    bitmap: ImageBitmap,
    contentDescription: String?,
    isCurrent: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    // Reset when swiped away.
    LaunchedEffect(isCurrent) {
        if (!isCurrent) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    fun clamp(o: Offset, s: Float): Offset {
        val maxX = boxSize.width * (s - 1f) / 2f
        val maxY = boxSize.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tap ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val center = Offset(boxSize.width / 2f, boxSize.height / 2f)
                            scale = DOUBLE_TAP_SCALE
                            // Keep the tapped point under the finger.
                            offset = clamp((center - tap) * (DOUBLE_TAP_SCALE - 1f), DOUBLE_TAP_SCALE)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var passToPager = false
                    var firstMove = true
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        val multiTouch = pressed > 1
                        if (multiTouch) passToPager = false
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val moved = event.changes.any { it.positionChanged() }

                        if (moved && firstMove && !multiTouch && scale > 1f) {
                            firstMove = false
                            val wanted = offset + pan
                            val clamped = clamp(wanted, scale)
                            val pushingPastEdge = abs(clamped.x - wanted.x) > 0.5f && abs(pan.x) > abs(pan.y)
                            if (pushingPastEdge) passToPager = true
                        }

                        if (!passToPager && (multiTouch || scale > 1f)) {
                            val newScale = (scale * zoom).coerceIn(1f, MAX_SCALE)
                            if (newScale <= 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                // Zoom around the fingers' centroid.
                                val center = Offset(boxSize.width / 2f, boxSize.height / 2f)
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val fromCenter = if (centroid == Offset.Unspecified) Offset.Zero else centroid - center
                                val newOffset = fromCenter - (fromCenter - offset) * (newScale / scale) + pan
                                scale = newScale
                                offset = clamp(newOffset, newScale)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
