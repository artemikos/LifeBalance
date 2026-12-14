package com.lifebalance.data.workout

import android.location.Location
import com.lifebalance.domain.WorkoutType
import kotlin.math.max
import kotlin.math.min

/**
 * Фильтр GPS-точек:
 *  - плохая accuracy;
 *  - «скачки» (нереальная скорость для типа активности);
 *  - дрейф на стоянке (смещение меньше шума / скорость ~0).
 * Опорной остаётся последняя принятая точка, поэтому медленное движение не теряется.
 */
class GpsFilter {
    sealed interface Result {
        data object Rejected : Result
        data class Accepted(val distance: Double, val speed: Double, val bearing: Float) : Result
    }

    private var last: Location? = null
    private var speedEma = 0.0
    private var lastBearing = 0f

    fun reset() {
        last = null
        speedEma = 0.0
    }

    fun accept(loc: Location, type: WorkoutType): Result {
        if (!loc.hasAccuracy() || loc.accuracy > MAX_ACCURACY) return Result.Rejected
        val prev = last
        if (prev == null) {
            last = loc
            return Result.Accepted(0.0, 0.0, lastBearing)
        }
        val dt = (loc.time - prev.time) / 1000.0
        if (dt <= 0.0) return Result.Rejected
        val d = prev.distanceTo(loc).toDouble()
        val implied = d / dt
        if (implied > type.maxSpeedMps * 1.5) return Result.Rejected
        val threshold = max(MIN_STEP, min(loc.accuracy, prev.accuracy) * 0.6)
        if (d < threshold) return Result.Rejected
        if (loc.hasSpeed() && loc.speed < 0.3f && d < loc.accuracy) return Result.Rejected

        val raw = if (loc.hasSpeed() && loc.speed > 0f) loc.speed.toDouble() else implied
        speedEma = if (speedEma == 0.0) raw else 0.6 * speedEma + 0.4 * raw
        val bearing = if (loc.hasBearing() && raw > 0.8) loc.bearing
        else (prev.bearingTo(loc) + 360f) % 360f
        lastBearing = bearing
        last = loc
        return Result.Accepted(d, speedEma, bearing)
    }

    private companion object {
        const val MAX_ACCURACY = 25f
        const val MIN_STEP = 3.0
    }
}
