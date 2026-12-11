package com.gituploader.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gituploader.Graph
import com.gituploader.model.Banner
import com.gituploader.ui.theme.Gh
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------- animation helpers

@Composable
fun animationsEnabled(): Boolean {
    val ctx = LocalContext.current
    return remember {
        try {
            Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        } catch (e: Exception) {
            true
        }
    }
}

/** Gentle press feedback (scale-down) plus a click handler, with no ripple noise. */
fun Modifier.pressClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.98f else 1f, tween(90), label = "press")
    this
        .scale(s)
        .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

@Composable
fun countUp(target: Long): Long {
    val on = animationsEnabled()
    val a = remember(target) { Animatable(0f) }
    LaunchedEffect(target) {
        if (on) a.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) else a.snapTo(1f)
    }
    return (target * a.value).toLong()
}

/** Fade + upward slide used for list rows the first time they appear. */
@Composable
fun Stagger(index: Int, animate: Boolean, content: @Composable () -> Unit) {
    val on = animationsEnabled() && animate
    val a = remember { Animatable(if (on) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (on) {
            delay(index.coerceAtMost(10) * 40L)
            a.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
    }
    Box(
        Modifier.graphicsLayer {
            alpha = a.value
            translationY = (1f - a.value) * 24.dp.toPx()
        }
    ) { content() }
}

// ---------------------------------------------------------------------------- basics

@Composable
fun GhButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    container: Color = Gh.Green,
    pressedContainer: Color = Gh.GreenHover,
    contentColor: Color = Color.White,
    outlined: Boolean = false
) {
    val shape = RoundedCornerShape(8.dp)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(90), label = "btn")
    val bg = when {
        outlined -> if (pressed) Gh.Elevated else Gh.Surface
        !enabled && !loading -> container.copy(alpha = 0.4f)
        pressed -> pressedContainer
        else -> container
    }
    Row(
        modifier
            .scale(scale)
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(bg)
            .then(if (outlined) Modifier.border(1.dp, Gh.Border, shape) else Modifier)
            .clickable(interactionSource = src, indication = null, enabled = enabled && !loading, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val c = if (outlined) Gh.Text else contentColor
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), color = c, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            GhIcon(icon, c, 18.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = c.copy(alpha = if (enabled || loading) 1f else 0.6f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
fun GhBadge(text: String, icon: ImageVector?, tint: Color = Gh.TextSecondary) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .clip(shape)
            .border(1.dp, Gh.Border, shape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            GhIcon(icon, tint, 12.dp)
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun GhCard(
    modifier: Modifier = Modifier,
    borderColor: Color = Gh.Border,
    background: Color = Gh.Surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .padding(16.dp),
        content = content
    )
}

@Composable
fun ghFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Gh.Text,
    unfocusedTextColor = Gh.Text,
    errorTextColor = Gh.Text,
    focusedBorderColor = Gh.Blue,
    unfocusedBorderColor = Gh.Border,
    errorBorderColor = Gh.Red,
    cursorColor = Gh.Blue,
    focusedContainerColor = Gh.Bg,
    unfocusedContainerColor = Gh.Bg,
    errorContainerColor = Gh.Bg,
    focusedLabelColor = Gh.Blue,
    unfocusedLabelColor = Gh.TextSecondary,
    errorLabelColor = Gh.Red,
    focusedPlaceholderColor = Gh.Muted,
    unfocusedPlaceholderColor = Gh.Muted
)

@Composable
fun SpinnerCentered(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Gh.Green, strokeWidth = 3.dp)
    }
}

@Composable
fun StateMessage(
    title: String,
    body: String,
    icon: ImageVector,
    tint: Color = Gh.TextSecondary,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GhIcon(icon, tint, 36.dp)
        Spacer(Modifier.height(12.dp))
        Text(title, color = Gh.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(body, color = Gh.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            GhButton(actionText, onAction, outlined = true)
        }
    }
}

@Composable
fun RefreshIcon(spinning: Boolean, tint: Color = Gh.TextSecondary) {
    if (spinning) {
        val t = rememberInfiniteTransition(label = "spin")
        val r by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "rot")
        Icon(GhIcons.Refresh, null, Modifier.size(20.dp).rotate(r), tint)
    } else {
        Icon(GhIcons.Refresh, null, Modifier.size(20.dp), tint)
    }
}

// ---------------------------------------------------------------------------- segmented control

@Composable
fun SlidingSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val on = animationsEnabled()
    val shape = RoundedCornerShape(10.dp)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(Gh.Bg)
            .border(1.dp, Gh.Border, shape)
            .padding(3.dp)
    ) {
        val segW: Dp = maxWidth / options.size
        val x by animateDpAsState(segW * selected, if (on) tween(240, easing = FastOutSlowInEasing) else tween(0), label = "seg")
        Box(
            Modifier
                .offset(x = x)
                .width(segW)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(Gh.Elevated)
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (i == selected) Gh.Text else Gh.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- dialog

/** Confirmation dialog with a subtle fade + scale entrance. */
@Composable
fun GhDialog(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false
) {
    Dialog(onDismissRequest = onDismiss) {
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        AnimatedVisibility(shown, enter = fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.9f)) {
            val shape = RoundedCornerShape(14.dp)
            Surface(shape = shape, color = Gh.Surface, border = BorderStroke(1.dp, if (destructive) Gh.Red else Gh.Border)) {
                Column(Modifier.padding(20.dp)) {
                    Text(title, color = Gh.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(text, color = Gh.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(20.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDismiss) { Text("Cancel", color = Gh.TextSecondary) }
                        Spacer(Modifier.width(8.dp))
                        GhButton(
                            confirmText, onConfirm,
                            container = if (destructive) Gh.Red else Gh.Green,
                            pressedContainer = if (destructive) Color(0xFFDA3633) else Gh.GreenHover
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- banner

@Composable
fun BannerHost(modifier: Modifier = Modifier) {
    val banner by Graph.banner.collectAsStateWithLifecycle()
    var last by remember { mutableStateOf<Banner?>(null) }
    LaunchedEffect(banner) { if (banner != null) last = banner }
    AnimatedVisibility(
        visible = banner != null,
        modifier = modifier.statusBarsPadding().padding(12.dp),
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut()
    ) {
        last?.let { BannerCard(it) }
    }
}

@Composable
private fun BannerCard(b: Banner) {
    val (tint, icon) = when (b.kind) {
        Banner.Kind.SUCCESS -> Gh.GreenHover to GhIcons.Check
        Banner.Kind.ERROR -> Gh.Red to GhIcons.Warning
        Banner.Kind.INFO -> Gh.Blue to GhIcons.Branch
    }
    val pop = remember(b.id) { Animatable(0f) }
    LaunchedEffect(b.id) {
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    }
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Gh.Surface)
            .border(1.dp, tint, shape)
            .clickable { Graph.dismissBanner() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(26.dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clip(RoundedCornerShape(13.dp))
                .background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) { GhIcon(icon, tint, 16.dp) }
        Spacer(Modifier.width(12.dp))
        Text(b.text, color = Gh.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}
