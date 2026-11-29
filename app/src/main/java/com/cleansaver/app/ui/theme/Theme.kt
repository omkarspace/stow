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
    primary = StowLavender,
    onPrimary = StowPineDark,
    primaryContainer = StowPineElevated,
    onPrimaryContainer = StowInkOnDark,
    secondary = StowLavenderSoft,
    onSecondary = StowPineDark,
    secondaryContainer = StowPineMuted,
    onSecondaryContainer = StowInkOnDark,
    background = StowNightCanvas,
    onBackground = StowInkOnDark,
    surface = StowNightBlock,
    onSurface = StowInkOnDark,
    surfaceVariant = StowPineElevated,
    onSurfaceVariant = StowInkMutedOnDark,
    outline = StowNightBorder,
    outlineVariant = StowPineMuted,
    error = ErrorRedDark,
    errorContainer = ErrorContainerDark,
    onError = StowPineDark,
    onErrorContainer = ErrorRedDark
)

private val AmoledDarkColorScheme = DarkColorScheme.copy(
    background = Color.Black,
    surface = Color(0xFF0A0A0A)
)

// Signature BRIK-inspired Light Shell + Deep Pine Modular Blocks + Lavender Accent
private val LightColorScheme = lightColorScheme(
    primary = StowPineDark,
    onPrimary = StowInkOnDark,
    primaryContainer = StowLavender,
    onPrimaryContainer = StowPineDark,
    secondary = StowLavender,
    onSecondary = StowPineDark,
    secondaryContainer = StowPineMuted,
    onSecondaryContainer = StowInkOnDark,
    background = StowBoneCanvas,
    onBackground = StowInkOnLight,
    surface = StowPineDark,
    onSurface = StowInkOnDark,
    surfaceVariant = StowPineElevated,
    onSurfaceVariant = StowInkMutedOnDark,
    outline = StowPineMuted,
    outlineVariant = StowPineMuted,
    error = ErrorRedLight,
    errorContainer = ErrorContainerLight,
    onError = StowInkOnDark,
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
            val base = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (darkTheme && amoledDark) base.copy(background = Color.Black, surface = Color(0xFF0A0A0A)) else base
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
