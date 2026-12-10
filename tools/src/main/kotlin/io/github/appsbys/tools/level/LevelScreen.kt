package io.github.appsbys.tools.level

import android.hardware.Sensor
import android.view.HapticFeedbackConstants
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.appsbys.core.design.SNumericStyles
import io.github.appsbys.tools.R
import io.github.appsbys.tools.ui.KeepScreenOn
import io.github.appsbys.tools.ui.SensorListener
import io.github.appsbys.tools.ui.ToolsIcons
import io.github.appsbys.tools.ui.Unavailable
import io.github.appsbys.tools.ui.rememberSensor
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Within this many degrees the level counts as level. */
private const val LEVEL_TOLERANCE = 0.5f

/** Tilt that moves the bubble to the edge of the flat level. */
private const val BUBBLE_FULL_SCALE = 15f

@Composable
fun LevelScreen(modifier: Modifier = Modifier) {
    val sensor = rememberSensor(Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER)
    if (sensor == null) {
        Unavailable(ToolsIcons.Level, stringResource(R.string.level_no_sensor), modifier)
        return
    }
    KeepScreenOn()

    val context = LocalContext.current
    val view = LocalView.current
    val calibration = remember { LevelCalibration(context) }
    val gravity = remember { FloatArray(3) }
    val started = remember { booleanArrayOf(false) }
    var reading by remember { mutableStateOf<LevelReading?>(null) }
    var offsets by remember { mutableStateOf(calibration.load()) }

    SensorListener(sensor) { event ->
        if (!started[0]) {
            event.values.copyInto(gravity, endIndex = 3)
            started[0] = true
        } else {
            for (i in 0..2) gravity[i] += 0.12f * (event.values[i] - gravity[i])
        }
        val next = LevelReading.from(gravity, wasFlat = reading?.flat ?: true) ?: return@SensorListener
        val wasLevel = reading?.let { isLevel(it, offsets) } ?: false
        if (!wasLevel && isLevel(next, offsets)) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        reading = next
    }

    val current = reading
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (current != null) {
                Crossfade(targetState = current.flat, label = "mode") { flat ->
                    if (flat) {
                        FlatLevel(current, offsets)
                    } else {
                        EdgeLevel(current, offsets)
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 16.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val r = reading ?: return@OutlinedButton
                    offsets = if (r.flat) {
                        offsets.copy(flatX = r.tiltX, flatY = r.tiltY)
                    } else {
                        offsets.copy(edge = r.edgeDeviation)
                    }
                    calibration.save(offsets)
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                },
            ) {
                Icon(ToolsIcons.Calibrate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.level_calibrate))
            }
            if (offsets != LevelOffsets()) {
                TextButton(
                    onClick = {
                        offsets = LevelOffsets()
                        calibration.save(offsets)
                    },
                ) {
                    Icon(ToolsIcons.Reset, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.level_reset))
                }
            }
        }
    }
}

