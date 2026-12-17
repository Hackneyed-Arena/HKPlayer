package com.hackneyed.hkplayer.ui.theme

import android.content.Context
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
    primary = M3DarkPrimary,
    onPrimary = M3DarkOnPrimary,
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF7FCFFF),
    onSecondary = Color(0xFF003355),
    secondaryContainer = M3DarkSecondaryContainer,
    onSecondaryContainer = M3DarkOnSecondaryContainer,
    tertiary = Color(0xFFD0BCFF),
    onTertiary = Color(0xFF381E72),
    background = M3DarkBg,
    onBackground = M3DarkText,
    surface = M3DarkBg,
    onSurface = M3DarkText,
    surfaceVariant = M3DarkSurfaceContainer,
    onSurfaceVariant = M3DarkSubtext,
    surfaceContainerLowest = Color(0xFF0C0E11),
    surfaceContainerLow = Color(0xFF16181C),
    surfaceContainer = M3DarkSurfaceContainer,
    surfaceContainerHigh = M3DarkSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF32343A),
    outline = M3DarkSubtext,
    outlineVariant = M3DarkDivider,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    inverseSurface = M3DarkText,
    inverseOnSurface = Color(0xFF2F3033),
    inversePrimary = M3LightPrimary,
    scrim = Color.Black
)

private val LightColorScheme = lightColorScheme(
    primary = M3LightPrimary,
    onPrimary = M3LightOnPrimary,
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF00639B),
    onSecondary = Color.White,
    secondaryContainer = M3LightSecondaryContainer,
    onSecondaryContainer = M3LightOnSecondaryContainer,
    tertiary = Color(0xFF6750A4),
    onTertiary = Color.White,
    background = M3LightBg,
    onBackground = M3LightText,
    surface = M3LightBg,
    onSurface = M3LightText,
    surfaceVariant = M3LightSurfaceContainerHigh,
    onSurfaceVariant = M3LightSubtext,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F4F6),
    surfaceContainer = M3LightSurfaceContainer,
    surfaceContainerHigh = M3LightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFE3E5EA),
    outline = Color(0xFF74777F),
    outlineVariant = M3LightDivider,
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    inverseSurface = Color(0xFF2F3033),
    inverseOnSurface = Color(0xFFF1F0F4),
    inversePrimary = M3DarkPrimary,
    scrim = Color.Black
)

@Composable
fun HKPlayerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Monet / Material You dynamic color on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
