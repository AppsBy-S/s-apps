package io.github.appsbys.calculator.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.appsbys.calculator.R
import io.github.appsbys.calculator.engine.AngleUnit
import io.github.appsbys.calculator.engine.CalcError
import io.github.appsbys.calculator.engine.NumberFormat

/**
 * The expression (shrinks to fit as it grows) and, below it, the live result or an error.
 * Long-press either line to copy it.
 */
@Composable
fun CalcDisplay(
    state: CalcUiState,
    maxFontSize: TextUnit,
    showAngleUnit: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.End,
    ) {
        if (showAngleUnit) {
            Text(
                text = stringResource(
                    if (state.angleUnit == AngleUnit.Degrees) R.string.unit_degrees else R.string.unit_radians,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.BottomEnd,
        ) {
            val empty = state.expression.isEmpty()
            BasicText(
                text = if (empty) "0" else NumberFormat.group(state.expression),
                style = TextStyle(
                    color = if (empty) scheme.onSurfaceVariant else scheme.onSurface,
                    fontWeight = FontWeight.Light,
                    textAlign = TextAlign.End,
                    fontFeatureSettings = "tnum",
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = maxFontSize, stepSize = 2.sp),
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .fillMaxWidth()
                    .copyOnLongPress { if (!empty) copyToClipboard(context, state.expression) },
            )
        }
        val error = state.error
        val resultText = when {
            error != null -> stringResource(error.messageRes())
            state.preview != null -> NumberFormat.group(state.preview)
            else -> ""
        }
        Text(
            text = resultText,
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            color = if (error != null) scheme.error else scheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .padding(top = 4.dp)
                .copyOnLongPress { state.preview?.let { copyToClipboard(context, it) } },
        )
    }
}

@Composable
private fun Modifier.copyOnLongPress(onCopy: () -> Unit): Modifier = combinedClickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClickLabel = null,
    onLongClickLabel = stringResource(R.string.copy),
    onLongClick = onCopy,
    onClick = {},
)

fun CalcError.messageRes(): Int = when (this) {
    CalcError.Syntax -> R.string.error_syntax
    CalcError.DivideByZero -> R.string.error_divide_by_zero
    CalcError.Domain -> R.string.error_domain
    CalcError.Overflow -> R.string.error_overflow
}
