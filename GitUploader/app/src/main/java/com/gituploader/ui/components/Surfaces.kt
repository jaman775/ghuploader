package com.gituploader.ui.components

import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.gituploader.ui.theme.GitColors
import com.gituploader.ui.theme.rememberReduceMotion
import com.gituploader.ui.theme.spacing
import kotlinx.coroutines.delay

/** Standard card: #161B22 surface, #30363D border. */
@Composable
fun GitCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val base = Modifier.fillMaxWidth()
    val shape = MaterialTheme.shapes.medium
    val colors = CardDefaults.cardColors(containerColor = GitColors.Surface)
    val border = BorderStroke(1.dp, GitColors.Border)
    if (onClick != null) Card(onClick, modifier.then(base), shape = shape, colors = colors, border = border) {
        Column(Modifier.padding(spacing.lg), content = content)
    } else Card(modifier.then(base), shape = shape, colors = colors, border = border) {
        Column(Modifier.padding(spacing.lg), content = content)
    }
}

/** Fade + slide-up entrance, staggered by list index. Skipped when animations are disabled. */
@Composable
fun Modifier.cardAppear(index: Int): Modifier {
    if (rememberReduceMotion()) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay((index.coerceAtMost(8) * 40).toLong()); progress.animateTo(1f, tween(280)) }
    return graphicsLayer { alpha = progress.value; translationY = (1f - progress.value) * 24.dp.toPx() }
}

/** Loading skeleton block with a gentle pulse. */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier) {
    val a by rememberInfiniteTransition(label = "skeleton").animateFloat(
        .35f, .8f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "alpha",
    )
    Box(modifier.alpha(a).background(GitColors.Elevated, MaterialTheme.shapes.small))
}

@Composable
fun RepoCardSkeleton() = GitCard {
    SkeletonBlock(Modifier.fillMaxWidth(.5f).height(16.dp))
    Spacer(Modifier.height(spacing.sm))
    SkeletonBlock(Modifier.fillMaxWidth().height(12.dp))
    Spacer(Modifier.height(spacing.xs))
    SkeletonBlock(Modifier.fillMaxWidth(.7f).height(12.dp))
}

/** Smooth expandable section (settings, commit options, file details). */
@Composable
fun ExpandableSection(title: String, initiallyExpanded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, tween(220), label = "chevron")
    GitCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = spacing.minTouchTarget).clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = GitColors.TextPrimary)
            Icon(Icons.Filled.KeyboardArrowDown, if (expanded) "Collapse" else "Expand",
                Modifier.rotate(rotation), tint = GitColors.TextSecondary)
        }
        AnimatedVisibility(expanded, enter = expandVertically(tween(220)) + fadeIn(), exit = shrinkVertically(tween(180)) + fadeOut()) {
            Column(Modifier.padding(top = spacing.md), content = content)
        }
    }
}

/** Empty state with a softly pulsing icon. */
@Composable
fun EmptyState(title: String, message: String, actionText: String? = null, onAction: () -> Unit = {}) {
    val s by rememberInfiniteTransition(label = "empty").animateFloat(
        .96f, 1.06f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "pulse",
    )
    Column(Modifier.fillMaxWidth().padding(spacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.CloudUpload, null, Modifier.size(56.dp).graphicsLayer { scaleX = s; scaleY = s }, tint = GitColors.TextSecondary)
        Spacer(Modifier.height(spacing.lg))
        Text(title, style = MaterialTheme.typography.titleMedium, color = GitColors.TextPrimary)
        Spacer(Modifier.height(spacing.xs))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = GitColors.TextSecondary)
        if (actionText != null) { Spacer(Modifier.height(spacing.lg)); GitButton(actionText, onAction) }
    }
}
