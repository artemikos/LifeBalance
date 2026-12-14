package com.lifebalance.domain

import kotlin.math.roundToInt

/** Оценки по шагам и антропометрии. В интерфейсе всегда подписываются «оценка». */
object StepEstimates {
    private const val DEFAULT_HEIGHT_CM = 170
    private const val DEFAULT_WEIGHT_KG = 70f

    fun distanceM(steps: Int, heightCm: Int?): Double =
        steps * (heightCm ?: DEFAULT_HEIGHT_CM) * 0.415 / 100.0

    fun kcal(steps: Int, heightCm: Int?, weightKg: Float?): Int {
        val km = distanceM(steps, heightCm) / 1000.0
        return (km * (weightKg ?: DEFAULT_WEIGHT_KG) * 0.75).roundToInt()
    }
}
