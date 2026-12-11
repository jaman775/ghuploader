package com.gituploader.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

enum class GitButtonStyle { Primary, Secondary, Danger, Link }

@Composable
fun GitButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GitButtonStyle = GitButtonStyle.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(90), label = "press")

    val container = when (style) {
        GitButtonStyle.Primary -> if (pressed) GitColors.GreenHover else GitColors.Green
        GitButtonStyle.Secondary -> if (pressed) GitColors.Border else GitColors.Elevated
        GitButtonStyle.Danger -> if (pressed) GitColors.Red.copy(alpha = .2f) else Color.Transparent
        GitButtonStyle.Link -> Color.Transparent
    }
    val content = when (style) {
        GitButtonStyle.Primary -> GitColors.TextPrimary
        GitButtonStyle.Secondary -> GitColors.TextPrimary
        GitButtonStyle.Danger -> GitColors.Red
        GitButtonStyle.Link -> GitColors.Blue
    }
    val border = when {
        focused -> GitColors.Blue
        style == GitButtonStyle.Danger -> GitColors.Red
        style == GitButtonStyle.Secondary -> GitColors.Border
        style == GitButtonStyle.Primary -> GitColors.Green
        else -> Color.Transparent
    }

    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        interactionSource = source,
        modifier = modifier.heightIn(min = spacing.minTouchTarget).scale(scale),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(if (focused) 2.dp else 1.dp, border),
        colors = ButtonDefaults.buttonColors(
            containerColor = container, contentColor = content,
            disabledContainerColor = GitColors.Elevated.copy(alpha = .5f),
            disabledContentColor = GitColors.TextSecondary.copy(alpha = .6f),
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), color = content, strokeWidth = 2.dp)
            Spacer(Modifier.width(spacing.sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
