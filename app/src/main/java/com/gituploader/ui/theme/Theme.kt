package com.gituploader.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

private val GitColorScheme = darkColorScheme(
    primary = GitColors.Green, onPrimary = GitColors.TextPrimary,
    primaryContainer = GitColors.GreenHover, onPrimaryContainer = GitColors.TextPrimary,
    secondary = GitColors.Blue, onSecondary = GitColors.Background,
    background = GitColors.Background, onBackground = GitColors.TextPrimary,
    surface = GitColors.Surface, onSurface = GitColors.TextPrimary,
    surfaceVariant = GitColors.Elevated, onSurfaceVariant = GitColors.TextSecondary,
    surfaceContainer = GitColors.Surface, surfaceContainerHigh = GitColors.Elevated,
    outline = GitColors.Border, outlineVariant = GitColors.Border,
    error = GitColors.Red, onError = GitColors.TextPrimary,
)

/** Git Uploader is dark-first by design: the GitHub dark palette is used regardless of system theme. */
@Composable
fun GitUploaderTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSpacing provides GitSpacing()) {
        MaterialTheme(colorScheme = GitColorScheme, typography = GitTypography, shapes = GitShapes, content = content)
    }
}

val spacing: GitSpacing @Composable get() = LocalSpacing.current

/** Respects the system "Remove animations" / animator scale = 0 setting. */
@Composable
fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
