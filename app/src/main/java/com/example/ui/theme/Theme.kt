package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = GeminiBlueLight,
    onPrimary = GeminiNavyDark,
    primaryContainer = GeminiReflectionContainer,
    onPrimaryContainer = GeminiNavyText,
    secondary = GeminiBlueLight,
    onSecondary = GeminiNavyDark,
    secondaryContainer = GeminiDeepOcean,
    onSecondaryContainer = GeminiReflectionContainer,
    background = ImmersiveBackground,
    onBackground = ImmersiveOnSurface,
    surface = ImmersiveSurface,
    onSurface = ImmersiveOnSurface,
    surfaceVariant = ImmersiveSurfaceContainer,
    onSurfaceVariant = ImmersiveOnSurfaceVariant,
    outline = ImmersiveBorder,
    outlineVariant = ImmersiveBorder
)

private val LightColorScheme = lightColorScheme(
    primary = GeminiNavyDark,
    onPrimary = GeminiReflectionContainer,
    primaryContainer = GeminiReflectionContainer,
    onPrimaryContainer = GeminiNavyText,
    secondary = GeminiDeepOcean,
    onSecondary = ImmersiveLightBackground,
    secondaryContainer = GeminiReflectionContainer,
    onSecondaryContainer = GeminiNavyDark,
    background = ImmersiveLightBackground,
    onBackground = ImmersiveLightOnSurface,
    surface = ImmersiveLightSurface,
    onSurface = ImmersiveLightOnSurface,
    surfaceVariant = ImmersiveLightSurfaceVariant,
    onSurfaceVariant = ImmersiveLightOnSurfaceVariant,
    outline = ImmersiveBorderLight,
    outlineVariant = ImmersiveBorderLight
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Default to Immersive UI dark aesthetics
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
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