/** Phone lying on its back: a round bubble level. */
@Composable
private fun FlatLevel(reading: LevelReading, offsets: LevelOffsets) {
    val colors = MaterialTheme.colorScheme
    val x = reading.tiltX - offsets.flatX
    val y = reading.tiltY - offsets.flatY
    val total = hypot(x, y)
    val level = total < LEVEL_TOLERANCE
    val bubbleColor by animateColorAsState(if (level) colors.primary else colors.tertiary, label = "bubble")
    val targetColor by animateColorAsState(if (level) colors.primary else colors.outline, label = "target")

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                formatDegrees(total),
                style = SNumericStyles.Huge,
                color = if (level) colors.primary else colors.onSurface,
            )
            Text(
                stringResource(R.string.level_axes, formatDegrees(abs(x)), formatDegrees(abs(y))),
                style = SNumericStyles.Medium,
                color = colors.onSurfaceVariant,
            )
        }
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val r = size.minDimension / 2f
            val c = center
            val bubble = r * 0.17f
            drawCircle(colors.surfaceContainerHigh, radius = r)
            listOf(0.33f, 0.66f).forEach { f ->
                drawCircle(colors.outlineVariant, radius = r * f, style = Stroke(1.dp.toPx()))
            }
            drawLine(colors.outlineVariant, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 1.dp.toPx())
            drawLine(colors.outlineVariant, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 1.dp.toPx())

            // The bubble floats to the high side; clamp it inside the face.
            val travel = r - bubble - 4.dp.toPx()
            var bx = x / BUBBLE_FULL_SCALE * travel
            var by = -y / BUBBLE_FULL_SCALE * travel
            val d = hypot(bx, by)
            if (d > travel) {
                bx = bx / d * travel
                by = by / d * travel
            }
            val p = Offset(c.x + bx, c.y + by)
            drawCircle(bubbleColor.copy(alpha = 0.85f), radius = bubble, center = p)
            drawCircle(Color.White.copy(alpha = 0.35f), radius = bubble * 0.28f, center = Offset(p.x - bubble * 0.35f, p.y - bubble * 0.35f))

            // Target ring in the center
            drawCircle(targetColor, radius = bubble + 3.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
        }
        Text(
            stringResource(R.string.level_flat_hint),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

/** Phone standing on an edge: a liquid surface that stays level with the world. */
@Composable
private fun EdgeLevel(reading: LevelReading, offsets: LevelOffsets) {
    val colors = MaterialTheme.colorScheme
    val deviation = reading.edgeDeviation - offsets.edge
    val level = abs(deviation) < LEVEL_TOLERANCE
    val liquid by animateColorAsState(if (level) colors.primary else colors.primaryContainer, label = "liquid")
    val onLiquid by animateColorAsState(if (level) colors.onPrimary else colors.onSurface, label = "text")
    // Keep the number readable in whichever orientation the phone is held.
    val textRotation by animateFloatAsState(-reading.quadrant * 90f, label = "textRotation")
    val surfaceAngle = reading.roll - offsets.edge

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().clip(MaterialTheme.shapes.extraLarge)) {
            val diag = hypot(size.width, size.height)
            drawRect(colors.surfaceContainerHigh)
            rotate(-surfaceAngle, center) {
                drawRect(liquid, topLeft = Offset(center.x - diag, center.y), size = Size(diag * 2, diag))
                drawLine(colors.primary, Offset(center.x - diag, center.y), Offset(center.x + diag, center.y), strokeWidth = 2.dp.toPx())
            }
            // Fixed reference line of the phone itself
            rotate(reading.quadrant * 90f, center) {
                drawLine(
                    colors.outline,
                    Offset(center.x - diag, center.y),
                    Offset(center.x + diag, center.y),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 8.dp.toPx())),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.rotate(textRotation)) {
            Text(formatDegrees(abs(deviation)), style = SNumericStyles.Huge, color = onLiquid)
            Text(
                stringResource(R.string.level_edge_hint),
                style = MaterialTheme.typography.labelLarge,
                color = onLiquid.copy(alpha = 0.8f),
            )
        }
    }
}

private fun isLevel(r: LevelReading, o: LevelOffsets): Boolean =
    if (r.flat) {
        hypot(r.tiltX - o.flatX, r.tiltY - o.flatY) < LEVEL_TOLERANCE
    } else {
        abs(r.edgeDeviation - o.edge) < LEVEL_TOLERANCE
    }

private fun formatDegrees(value: Float): String = String.format(Locale.getDefault(), "%.1f°", value)

/** One smoothed gravity sample turned into angles. */
data class LevelReading(
    val flat: Boolean,
    /** Flat mode: tilt around each axis in degrees. */
    val tiltX: Float,
    val tiltY: Float,
    /** Edge mode: rotation of the phone in its own plane, -180..180, 0 = upright portrait. */
    val roll: Float,
) {
    /** Which edge points down: 0 bottom, 1 left (rotated clockwise), -1 right, ±2 top. */
    val quadrant: Int get() = (roll / 90f).roundToInt()

    /** Angle to the nearest of the four edges. */
    val edgeDeviation: Float get() = roll - quadrant * 90f

    companion object {
        fun from(g: FloatArray, wasFlat: Boolean): LevelReading? {
            val norm = sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2])
            if (norm < 1f) return null
            // Hysteresis so the mode doesn't flicker around 40°.
            val nz = g[2] / norm
            val flat = if (wasFlat) nz > 0.707f else nz > 0.82f
            return LevelReading(
                flat = flat,
                tiltX = Math.toDegrees(atan2(g[0], g[2]).toDouble()).toFloat(),
                tiltY = Math.toDegrees(atan2(g[1], g[2]).toDouble()).toFloat(),
                roll = Math.toDegrees(atan2(-g[0], g[1]).toDouble()).toFloat(),
            )
        }
    }
}
