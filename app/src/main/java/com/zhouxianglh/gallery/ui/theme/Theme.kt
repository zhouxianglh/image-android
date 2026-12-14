package com.zhouxianglh.gallery.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Background = Color(0xFF0D1117)
private val Surface = Color(0xFF161B22)
private val SurfaceVariant = Color(0xFF21262D)
private val Outline = Color(0xFF30363D)
private val Primary = Color(0xFFFFA8B4)
private val OnPrimary = Color(0xFF3B0A16)
private val Secondary = Color(0xFF79C0FF)
private val Error = Color(0xFFFF7B72)
private val OnSurface = Color(0xFFE6EDF3)
private val OnSurfaceVariant = Color(0xFF9BA3AF)

private val TaohuayuanDarkScheme = darkColorScheme(
    primary = Primary,
    onPrimary = OnPrimary,
    primaryContainer = Color(0xFF5C1626),
    onPrimaryContainer = Color(0xFFFFD9DE),
    secondary = Secondary,
    onSecondary = Color(0xFF06263F),
    background = Background,
    onBackground = OnSurface,
    surface = Surface,
    onSurface = OnSurface,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = OnSurfaceVariant,
    outline = Outline,
    error = Error,
    onError = Color(0xFF2D0A07),
)

@Composable
fun TaohuayuanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TaohuayuanDarkScheme,
        typography = Typography(),
        content = content,
    )
}
