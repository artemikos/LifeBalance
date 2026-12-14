@file:OptIn(ExperimentalMaterial3Api::class)

package com.lifebalance.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.ElectricScooter
import androidx.compose.material.icons.rounded.Hiking
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifebalance.domain.WorkoutType
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType
import kotlin.math.roundToInt

val WorkoutType.icon: ImageVector
    get() = when (this) {
        WorkoutType.WALK -> Icons.Rounded.DirectionsWalk
        WorkoutType.RUN -> Icons.Rounded.DirectionsRun
        WorkoutType.BIKE -> Icons.Rounded.DirectionsBike
        WorkoutType.HIKE -> Icons.Rounded.Hiking
        WorkoutType.SCOOTER -> Icons.Rounded.ElectricScooter
        WorkoutType.OTHER -> Icons.Rounded.MoreHoriz
    }

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    elevated: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LbTheme.colors
    val shape = RoundedCornerShape(24.dp)
    val color = if (elevated) c.elevated else c.surface
    val border = BorderStroke(1.dp, c.divider.copy(alpha = 0.5f))
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = color, border = border) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(modifier = modifier, shape = shape, color = color, border = border) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    unit: String? = null,
    modifier: Modifier = Modifier,
    caption: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = LbTheme.colors
    AppCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(18.dp)) {
        Text(label, style = LbType.caption, color = c.textSecondary)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = LbType.numberM, color = c.text)
            if (unit != null) {
                Text(" $unit", style = LbType.body, color = c.textSecondary, modifier = Modifier.padding(bottom = 5.dp))
            }
        }
        if (caption != null) {
            Spacer(Modifier.height(4.dp))
            Text(caption, style = LbType.label, color = c.muted)
        }
    }
}

@Composable
fun RingProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 16.dp,
    color: Color = LbTheme.colors.accent,
    track: Color = LbTheme.colors.divider,
    content: @Composable BoxScope.() -> Unit = {},
) {
    var target by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(progress) { target = progress.coerceIn(0f, 1f) }
    val anim by animateFloatAsState(target, tween(1000, easing = FastOutSlowInEasing), label = "ring")
    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = strokeWidth.toPx()
            val tl = Offset(sw / 2, sw / 2)
            val sz = Size(size.width - sw, size.height - sw)
            drawArc(track, 0f, 360f, false, tl, sz, style = Stroke(sw))
            if (anim > 0.001f) {
                drawArc(color, -90f, 360f * anim, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/** Плавно меняющееся число. */
@Composable
fun AnimatedNumber(
    value: Float,
    format: (Float) -> String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    var target by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(value) { target = value }
    val v by animateFloatAsState(target, tween(900, easing = FastOutSlowInEasing), label = "num")
    Text(format(v), style = style, color = color, modifier = modifier, textAlign = textAlign)
}

@Composable
fun AnimatedInt(value: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier, format: (Int) -> String = { com.lifebalance.core.Fmt.int(it) }) {
    AnimatedNumber(value.toFloat(), { format(it.roundToInt()) }, style, color, modifier)
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LbTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = LbType.headlineM, color = c.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(text, style = LbType.body, color = c.textSecondary, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(24.dp))
            PrimaryButton(actionLabel, onAction)
        }
    }
}

@Composable
fun PermissionCard(
    icon: ImageVector,
    title: String,
    text: String,
    buttonLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LbTheme.colors
    AppCard(modifier = modifier.fillMaxWidth(), elevated = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.size(12.dp))
            Text(title, style = LbType.bodyL, color = c.text)
        }
        Spacer(Modifier.height(8.dp))
        Text(text, style = LbType.body, color = c.textSecondary)
        Spacer(Modifier.height(16.dp))
        SecondaryButton(buttonLabel, onClick)
    }
}

/** Единственный «лаймовый» элемент экрана — главная кнопка. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LbTheme.colors
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = c.accent, contentColor = c.onAccent,
            disabledContainerColor = c.elevated, disabledContentColor = c.muted,
        ),
    ) { Text(text, style = LbType.bodyL.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LbTheme.colors
    Button(
        onClick = onClick, modifier = modifier.height(48.dp), shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.elevated, contentColor = c.text),
    ) { Text(text, style = LbType.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)) }
}

@Composable
fun SegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LbTheme.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, s ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) c.elevated else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(bg)
                    .clickable { onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(s, style = LbType.caption, color = if (sel) c.text else c.textSecondary) }
        }
    }
}

@Composable
fun LbTopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    val c = LbTheme.colors
    Row(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = c.text) }
        } else Spacer(Modifier.size(12.dp))
        Text(title, style = LbType.headlineM, color = c.text, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun AppIcon(pkg: String, loader: suspend (String) -> ImageBitmap?, modifier: Modifier = Modifier) {
    val c = LbTheme.colors
    val bmp by produceState<ImageBitmap?>(null, pkg) { value = loader(pkg) }
    Box(modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.elevated)) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
}
