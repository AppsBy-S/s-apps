package io.github.appsbys.core.design

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * The shared theme for every S app.
 *
 * @param dynamicColor use the wallpaper-based Material You palette when available (Android 12+).
 */
@Composable
fun SAppsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> SDarkColorScheme
        else -> SLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = STypography,
        shapes = SShapes,
        content = content,
    )
}
