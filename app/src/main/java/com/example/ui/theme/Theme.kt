package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class LiterasiSemanticColors(
    val success: Color,
    val danger: Color,
    val border: Color,
    val mutedText: Color,
    val cardSurface: Color
)

val LocalLiterasiColors = staticCompositionLocalOf {
    LiterasiSemanticColors(
        success = LightSuccess,
        danger = LightDanger,
        border = LightBorder,
        mutedText = LightMuted,
        cardSurface = LightCard
    )
}

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = Color(0xFFEDD9BE),
    onPrimaryContainer = LightText,
    secondary = LightMuted,
    onSecondary = LightOnPrimary,
    background = LightBackground,
    onBackground = LightText,
    surface = LightCard,
    onSurface = LightText,
    surfaceVariant = Color(0xFFEDE0CC),
    onSurfaceVariant = LightMuted,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = LightDanger,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = Color(0xFF4A331E),
    onPrimaryContainer = DarkText,
    secondary = DarkMuted,
    onSecondary = DarkOnPrimary,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkCard,
    onSurface = DarkText,
    surfaceVariant = Color(0xFF382A1E),
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkDanger,
    onError = DarkBackground
)

private val LiterasiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun LiterasiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) {
        LiterasiSemanticColors(
            success = DarkSuccess,
            danger = DarkDanger,
            border = DarkBorder,
            mutedText = DarkMuted,
            cardSurface = DarkCard
        )
    } else {
        LiterasiSemanticColors(
            success = LightSuccess,
            danger = LightDanger,
            border = LightBorder,
            mutedText = LightMuted,
            cardSurface = LightCard
        )
    }

    CompositionLocalProvider(LocalLiterasiColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LiterasiTypography,
            shapes = LiterasiShapes,
            content = content
        )
    }
}
