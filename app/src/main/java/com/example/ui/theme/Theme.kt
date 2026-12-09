package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val BloxDarkColorScheme = darkColorScheme(
    primary = ElectricCobalt,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = NeonCyan,
    onSecondary = VoidObsidian,
    secondaryContainer = Color(0xFF164E63),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = ForgeAmber,
    onTertiary = VoidObsidian,
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = VoidObsidian,
    onBackground = TextPrimaryDark,
    surface = DeepSlate,
    onSurface = TextPrimaryDark,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = VoidObsidian,
    surfaceContainerLow = Color(0xFF101726),
    surfaceContainer = DeepSlate,
    surfaceContainerHigh = ElevatedSlate,
    surfaceContainerHighest = Color(0xFF24314D),
    outline = CardBorderSlate,
    outlineVariant = Color(0xFF1E293B),
    error = CoralHazard,
    onError = VoidObsidian
)

private val BloxLightColorScheme = lightColorScheme(
    primary = ElectricCobalt,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    tertiary = ForgeAmber,
    onTertiary = Color.White,
    background = CloudLight,
    onBackground = TextPrimaryLight,
    surface = CrispWhite,
    onSurface = TextPrimaryLight,
    surfaceVariant = SoftSurfaceLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFE11D48),
    onError = Color.White
)

val BloxForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BloxForgeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) BloxDarkColorScheme else BloxLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = BloxForgeTypography,
        shapes = BloxForgeShapes,
        content = content
    )
}
