package com.gituploader.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.spacing

/** Animated upload progress bar. progress in 0f..1f. */
@Composable
fun UploadProgressBar(progress: Float, label: String, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(350, easing = FastOutSlowInEasing), label = "upload")
    val color = if (p >= 1f) GitColors.Success else GitColors.Green
    Column(modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f) }) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = GitColors.TextPrimary)
            Text("${(p * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = GitColors.TextSecondary)
        }
        Spacer(Modifier.height(spacing.xs))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.extraSmall).background(GitColors.Elevated)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(p).background(color))
        }
    }
}

/** Checkmark that draws itself after a successful upload. */
@Composable
fun SuccessCheck(size: Dp = 72.dp, modifier: Modifier = Modifier) {
    val draw = remember { Animatable(0f) }
    val pop = remember { Animatable(.6f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = .55f))
        draw.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
    }
    Canvas(modifier.size(size).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
        .semantics { contentDescription = "Upload complete" }) {
        val w = drawContext.size.width
        val h = drawContext.size.height
        drawCircle(GitColors.Success)
        val path = Path().apply {
            moveTo(w * .28f, h * .52f)
            lineTo(w * .44f, h * .68f)
            lineTo(w * .73f, h * .36f)
        }
        val seg = Path()
        PathMeasure().apply { setPath(path, false); getSegment(0f, length * draw.value, seg, true) }
        drawPath(seg, GitColors.Background, style = Stroke(w * .09f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Refresh icon that rotates continuously while [refreshing] is true. */
@Composable
fun RefreshIndicator(refreshing: Boolean, onClick: () -> Unit) {
    val spin = rememberInfiniteTransition(label = "refresh").animateFloat(
        0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "angle",
    )
    IconButton(onClick, enabled = !refreshing) {
        Icon(Icons.Filled.Refresh, "Refresh", Modifier.rotate(if (refreshing) spin.value else 0f), tint = GitColors.TextSecondary)
    }
}
