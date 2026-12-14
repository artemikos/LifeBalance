package com.lifebalance.core

import com.lifebalance.domain.RoutePoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object Geo {
    fun bearing(a: RoutePoint, b: RoutePoint): Float {
        val p1 = Math.toRadians(a.lat)
        val p2 = Math.toRadians(b.lat)
        val dl = Math.toRadians(b.lon - a.lon)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }

    fun lerp(a: Double, b: Double, t: Float): Double = a + (b - a) * t

    /** Интерполяция углов по кратчайшей дуге. */
    fun lerpAngle(a: Float, b: Float, t: Float): Float {
        val d = ((b - a + 540f) % 360f) - 180f
        return (a + d * t + 360f) % 360f
    }

    /** Скользящее среднее. */
    fun smooth(values: List<Float>, window: Int = 5): List<Float> {
        if (values.size < 3) return values
        val half = window / 2
        return values.indices.map { i ->
            val from = max(0, i - half)
            val to = min(values.lastIndex, i + half)
            var sum = 0f
            for (k in from..to) sum += values[k]
            sum / (to - from + 1)
        }
    }

    fun downsample(values: List<Float>, maxCount: Int): List<Float> {
        if (values.size <= maxCount) return values
        val step = values.size.toFloat() / maxCount
        return (0 until maxCount).map { values[(it * step).toInt()] }
    }
}
