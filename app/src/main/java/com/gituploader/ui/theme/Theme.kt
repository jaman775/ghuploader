package com.gituploader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Gh {
    val Bg = Color(0xFF0D1117)
    val Surface = Color(0xFF161B22)
    val Elevated = Color(0xFF21262D)
    val Border = Color(0xFF30363D)
    val Text = Color(0xFFF0F6FC)
    val TextSecondary = Color(0xFF8B949E)
    val Muted = Color(0xFF6E7681)
    val Green = Color(0xFF238636)
    val GreenHover = Color(0xFF2EA043)
    val Blue = Color(0xFF58A6FF)
    val Red = Color(0xFFF85149)
    val Yellow = Color(0xFFD29922)
}

@Composable
fun GitUploaderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gh.Green,
            onPrimary = Color.White,
            secondary = Gh.Blue,
            background = Gh.Bg,
            onBackground = Gh.Text,
            surface = Gh.Surface,
            onSurface = Gh.Text,
            surfaceVariant = Gh.Elevated,
            onSurfaceVariant = Gh.TextSecondary,
            surfaceContainer = Gh.Surface,
            surfaceContainerHigh = Gh.Elevated,
            surfaceContainerHighest = Gh.Elevated,
            outline = Gh.Border,
            outlineVariant = Gh.Border,
            error = Gh.Red
        ),
        content = content
    )
}
