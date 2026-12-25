package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PulseForgeColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = VoidBlack,
    primaryContainer = ElectricCyanDim,
    onPrimaryContainer = ElectricCyan,
    secondary = CyberAmber,
    onSecondary = VoidBlack,
    secondaryContainer = CyberAmberDim,
    onSecondaryContainer = CyberAmber,
    tertiary = NeonMint,
    onTertiary = VoidBlack,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = ConsoleSlate,
    onSurface = TextPrimary,
    surfaceVariant = RackSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = ConsoleSlate,
    surfaceContainer = RackSurface,
    surfaceContainerHigh = RackSurfaceElevated,
    outline = RackBorder,
    outlineVariant = RackBorderSubtle,
    error = NeonCoral,
    onError = VoidBlack
)

private val PulseForgeShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun PulseForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PulseForgeColorScheme,
        typography = Typography,
        shapes = PulseForgeShapes,
        content = content
    )
}
