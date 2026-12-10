package io.github.appsbys.tools.compass

import android.hardware.Sensor
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.appsbys.core.design.SNumericStyles
import io.github.appsbys.tools.R
import io.github.appsbys.tools.ui.KeepScreenOn
import io.github.appsbys.tools.ui.SensorListener
import io.github.appsbys.tools.ui.ToolsIcons
import io.github.appsbys.tools.ui.Unavailable
import io.github.appsbys.tools.ui.rememberSensor
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val DirectionNames = listOf(
    R.string.direction_n, R.string.direction_ne, R.string.direction_e, R.string.direction_se,
    R.string.direction_s, R.string.direction_sw, R.string.direction_w, R.string.direction_nw,
)

@Composable
fun CompassScreen(modifier: Modifier = Modifier) {
    val rotation = rememberSensor(Sensor.TYPE_ROTATION_VECTOR)
    if (rotation == null) {
        Unavailable(ToolsIcons.CompassOff, stringResource(R.string.compass_no_sensor), modifier)
        return
    }
    KeepScreenOn()

    var heading by remember { mutableFloatStateOf(0f) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
    val smoother = remember { AngleSmoother(0.15f) }
    val matrix = remember { FloatArray(9) }
    val lastTick = remember { intArrayOf(-1) }
    val view = LocalView.current

    SensorListener(rotation) { event ->
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        val h = smoother.update(headingFromMatrix(matrix))
        heading = h
        // A light tick when passing a cardinal point.
        val cardinal = ((h / 90f).roundToInt()) % 4
        val distance = abs(h - (h / 90f).roundToInt() * 90f)
        if (distance < 1.5f && lastTick[0] != cardinal) {
            lastTick[0] = cardinal
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else if (distance > 10f) {
            lastTick[0] = -1
        }
    }
    // The rotation vector's own accuracy doesn't always reflect the magnetometer, so ask it directly.
    val magnetometer = rememberSensor(Sensor.TYPE_MAGNETIC_FIELD)
    if (magnetometer != null) {
        SensorListener(magnetometer, onAccuracy = { accuracy = it }) { event -> accuracy = event.accuracy }
    }

    val degrees = heading.roundToInt() % 360
    val direction = DirectionNames[((heading + 22.5f) / 45f).toInt() % 8]

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$degrees°", style = SNumericStyles.Huge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                stringResource(direction),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        CompassDial(heading = heading, modifier = Modifier.fillMaxWidth().aspectRatio(1f))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.compass_magnetic_north),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AnimatedVisibility(visible = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(ToolsIcons.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            stringResource(R.string.compass_calibrate),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompassDial(heading: Float, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val cardinals = listOf(
        stringResource(R.string.compass_n), stringResource(R.string.compass_e),
        stringResource(R.string.compass_s), stringResource(R.string.compass_w),
    )
    val cardinalStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
    val northStyle = cardinalStyle.copy(color = colors.error)
    val numberStyle = TextStyle(fontSize = 12.sp, color = colors.onSurfaceVariant, fontFeatureSettings = "tnum")

    Canvas(modifier) {
        val radius = size.minDimension / 2f
        val c = center
        val ringOuter = radius - 14.dp.toPx()

        // Face
        drawCircle(colors.surfaceContainerHigh, radius = radius)
        drawCircle(colors.outlineVariant, radius = radius * 0.42f, style = Stroke(1.dp.toPx()))

        rotate(-heading, c) {
            // Ticks every 5°, longer every 30°
            for (deg in 0 until 360 step 5) {
                val major = deg % 30 == 0
                val length = if (major) 14.dp.toPx() else 7.dp.toPx()
                val a = Math.toRadians(deg.toDouble())
                val dx = sin(a).toFloat()
                val dy = -cos(a).toFloat()
                val color = when {
                    deg == 0 -> colors.error
                    major -> colors.onSurface
                    else -> colors.outline
                }
                drawLine(
                    color = color,
                    start = Offset(c.x + dx * ringOuter, c.y + dy * ringOuter),
                    end = Offset(c.x + dx * (ringOuter - length), c.y + dy * (ringOuter - length)),
                    strokeWidth = if (major) 2.5.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            // Labels: letters on the cardinal points, degrees in between
            for (deg in 0 until 360 step 30) {
                val cardinal = deg % 90 == 0
                val label = if (cardinal) cardinals[deg / 90] else deg.toString()
                val style = when {
                    deg == 0 -> northStyle
                    cardinal -> cardinalStyle
                    else -> numberStyle
                }
                val layout = measurer.measure(label, style)
                val r = ringOuter - 14.dp.toPx() - 8.dp.toPx() - layout.size.height / 2f
                val a = Math.toRadians(deg.toDouble())
                val p = Offset(c.x + sin(a).toFloat() * r, c.y - cos(a).toFloat() * r)
                rotate(deg.toFloat(), p) {
                    drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
                }
            }
            // Needle
            val needle = radius * 0.36f
            val half = 9.dp.toPx()
            val north = Path().apply {
                moveTo(c.x, c.y - needle)
                lineTo(c.x + half, c.y)
                lineTo(c.x - half, c.y)
                close()
            }
            val south = Path().apply {
                moveTo(c.x, c.y + needle)
                lineTo(c.x + half, c.y)
                lineTo(c.x - half, c.y)
                close()
            }
            drawPath(north, colors.error)
            drawPath(south, colors.outline)
        }

        // Hub
        drawCircle(colors.surfaceContainerHighest, radius = 7.dp.toPx(), center = c)
        drawCircle(colors.onSurface, radius = 3.dp.toPx(), center = c)

        // Fixed marker at the top: where the phone is pointing
        val marker = Path().apply {
            moveTo(c.x, c.y - radius + 12.dp.toPx())
            lineTo(c.x - 7.dp.toPx(), c.y - radius + 1.dp.toPx())
            lineTo(c.x + 7.dp.toPx(), c.y - radius + 1.dp.toPx())
            close()
        }
        drawPath(marker, colors.primary)
    }
}

/**
 * Heading in degrees (0 = magnetic north) of the direction the phone points.
 * Uses the top edge when the phone lies flat and the back camera direction when it's held upright.
 */
private fun headingFromMatrix(r: FloatArray): Float {
    // World frame: X east, Y north, Z up. Columns of r are the phone's axes in world coordinates.
    val topEast = r[1]
    val topNorth = r[4]
    val backEast = -r[2]
    val backNorth = -r[5]
    val useTop = topEast * topEast + topNorth * topNorth >= backEast * backEast + backNorth * backNorth
    val rad = if (useTop) atan2(topEast, topNorth) else atan2(backEast, backNorth)
    return (Math.toDegrees(rad.toDouble()).toFloat() + 360f) % 360f
}

/** Low-pass filter on the unit circle, so 359° → 1° doesn't swing through 180°. */
private class AngleSmoother(private val alpha: Float) {
    private var s = 0f
    private var c = 0f
    private var ready = false

    fun update(degrees: Float): Float {
        val r = Math.toRadians(degrees.toDouble())
        val ns = sin(r).toFloat()
        val nc = cos(r).toFloat()
        if (!ready) {
            s = ns
            c = nc
            ready = true
        } else {
            s += alpha * (ns - s)
            c += alpha * (nc - c)
        }
        return (Math.toDegrees(atan2(s, c).toDouble()).toFloat() + 360f) % 360f
    }
}
