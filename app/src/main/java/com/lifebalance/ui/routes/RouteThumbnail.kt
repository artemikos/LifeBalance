package com.lifebalance.ui.routes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lifebalance.domain.NormPoint
import com.lifebalance.ui.theme.LbTheme

/** Миниатюра маршрута: рисуется на Canvas по нормализованным координатам, тайлы не нужны. */
@Composable
fun RouteThumbnail(points: List<NormPoint>, modifier: Modifier = Modifier, size: Dp = 64.dp) {
    val c = LbTheme.colors
    Canvas(modifier.size(size)) {
        val pad = 8.dp.toPx()
        val w = this.size.width - pad * 2
        val h = this.size.height - pad * 2
        if (points.size < 2) return@Canvas
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = pad + p.x * w
            val y = pad + p.y * h
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, c.textSecondary, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val last = points.last()
        drawCircle(c.accent, 3.dp.toPx(), Offset(pad + last.x * w, pad + last.y * h))
    }
}
