package com.vanigrid.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

object VaniGridColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF151B22)
    val SurfaceElevated = Color(0xFF1E2731)
    val PrimaryTeal = Color(0xFF1DB3A3)
    val OnPrimary = Color(0xFF041412)
    val ListeningRed = Color(0xFFE05353)
    val DevAmber = Color(0xFFE6A832)
    val TextPrimary = Color(0xFFF5F8FA)
    val TextSecondary = Color(0xFFB5C2CE)
    val SuccessGreen = Color(0xFF39B97A)
}

private val VaniGridColorScheme = ColorScheme(
    primary = VaniGridColors.PrimaryTeal,
    onPrimary = VaniGridColors.OnPrimary,
    primaryContainer = Color(0xFF0F403B),
    onPrimaryContainer = Color(0xFFA8F2E8),
    secondary = Color(0xFF63B3ED),
    onSecondary = Color(0xFF041320),
    background = VaniGridColors.Background,
    onBackground = VaniGridColors.TextPrimary,
    surfaceContainer = VaniGridColors.Surface,
    surfaceContainerLow = VaniGridColors.Surface,
    surfaceContainerHigh = VaniGridColors.SurfaceElevated,
    onSurface = VaniGridColors.TextPrimary,
    onSurfaceVariant = VaniGridColors.TextSecondary,
    error = VaniGridColors.ListeningRed,
    onError = Color(0xFF1F0606),
)

@Composable
fun VaniGridTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VaniGridColorScheme,
        content = content,
    )
}
