package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val WorldlotColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = PureWhite,
    primaryContainer = SurfaceElevated,
    onPrimaryContainer = CyanAccent,
    secondary = CyanAccent,
    onSecondary = BackgroundNavy,
    secondaryContainer = SecondaryNavy,
    onSecondaryContainer = PureWhite,
    tertiary = SuccessGreen,
    onTertiary = BackgroundNavy,
    tertiaryContainer = ColorTokens.TertiaryContainer,
    onTertiaryContainer = PureWhite,
    background = BackgroundNavy,
    onBackground = PureWhite,
    surface = SecondaryNavy,
    onSurface = PureWhite,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = BackgroundNavy,
    surfaceContainerLow = SecondaryNavy,
    surfaceContainer = SecondaryNavy,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHighlight,
    outline = BorderSubtle,
    outlineVariant = DimSlate,
    error = ErrorCrimson,
    onError = PureWhite
)

private object ColorTokens {
    val TertiaryContainer = androidx.compose.ui.graphics.Color(0xFF144743)
}

val WorldlotShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun WorldlotTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WorldlotColorScheme,
        typography = WorldlotTypography,
        shapes = WorldlotShapes,
        content = content
    )
}
