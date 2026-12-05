package com.cleansaver.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = StowVermilion,
    onPrimary = StowOnVermilion,
    primaryContainer = StowGraphite,
    onPrimaryContainer = StowInkOnDark,
    secondary = StowVermilion,
    onSecondary = StowOnVermilion,
    secondaryContainer = StowGunmetal,
    onSecondaryContainer = StowInkOnDark,
    background = StowNightCanvas,
    onBackground = StowInkOnDark,
    surface = StowNightBlock,
    onSurface = StowInkOnDark,
    surfaceVariant = StowGraphite,
    onSurfaceVariant = StowInkMutedOnDark,
    outline = StowNightBorder,
    outlineVariant = StowGunmetal,
    error = ErrorRedDark,
    errorContainer = ErrorContainerDark,
    onError = StowCharcoal,
    onErrorContainer = ErrorRedDark
)

private val AmoledDarkColorScheme = DarkColorScheme.copy(
    background = Color.Black,
    surface = Color(0xFF0E0F12)
)

// Tactile Hardware Light: Warm Matte Ceramic Canvas + Machined Charcoal Blocks + Signal Vermilion
private val LightColorScheme = lightColorScheme(
    primary = StowVermilion,
    onPrimary = StowOnVermilion,
    primaryContainer = StowVermilion,
    onPrimaryContainer = StowOnVermilion,
    secondary = StowVermilion,
    onSecondary = StowOnVermilion,
    secondaryContainer = StowGunmetal,
    onSecondaryContainer = StowInkOnDark,
    background = StowCeramic,
    onBackground = StowInkOnLight,
    surface = StowCharcoal,
    onSurface = StowInkOnDark,
    surfaceVariant = StowGraphite,
    onSurfaceVariant = StowInkMutedOnDark,
    surfaceContainerLowest = StowCharcoal,
    surfaceContainerLow = StowCharcoal,
    surfaceContainer = StowCharcoal,
    surfaceContainerHigh = StowGraphite,
    surfaceContainerHighest = StowGunmetal,
    outline = StowGunmetal,
    outlineVariant = StowGunmetal,
    error = ErrorRedLight,
    errorContainer = ErrorContainerLight,
    onError = StowOnVermilion,
    onErrorContainer = ErrorRedLight
)

@Composable
fun CleanSaverTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledDark: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val darkDyn = dynamicDarkColorScheme(context)
            if (darkTheme) {
                val base = darkDyn.copy(
                    secondary = darkDyn.primary,
                    onSecondary = darkDyn.onPrimary
                )
                if (amoledDark) base.copy(background = Color.Black, surface = Color(0xFF0E0F12)) else base
            } else {
                val lightDyn = dynamicLightColorScheme(context)
                LightColorScheme.copy(
                    background = lightDyn.background,
                    onBackground = lightDyn.onBackground,
                    surface = darkDyn.surfaceContainerHigh,
                    onSurface = darkDyn.onSurface,
                    surfaceVariant = darkDyn.surfaceVariant,
                    onSurfaceVariant = darkDyn.onSurfaceVariant,
                    secondary = darkDyn.primary,
                    onSecondary = darkDyn.onPrimary,
                    outline = darkDyn.outlineVariant
                )
            }
        }
        darkTheme && amoledDark -> AmoledDarkColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
