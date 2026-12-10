package io.github.appsbys.core.design

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Fallback palette used when dynamic color (Material You) is unavailable or disabled.
 * Seed: deep teal.
 */
internal object SPalette {
    val Primary = Color(0xFF006A6A)
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimaryContainer = Color(0xFF9CF1F0)
    val OnPrimaryContainer = Color(0xFF002020)
    val Secondary = Color(0xFF4A6363)
    val OnSecondary = Color(0xFFFFFFFF)
    val SecondaryContainer = Color(0xFFCCE8E7)
    val OnSecondaryContainer = Color(0xFF051F1F)
    val Tertiary = Color(0xFF4B607C)
    val OnTertiary = Color(0xFFFFFFFF)
    val TertiaryContainer = Color(0xFFD3E4FF)
    val OnTertiaryContainer = Color(0xFF041C35)
    val Error = Color(0xFFBA1A1A)
    val Background = Color(0xFFF4FBFA)
    val OnBackground = Color(0xFF161D1D)
    val Surface = Color(0xFFF4FBFA)
    val OnSurface = Color(0xFF161D1D)
    val SurfaceVariant = Color(0xFFDAE5E4)
    val OnSurfaceVariant = Color(0xFF3F4948)
    val Outline = Color(0xFF6F7979)

    val PrimaryDark = Color(0xFF80D5D4)
    val OnPrimaryDark = Color(0xFF003737)
    val PrimaryContainerDark = Color(0xFF004F4F)
    val OnPrimaryContainerDark = Color(0xFF9CF1F0)
    val SecondaryDark = Color(0xFFB0CCCB)
    val OnSecondaryDark = Color(0xFF1B3534)
    val SecondaryContainerDark = Color(0xFF324B4B)
    val OnSecondaryContainerDark = Color(0xFFCCE8E7)
    val TertiaryDark = Color(0xFFB3C8E8)
    val OnTertiaryDark = Color(0xFF1C314B)
    val TertiaryContainerDark = Color(0xFF334863)
    val OnTertiaryContainerDark = Color(0xFFD3E4FF)
    val ErrorDark = Color(0xFFFFB4AB)
    val BackgroundDark = Color(0xFF0E1514)
    val OnBackgroundDark = Color(0xFFDDE4E3)
    val SurfaceDark = Color(0xFF0E1514)
    val OnSurfaceDark = Color(0xFFDDE4E3)
    val SurfaceVariantDark = Color(0xFF3F4948)
    val OnSurfaceVariantDark = Color(0xFFBEC9C8)
    val OutlineDark = Color(0xFF889392)
}

internal val SLightColorScheme = lightColorScheme(
    primary = SPalette.Primary,
    onPrimary = SPalette.OnPrimary,
    primaryContainer = SPalette.PrimaryContainer,
    onPrimaryContainer = SPalette.OnPrimaryContainer,
    secondary = SPalette.Secondary,
    onSecondary = SPalette.OnSecondary,
    secondaryContainer = SPalette.SecondaryContainer,
    onSecondaryContainer = SPalette.OnSecondaryContainer,
    tertiary = SPalette.Tertiary,
    onTertiary = SPalette.OnTertiary,
    tertiaryContainer = SPalette.TertiaryContainer,
    onTertiaryContainer = SPalette.OnTertiaryContainer,
    error = SPalette.Error,
    background = SPalette.Background,
    onBackground = SPalette.OnBackground,
    surface = SPalette.Surface,
    onSurface = SPalette.OnSurface,
    surfaceVariant = SPalette.SurfaceVariant,
    onSurfaceVariant = SPalette.OnSurfaceVariant,
    outline = SPalette.Outline,
)

internal val SDarkColorScheme = darkColorScheme(
    primary = SPalette.PrimaryDark,
    onPrimary = SPalette.OnPrimaryDark,
    primaryContainer = SPalette.PrimaryContainerDark,
    onPrimaryContainer = SPalette.OnPrimaryContainerDark,
    secondary = SPalette.SecondaryDark,
    onSecondary = SPalette.OnSecondaryDark,
    secondaryContainer = SPalette.SecondaryContainerDark,
    onSecondaryContainer = SPalette.OnSecondaryContainerDark,
    tertiary = SPalette.TertiaryDark,
    onTertiary = SPalette.OnTertiaryDark,
    tertiaryContainer = SPalette.TertiaryContainerDark,
    onTertiaryContainer = SPalette.OnTertiaryContainerDark,
    error = SPalette.ErrorDark,
    background = SPalette.BackgroundDark,
    onBackground = SPalette.OnBackgroundDark,
    surface = SPalette.SurfaceDark,
    onSurface = SPalette.OnSurfaceDark,
    surfaceVariant = SPalette.SurfaceVariantDark,
    onSurfaceVariant = SPalette.OnSurfaceVariantDark,
    outline = SPalette.OutlineDark,
)
