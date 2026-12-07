package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = CivicTeal,
    onPrimary = Color.White,
    primaryContainer = CivicTealContainer,
    onPrimaryContainer = OnCivicTealContainer,
    secondary = BarangayGold,
    onSecondary = Color.White,
    secondaryContainer = BarangayGoldContainer,
    onSecondaryContainer = OnBarangayGoldContainer,
    tertiary = CivicTerracotta,
    onTertiary = Color.White,
    tertiaryContainer = CivicTerracottaContainer,
    onTertiaryContainer = OnCivicTerracottaContainer,
    background = IvoryBackground,
    onBackground = InkPrimary,
    surface = IvorySurface,
    onSurface = InkPrimary,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = IvoryOutline,
    error = StatusCrimson,
    onError = Color.White,
    errorContainer = StatusCrimsonBg,
    onErrorContainer = StatusCrimson
)

private val DarkColorScheme = darkColorScheme(
    primary = CivicTealLight,
    onPrimary = Color.White,
    primaryContainer = CivicTealDark,
    onPrimaryContainer = CivicTealContainer,
    secondary = BarangayGoldBright,
    onSecondary = OnBarangayGoldContainer,
    secondaryContainer = Color(0xFF4A3500),
    onSecondaryContainer = BarangayGoldContainer,
    tertiary = Color(0xFFE07A68),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF5A1E15),
    onTertiaryContainer = CivicTerracottaContainer,
    background = DarkBackground,
    onBackground = DarkInkPrimary,
    surface = DarkSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkSecondary,
    outline = DarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

val BarangayShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BarangayTrackTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = BarangayTypography,
        shapes = BarangayShapes,
        content = content
    )
}
