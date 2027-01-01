package com.ammar.aiscanner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Brand colours, shared with the launcher icon and store graphics. */
object Brand {
    val Indigo = Color(0xFF4D6BFF)
    val Violet = Color(0xFF5B2EE0)
    val Amber = Color(0xFFFFC94D)
    val gradient: Brush get() = Brush.linearGradient(listOf(Indigo, Violet))
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF4D5BF5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E5FF),
    onPrimaryContainer = Color(0xFF0E1760),
    secondary = Color(0xFF5B5E78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E5FF),
    onSecondaryContainer = Color(0xFF1A2370),
    tertiary = Color(0xFFB57A00),
    tertiaryContainer = Color(0xFFFFEFC8),
    onTertiaryContainer = Color(0xFF3D2800),
    background = Color(0xFFF5F6FB),
    onBackground = Color(0xFF15171F),
    surface = Color(0xFFF5F6FB),
    onSurface = Color(0xFF15171F),
    surfaceVariant = Color(0xFFE6E8F2),
    onSurfaceVariant = Color(0xFF5A5E70),
    outline = Color(0xFFB9BCCB),
    outlineVariant = Color(0xFFDDE0EA),
    // Neutral, slightly cool containers (Material's defaults are lavender-tinted).
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFBFE),
    surfaceContainer = Color(0xFFF1F2F8),
    surfaceContainerHigh = Color(0xFFECEEF5),
    surfaceContainerHighest = Color(0xFFE6E8F1)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB8C0FF),
    onPrimary = Color(0xFF15207A),
    primaryContainer = Color(0xFF3341C9),
    onPrimaryContainer = Color(0xFFE2E5FF),
    secondary = Color(0xFFC3C5DD),
    secondaryContainer = Color(0xFF2D3480),
    onSecondaryContainer = Color(0xFFE2E5FF),
    tertiary = Color(0xFFFFC94D),
    tertiaryContainer = Color(0xFF5A3F00),
    onTertiaryContainer = Color(0xFFFFEFC8),
    background = Color(0xFF101218),
    surface = Color(0xFF101218),
    surfaceVariant = Color(0xFF2A2D38),
    onSurfaceVariant = Color(0xFFC3C6D4),
    outline = Color(0xFF5C6070),
    outlineVariant = Color(0xFF353845),
    surfaceContainerLowest = Color(0xFF0B0D12),
    surfaceContainerLow = Color(0xFF171920),
    surfaceContainer = Color(0xFF1B1D25),
    surfaceContainerHigh = Color(0xFF23262F),
    surfaceContainerHighest = Color(0xFF2C2F39)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private val AppTypography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    )
}

@Composable
fun ScannerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        shapes = AppShapes,
        typography = AppTypography,
        content = content
    )
}
