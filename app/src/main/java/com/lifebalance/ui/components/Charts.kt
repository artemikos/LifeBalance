package com.lifebalance.ui.components

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifebalance.ui.theme.LbTheme
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import androidx.compose.ui.graphics.nativeCanvas

@Composable
fun BarChart(
    values: List<Float>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    goal: Float? = null,
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
    highlight: Color = LbTheme.colors.accent,
    height: Dp = 170.dp,
) {
    val c = LbTheme.colors
    val density = LocalDensity.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val onSel by rememberUpdatedState(onSelect)
    val paint = remember(c.textSecondary, density) {
        Paint().apply {
            isAntiAlias = true
            color = c.textSecondary.toArgb()
            textSize = with(density) { 11.sp.toPx() }
            textAlign = Paint.Align.CENTER
        }
    }
    Canvas(
        modifier.fillMaxWidth().height(height).pointerInput(values.size) {
            detectTapGestures { o ->
                if (values.isNotEmpty()) onSel?.invoke((o.x / size.width * values.size).toInt().coerceIn(0, values.size - 1))
            }
        },
    ) {
        val n = values.size
        if (n == 0) return@Canvas
        val labelH = 22.dp.toPx()
        val chartH = size.height - labelH
        val maxV = max(values.maxOrNull() ?: 0f, goal ?: 0f).coerceAtLeast(1f)
        val slot = size.width / n
        val barW = min(slot * 0.55f, 20.dp.toPx())
        goal?.let { g ->
            val y = chartH - chartH * g / maxV
            drawLine(
                c.textSecondary.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y),
                strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
            )
        }
        val step = ceil(n / 7f).toInt().coerceAtLeast(1)
        values.forEachIndexed { i, v ->
            val h = max(chartH * (v / maxV) * appear.value, 3.dp.toPx())
            val x = slot * i + (slot - barW) / 2
            val isSel = selected == i
            drawRoundRect(
                if (isSel) highlight else c.muted, Offset(x, chartH - h), Size(barW, h), CornerRadius(barW / 2),
            )
            if ((n - 1 - i) % step == 0 && i < labels.size) {
                drawContext.canvas.nativeCanvas.drawText(labels[i], slot * i + slot / 2, size.height - 4.dp.toPx(), paint)
            }
        }
    }
}

data class DonutSegment(val value: Float, val color: Color)

@Composable
fun DonutChart(
    segments: List<DonutSegment>,
    modifier: Modifier = Modifier,
    stroke: Dp = 18.dp,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val c = LbTheme.colors
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val tl = Offset(sw / 2, sw / 2)
            val sz = Size(size.width - sw, size.height - sw)
            drawArc(c.divider, 0f, 360f, false, tl, sz, style = Stroke(sw))
            val total = segments.sumOf { it.value.toDouble() }.toFloat()
            if (total > 0f) {
                val gap = if (segments.size > 1) 3f else 0f
                var start = -90f
                segments.forEach { s ->
                    val sweep = 360f * s.value / total
                    val drawn = max(sweep - gap, 0.5f) * appear.value
                    drawArc(s.color, start + gap / 2, drawn, false, tl, sz, style = Stroke(sw))
                    start += sweep
                }
            }
        }
        content()
    }
}

@Composable
fun LineChart(
    values: List<Float>,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
    lineColor: Color = LbTheme.colors.accent,
) {
    val c = LbTheme.colors
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val onSel by rememberUpdatedState(onSelect)
    val n = values.size
    val pick: (Float, Float) -> Unit = { x, w ->
        if (n > 1 && w > 0f) onSel?.invoke((x / w * (n - 1)).let { Math.round(it) }.coerceIn(0, n - 1))
    }
    Canvas(
        modifier.fillMaxWidth().height(140.dp)
            .pointerInput(n) { detectTapGestures { o -> pick(o.x, size.width.toFloat()) } }
            .pointerInput(n) {
                detectDragGestures(
                    onDragStart = { o -> pick(o.x, size.width.toFloat()) },
                    onDrag = { ch, _ -> pick(ch.position.x, size.width.toFloat()) },
                )
            },
    ) {
        if (n < 2) return@Canvas
        val pad = 10.dp.toPx()
        val minV = values.min()
        val maxV = max(values.max(), minV + 0.1f)
        val h = size.height - pad * 2
        fun px(i: Int) = size.width * i / (n - 1)
        fun py(v: Float) = pad + h - h * (v - minV) / (maxV - minV)
        for (k in 0..2) {
            val y = pad + h * k / 2f
            drawLine(c.divider.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        val line = Path().apply {
            moveTo(px(0), py(values[0]))
            for (i in 1 until n) lineTo(px(i), py(values[i]))
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        clipRect(right = size.width * appear.value) {
            drawPath(area, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.18f), Color.Transparent)))
            drawPath(line, lineColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        selected?.takeIf { it in 0 until n }?.let { i ->
            val x = px(i)
            drawLine(c.textSecondary.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
            drawCircle(c.background, 7.dp.toPx(), Offset(x, py(values[i])))
            drawCircle(lineColor, 5.dp.toPx(), Offset(x, py(values[i])))
        }
    }
}
