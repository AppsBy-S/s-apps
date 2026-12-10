package io.github.appsbys.tools.flashlight

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon as TileIcon
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.appsbys.core.design.SNumericStyles
import io.github.appsbys.tools.R
import io.github.appsbys.tools.ui.ToolsIcons
import io.github.appsbys.tools.ui.Unavailable
import kotlin.math.roundToInt

@Composable
fun FlashlightScreen(modifier: Modifier = Modifier, viewModel: FlashlightViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (!state.available) {
        Unavailable(ToolsIcons.FlashlightOff, stringResource(R.string.flashlight_unavailable), modifier)
        return
    }

    val colors = MaterialTheme.colorScheme
    val view = LocalView.current
    val context = LocalContext.current
    val fraction = if (state.maxLevel > 1) state.level.toFloat() / state.maxLevel else 1f

    // The glow behind the button follows both the on/off state and the brightness.
    val glow by animateFloatAsState(if (state.on) 0.25f + 0.75f * fraction else 0f, tween(450), label = "glow")
    val buttonColor by animateColorAsState(if (state.on) colors.primary else colors.surfaceContainerHighest, label = "button")
    val iconColor by animateColorAsState(if (state.on) colors.onPrimary else colors.onSurfaceVariant, label = "icon")
    val elevation by animateDpAsState(if (state.on) 12.dp else 0.dp, label = "elevation")
    val glowColor = colors.primary

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))

        Box(
            modifier = Modifier
                .size(320.dp)
                .drawBehind {
                    if (glow > 0f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to glowColor.copy(alpha = 0.55f * glow),
                                0.45f to glowColor.copy(alpha = 0.22f * glow),
                                1f to Color.Transparent,
                                center = center,
                                radius = size.minDimension / 2,
                            ),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    viewModel.toggle()
                },
                shape = CircleShape,
                color = buttonColor,
                shadowElevation = elevation,
                modifier = Modifier.size(168.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (state.on) ToolsIcons.FlashlightOn else ToolsIcons.FlashlightOff,
                        contentDescription = stringResource(
                            if (state.on) R.string.flashlight_turn_off else R.string.flashlight_turn_on,
                        ),
                        tint = iconColor,
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
        }

        Text(
            text = stringResource(if (state.on) R.string.flashlight_on else R.string.flashlight_off),
            style = MaterialTheme.typography.headlineMedium,
            color = if (state.on) colors.primary else colors.onSurfaceVariant,
        )
        AnimatedVisibility(visible = state.busy) {
            Text(
                text = stringResource(R.string.flashlight_busy),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Spacer(Modifier.weight(1f))

        if (state.maxLevel > 1) {
            BrightnessCard(
                level = state.level,
                maxLevel = state.maxLevel,
                percent = viewModel.torch.percent(state.level),
                onLevelChange = viewModel::setLevel,
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.tileAdded) {
            FilledTonalButton(
                onClick = { requestAddTile(context) { viewModel.onTileAdded() } },
                modifier = Modifier.padding(top = 16.dp),
            ) {
                Icon(ToolsIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.flashlight_add_tile))
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BrightnessCard(level: Int, maxLevel: Int, percent: Int, onLevelChange: (Int) -> Unit) {
    // Local value keeps the slider smooth; the torch only changes when the rounded level does.
    var value by remember(level) { mutableFloatStateOf(level.toFloat()) }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.flashlight_brightness),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.percent, percent),
                    style = SNumericStyles.Medium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(ToolsIcons.BrightnessLow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = value,
                    onValueChange = {
                        value = it
                        onLevelChange(it.roundToInt())
                    },
                    valueRange = 1f..maxLevel.toFloat(),
                    steps = if (maxLevel <= 20) (maxLevel - 2).coerceAtLeast(0) else 0,
                    modifier = Modifier.weight(1f),
                )
                Icon(ToolsIcons.BrightnessHigh, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Asks the system to add the flashlight tile to Quick Settings (Android 13+). */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun requestAddTile(context: Context, onAdded: () -> Unit) {
    val statusBar = context.getSystemService(StatusBarManager::class.java) ?: return
    statusBar.requestAddTileService(
        ComponentName(context, FlashlightTileService::class.java),
        context.getString(R.string.tile_flashlight),
        TileIcon.createWithResource(context, R.drawable.ic_tile_flashlight),
        context.mainExecutor,
    ) { result ->
        if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
            result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
        ) {
            onAdded()
        }
    }
}
