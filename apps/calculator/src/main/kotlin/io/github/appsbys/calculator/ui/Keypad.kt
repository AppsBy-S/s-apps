package io.github.appsbys.calculator.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.appsbys.calculator.R
import io.github.appsbys.calculator.engine.AngleUnit
import io.github.appsbys.calculator.engine.Symbols

enum class KeyStyle { Number, Operator, Function, Clear, Equals, ToggleOn }

/** The standard 4×5 pad: digits, the four operations, %, parentheses, backspace and equals. */
@Composable
fun BasicPad(
    onKey: (Key) -> Unit,
    textSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        KeyRow {
            TextKey(stringResource(R.string.key_clear), KeyStyle.Clear, textSize, { onKey(Key.Clear) },
                description = stringResource(R.string.cd_clear))
            TextKey("( )", KeyStyle.Operator, textSize, { onKey(Key.Parenthesis) },
                description = stringResource(R.string.cd_parentheses))
            TextKey("%", KeyStyle.Operator, textSize, { onKey(Key.Postfix("%")) },
                description = stringResource(R.string.cd_percent))
            TextKey("÷", KeyStyle.Operator, textSize, { onKey(Key.Operator(Symbols.DIVIDE)) },
                description = stringResource(R.string.cd_divide))
        }
        KeyRow {
            DigitKeys("789", onKey, textSize)
            TextKey("×", KeyStyle.Operator, textSize, { onKey(Key.Operator(Symbols.TIMES)) },
                description = stringResource(R.string.cd_multiply))
        }
        KeyRow {
            DigitKeys("456", onKey, textSize)
            TextKey("−", KeyStyle.Operator, textSize, { onKey(Key.Operator(Symbols.MINUS)) },
                description = stringResource(R.string.cd_minus))
        }
        KeyRow {
            DigitKeys("123", onKey, textSize)
            TextKey("+", KeyStyle.Operator, textSize, { onKey(Key.Operator(Symbols.PLUS)) },
                description = stringResource(R.string.cd_plus))
        }
        KeyRow {
            DigitKeys("0", onKey, textSize)
            TextKey(".", KeyStyle.Number, textSize, { onKey(Key.Dot) },
                description = stringResource(R.string.cd_point))
            IconKey(
                icon = CalcIcons.Backspace,
                description = stringResource(R.string.cd_backspace),
                onClick = { onKey(Key.Backspace) },
                onLongClick = { onKey(Key.Clear) },
            )
            TextKey("=", KeyStyle.Equals, textSize, { onKey(Key.Equals) },
                description = stringResource(R.string.cd_equals))
        }
    }
}

/**
 * Scientific functions. INV swaps sin/cos/tan for their inverses and ln/log for eˣ/10ˣ.
 */
@Composable
fun ScientificPad(
    angleUnit: AngleUnit,
    inverse: Boolean,
    onKey: (Key) -> Unit,
    onToggleInverse: () -> Unit,
    onToggleAngleUnit: () -> Unit,
    textSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val f = KeyStyle.Function
    Column(modifier) {
        KeyRow {
            TextKey("INV", if (inverse) KeyStyle.ToggleOn else f, textSize, onToggleInverse,
                description = stringResource(R.string.cd_inverse))
            TextKey(
                if (angleUnit == AngleUnit.Degrees) "DEG" else "RAD", f, textSize, onToggleAngleUnit,
                description = stringResource(
                    if (angleUnit == AngleUnit.Degrees) R.string.cd_degrees else R.string.cd_radians,
                ),
            )
            for (name in listOf("sin", "cos", "tan")) {
                val label = if (inverse) "$name⁻¹" else name
                val insert = if (inverse) "a$name(" else "$name("
                TextKey(label, f, textSize, { onKey(Key.OperandStart(insert)) })
            }
        }
        KeyRow {
            if (inverse) {
                TextKey("eˣ", f, textSize, { onKey(Key.OperandStart("e^(")) })
                TextKey("10ˣ", f, textSize, { onKey(Key.OperandStart("10^(")) })
            } else {
                TextKey("ln", f, textSize, { onKey(Key.OperandStart("ln(")) })
                TextKey("log", f, textSize, { onKey(Key.OperandStart("log(")) })
            }
            TextKey("√", f, textSize, { onKey(Key.OperandStart("√")) },
                description = stringResource(R.string.cd_sqrt))
            TextKey("xʸ", f, textSize, { onKey(Key.Operator(Symbols.POWER)) },
                description = stringResource(R.string.cd_power))
            TextKey("x!", f, textSize, { onKey(Key.Postfix("!")) },
                description = stringResource(R.string.cd_factorial))
        }
        KeyRow {
            TextKey("π", f, textSize, { onKey(Key.OperandStart("π")) },
                description = stringResource(R.string.cd_pi))
            TextKey("e", f, textSize, { onKey(Key.OperandStart("e")) },
                description = stringResource(R.string.cd_e))
            TextKey("(", f, textSize, { onKey(Key.OperandStart("(")) })
            TextKey(")", f, textSize, { onKey(Key.Postfix(")")) })
            TextKey("x²", f, textSize, { onKey(Key.Postfix("^2")) },
                description = stringResource(R.string.cd_square))
        }
    }
}

@Composable
private fun ColumnScope.KeyRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        content = content,
    )
}

@Composable
private fun RowScope.DigitKeys(digits: String, onKey: (Key) -> Unit, textSize: TextUnit) {
    for (d in digits) TextKey(d.toString(), KeyStyle.Number, textSize, { onKey(Key.Digit(d)) })
}

@Composable
private fun RowScope.TextKey(
    label: String,
    style: KeyStyle,
    textSize: TextUnit,
    onClick: () -> Unit,
    description: String? = null,
) {
    KeySurface(style, onClick, null, description ?: label) { color ->
        Text(
            text = label,
            color = color,
            fontSize = textSize,
            fontWeight = if (style == KeyStyle.Number) FontWeight.Normal else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun RowScope.IconKey(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    KeySurface(KeyStyle.Operator, onClick, onLongClick, description) { color ->
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun RowScope.KeySurface(
    style: KeyStyle,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    description: String,
    content: @Composable (Color) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val (background, foreground) = when (style) {
        KeyStyle.Number -> scheme.surfaceContainerHighest to scheme.onSurface
        KeyStyle.Operator -> scheme.secondaryContainer to scheme.onSecondaryContainer
        KeyStyle.Function -> scheme.surfaceContainer to scheme.onSurfaceVariant
        KeyStyle.Clear -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        KeyStyle.Equals -> scheme.primary to scheme.onPrimary
        KeyStyle.ToggleOn -> scheme.primaryContainer to scheme.onPrimaryContainer
    }
    val view = LocalView.current
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(4.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(background)
            .combinedClickable(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                },
                onLongClick = onLongClick?.let {
                    {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        it()
                    }
                },
            )
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        content(foreground)
    }
}
