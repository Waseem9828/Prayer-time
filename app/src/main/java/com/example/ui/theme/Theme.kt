package com.example.ui.theme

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
data class NamazPalette(
    val canvas: Color,
    val card: Color,
    val activeCard: Color,
    val onActiveCard: Color,
    val divider: Color,
    val activeDivider: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val clockActive: Color,
    val clockGhost: Color,
    val accentGold: Color,
    val barBackground: Color
)

private val LightPalette = NamazPalette(
    canvas = SageCanvasLight,
    card = SageSurfaceLight,
    activeCard = OlivePrimary,
    onActiveCard = OliveOnPrimary,
    divider = SageDividerLight,
    activeDivider = OliveActiveDivider,
    inkPrimary = InkPrimaryLight,
    inkSecondary = InkSecondaryLight,
    clockActive = InkPrimaryLight,
    clockGhost = ClockGhostLight,
    accentGold = GoldAccent,
    barBackground = SageSurfaceLight.copy(alpha = 0.88f)
)

private val DarkPalette = NamazPalette(
    canvas = SageCanvasDark,
    card = SageSurfaceDark,
    activeCard = OlivePrimary,
    onActiveCard = OliveOnPrimary,
    divider = SageDividerDark,
    activeDivider = OliveActiveDivider,
    inkPrimary = InkPrimaryDark,
    inkSecondary = InkSecondaryDark,
    clockActive = InkPrimaryDark,
    clockGhost = ClockGhostDark,
    accentGold = GoldAccent,
    barBackground = SageSurfaceDark.copy(alpha = 0.94f)
)

val LocalNamazPalette = staticCompositionLocalOf { LightPalette }

private val LightColorScheme = lightColorScheme(
    primary = OlivePrimary,
    onPrimary = OliveOnPrimary,
    primaryContainer = OliveContainer,
    onPrimaryContainer = OliveOnContainer,
    secondary = OlivePrimaryDark,
    onSecondary = OliveOnPrimary,
    secondaryContainer = SageSurfaceVariantLight,
    onSecondaryContainer = InkPrimaryLight,
    tertiary = GoldAccent,
    background = SageCanvasLight,
    onBackground = InkPrimaryLight,
    surface = SageSurfaceLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = SageSurfaceVariantLight,
    onSurfaceVariant = InkSecondaryLight,
    outlineVariant = SageDividerLight,
    error = ErrorCrimson
)

private val DarkColorScheme = darkColorScheme(
    primary = OlivePrimary,
    onPrimary = OliveOnPrimary,
    primaryContainer = OlivePrimaryDark,
    onPrimaryContainer = InkPrimaryDark,
    secondary = GoldAccent,
    onSecondary = InkPrimaryLight,
    secondaryContainer = SageSurfaceVariantDark,
    onSecondaryContainer = InkPrimaryDark,
    tertiary = GoldAccent,
    background = SageCanvasDark,
    onBackground = InkPrimaryDark,
    surface = SageSurfaceDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = SageSurfaceVariantDark,
    onSurfaceVariant = InkSecondaryDark,
    outlineVariant = SageDividerDark,
    error = ErrorCrimson
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NamazTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val palette = if (darkTheme) DarkPalette else LightPalette

    CompositionLocalProvider(LocalNamazPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
