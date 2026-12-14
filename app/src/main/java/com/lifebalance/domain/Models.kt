package com.lifebalance.domain

import java.time.LocalDate

enum class WorkoutType(val label: String, val maxSpeedMps: Double) {
    WALK("Пешком", 4.5),
    RUN("Бег", 10.0),
    BIKE("Велосипед", 22.0),
    HIKE("Поход", 4.5),
    SCOOTER("Самокат", 12.0),
    OTHER("Другое", 40.0);

    companion object {
        fun from(name: String?): WorkoutType = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

/** Точка маршрута для отрисовки (speed — м/с). */
data class RoutePoint(val lat: Double, val lon: Double, val speed: Float)

data class MarkerState(val lat: Double, val lon: Double, val bearing: Float?)

data class NormPoint(val x: Float, val y: Float)

enum class RecStatus { IDLE, ACTIVE, PAUSED }

data class RecordingState(
    val workoutId: Long = 0,
    val type: WorkoutType = WorkoutType.WALK,
    val status: RecStatus = RecStatus.IDLE,
    val movingTimeMs: Long = 0,
    val distanceM: Double = 0.0,
    val speedMps: Double = 0.0,
    val avgSpeedMps: Double = 0.0,
    val maxSpeedMps: Double = 0.0,
    val steps: Int = 0,
)

data class LiveLocation(val lat: Double, val lon: Double, val bearing: Float?, val accuracy: Float)

data class DayBar(val date: LocalDate, val steps: Int, val goal: Int) {
    val progress: Float get() = if (goal > 0) steps.toFloat() / goal else 0f
}
