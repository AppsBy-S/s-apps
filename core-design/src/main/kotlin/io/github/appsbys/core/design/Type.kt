package io.github.appsbys.core.design

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Base = Typography()

/** Shared typography. Uses the system font so it follows the device (Roboto Flex on GrapheneOS). */
internal val STypography = Base.copy(
    displayLarge = Base.displayLarge.copy(fontWeight = FontWeight.Light),
    displayMedium = Base.displayMedium.copy(fontWeight = FontWeight.Light),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.Medium),
)

/** Large numeric style for clocks, timers and counters. Tabular figures avoid jitter while ticking. */
object SNumericStyles {
    val Huge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Light,
        fontSize = 72.sp,
        lineHeight = 80.sp,
        fontFeatureSettings = "tnum",
    )
    val Large = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        fontFeatureSettings = "tnum",
    )
    val Medium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontFeatureSettings = "tnum",
    )
}
