package com.lifebalance.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

const val STATUS_ACTIVE = "ACTIVE"
const val STATUS_PAUSED = "PAUSED"
const val STATUS_FINISHED = "FINISHED"

/** date — ISO yyyy-MM-dd. steps = counter - baseline. */
@Entity(tableName = "daily_steps")
data class DailySteps(
    @PrimaryKey val date: String,
    val steps: Int,
    val goal: Int,
    val baseline: Long,
    val lastCounter: Long,
)

@Entity(tableName = "hourly_steps", primaryKeys = ["date", "hour"])
data class HourlySteps(
    val date: String,
    val hour: Int,
    val steps: Int,
)

/** endTime == null и status != FINISHED — запись ещё идёт (или была прервана). */
@Entity(tableName = "workouts")
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val startTime: Long,
    val endTime: Long? = null,
    val distance: Double = 0.0,
    val movingTime: Long = 0,
    val avgSpeed: Double = 0.0,
    val maxSpeed: Double = 0.0,
    val steps: Int = 0,
    val stepsAtStart: Int = 0,
    val status: String = STATUS_ACTIVE,
)

@Entity(
    tableName = "track_points",
    foreignKeys = [ForeignKey(
        entity = Workout::class,
        parentColumns = ["id"],
        childColumns = ["workoutId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("workoutId")],
)
data class TrackPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val lat: Double,
    val lon: Double,
    val time: Long,
    val speed: Float,
    val accuracy: Float,
    val bearing: Float,
)

@Entity(tableName = "daily_screen_time")
data class DailyScreenTime(
    @PrimaryKey val date: String,
    val totalMs: Long,
    val unlocks: Int? = null,
)

@Entity(tableName = "app_usage_daily", primaryKeys = ["date", "packageName"])
data class AppUsageDaily(
    val date: String,
    val packageName: String,
    val durationMs: Long,
    val category: String,
)

/** Ночь относится к дате пробуждения. Ночные просыпания намеренно не хранятся. */
@Entity(tableName = "sleep_night")
data class SleepNight(
    @PrimaryKey val date: String,
    val bedtime: Long,
    val wake: Long,
    val preSleepScreenMs: Long,
    val viaAlarm: Boolean,
    val manual: Boolean,
)
