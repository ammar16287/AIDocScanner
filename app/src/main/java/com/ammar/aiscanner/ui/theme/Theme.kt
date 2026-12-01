package com.ammar.aiscanner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F5BEA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE3FF),
    onPrimaryContainer = Color(0xFF00174D),
    secondary = Color(0xFF5B5D72),
    secondaryContainer = Color(0xFFE1F3EA),
    onSecondaryContainer = Color(0xFF0E3B27),
    tertiary = Color(0xFFB7791F),
    background = Color(0xFFF7F8FC),
    surface = Color(0xFFF7F8FC)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4C5FF),
    onPrimary = Color(0xFF00297A),
    primaryContainer = Color(0xFF1E43B5),
    onPrimaryContainer = Color(0xFFDCE3FF),
    secondaryContainer = Color(0xFF1F4A36),
    onSecondaryContainer = Color(0xFFD3F2E2),
    tertiary = Color(0xFFFFC56B)
)

@Composable
fun ScannerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content
    )
}
