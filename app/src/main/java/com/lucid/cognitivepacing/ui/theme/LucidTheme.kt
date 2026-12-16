package com.lucid.cognitivepacing.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object LucidColors {
    val Background = Color(0xFF121212)
    val Surface = Color(0xFF1D1D1D)
    val SurfaceVariant = Color(0xFF27242E)
    val Primary = Color(0xFFB388FF)
    val PrimaryContainer = Color(0xFF38265C)
    val Success = Color(0xFF66BB6A)
    val Warning = Color(0xFFFFB74D)
    val Error = Color(0xFFEF5350)
    val OutlineVariant = Color(0xFF49444F)
    val OnSurface = Color(0xFFFFFFFF)
    val OnSurfaceVariant = Color(0xFFB8B5C0)
}

private val LucidDarkColorScheme = darkColorScheme(
    primary = LucidColors.Primary,
    onPrimary = Color(0xFF241440),
    primaryContainer = LucidColors.PrimaryContainer,
    onPrimaryContainer = LucidColors.OnSurface,
    secondary = Color(0xFFD0BCFF),
    onSecondary = Color(0xFF30204B),
    background = LucidColors.Background,
    onBackground = LucidColors.OnSurface,
    surface = LucidColors.Surface,
    onSurface = LucidColors.OnSurface,
    surfaceVariant = LucidColors.SurfaceVariant,
    onSurfaceVariant = LucidColors.OnSurfaceVariant,
    error = LucidColors.Error,
    onError = Color(0xFF3B0909),
    outline = Color(0xFF77717F),
    outlineVariant = Color(0xFF49444F)
)

@Composable
fun LucidTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LucidDarkColorScheme,
        content = content
    )
}
