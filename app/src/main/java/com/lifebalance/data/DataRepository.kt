package com.lifebalance.data

import androidx.room.withTransaction
import com.lifebalance.BuildConfig
import com.lifebalance.core.Dates
import com.lifebalance.data.db.AppDatabase
import com.lifebalance.data.db.DailySteps
import com.lifebalance.data.db.HourlySteps
import com.lifebalance.data.db.STATUS_FINISHED
import com.lifebalance.data.db.TrackPoint
import com.lifebalance.data.db.Workout
import com.lifebalance.data.prefs.SettingsRepository
import com.lifebalance.domain.WorkoutType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

@Singleton
class DataRepository @Inject constructor(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
) {
    suspend fun clearAll() = withContext(Dispatchers.IO) {
        db.clearAllTables()
        settings.clear()
    }

    private class Sim(val type: WorkoutType, val targetM: Double, val baseSpeed: Double, val hoursAgo: Int)

    /**
     * Тестовые данные: только debug-сборка и только по нажатию кнопки.
     * 30 дней шагов + 5 случайных маршрутов в радиусе 2 км от (centerLat, centerLon).
     */
    suspend fun seedDebug(centerLat: Double, centerLon: Double) = withContext(Dispatchers.IO) {
        if (!BuildConfig.DEBUG) return@withContext
        val rnd = Random(System.nanoTime())
        val today = Dates.today()

        val steps = ArrayList<DailySteps>()
        val hourly = ArrayList<HourlySteps>()
        for (i in 1..30) {
            val d = Dates.key(today.minusDays(i.toLong()))
            val total = rnd.nextInt(3_000, 14_000)
            steps += DailySteps(d, total, 10_000, 0, total.toLong())
            var left = total
            for (h in 8..21) {
                val part = if (h == 21) left else (total / 14 * rnd.nextDouble(0.3, 1.7)).toInt().coerceAtMost(left)
                left -= part
                hourly += HourlySteps(d, h, part)
            }
        }

        val sims = listOf(
            Sim(WorkoutType.WALK, 1800.0, 1.4, 3),
            Sim(WorkoutType.RUN, 2600.0, 2.9, 22),
            Sim(WorkoutType.BIKE, 3800.0, 5.5, 30),
            Sim(WorkoutType.WALK, 2200.0, 1.3, 54),
            Sim(WorkoutType.SCOOTER, 3000.0, 4.2, 80),
        )
        val mPerDegLat = 111_320.0
        val mPerDegLon = 111_320.0 * cos(Math.toRadians(centerLat))
        val now = System.currentTimeMillis()
        val dt = 4.0 // секунд между точками

        db.withTransaction {
            db.stepsDao().upsertAll(steps)
            db.stepsDao().upsertHourlyAll(hourly)

            for (sim in sims) {
                val step = sim.baseSpeed * dt
                val path = randomPath(rnd, sim.targetM, step)
                val start = now - sim.hoursAgo * 3_600_000L - rnd.nextLong(0, 1_800_000)

                var distance = 0.0
                for (j in 1 until path.size) {
                    distance += hypot(path[j].first - path[j - 1].first, path[j].second - path[j - 1].second)
                }
                val speeds = path.indices.map { j ->
                    (sim.baseSpeed * (1.0 + 0.15 * sin(j / 9.0) + rnd.nextDouble(-0.05, 0.05))).coerceAtLeast(0.3)
                }
                val movingMs = ((path.size - 1) * dt * 1000).toLong()
                val workoutId = db.workoutDao().insert(
                    Workout(
                        type = sim.type.name,
                        startTime = start,
                        endTime = start + movingMs,
                        distance = distance,
                        movingTime = movingMs,
                        avgSpeed = distance / (movingMs / 1000.0),
                        maxSpeed = speeds.max(),
                        steps = if (sim.type == WorkoutType.WALK || sim.type == WorkoutType.RUN) (distance / 0.75).toInt() else 0,
                        status = STATUS_FINISHED,
                    ),
                )
                val points = path.mapIndexed { j, (x, y) ->
                    val next = path.getOrElse(j + 1) { path[j] }
                    val prev = path.getOrElse(j - 1) { path[j] }
                    val brg = (Math.toDegrees(atan2(next.first - prev.first, next.second - prev.second)) + 360.0) % 360.0
                    TrackPoint(
                        workoutId = workoutId,
                        lat = centerLat + y / mPerDegLat,
                        lon = centerLon + x / mPerDegLon,
                        time = start + (j * dt * 1000).toLong(),
                        speed = speeds[j].toFloat(),
                        accuracy = rnd.nextDouble(4.0, 12.0).toFloat(),
                        bearing = brg.toFloat(),
                    )
                }
                db.workoutDao().insertPoints(points)
            }
        }
    }

    /**
     * Случайное блуждание с плавными поворотами в метрах относительно центра (x — восток, y — север).
     * Старт в радиусе 1 км, весь путь внутри 2 км, конец далеко от начала (не кольцо).
     */
    private fun randomPath(rnd: Random, targetM: Double, stepM: Double): List<Pair<Double, Double>> {
        var best: List<Pair<Double, Double>> = emptyList()
        repeat(60) {
            val a = rnd.nextDouble(0.0, 2 * PI)
            val r0 = rnd.nextDouble(0.0, 1000.0)
            var x = r0 * cos(a)
            var y = r0 * sin(a)
            val sx = x
            val sy = y
            var heading = rnd.nextDouble(0.0, 2 * PI)
            var turn = 0.0
            val path = arrayListOf(x to y)
            var len = 0.0
            var guard = 0
            while (len < targetM && guard++ < 20_000) {
                turn = turn * 0.92 + rnd.nextDouble(-0.04, 0.04)
                heading += turn
                // мягко возвращаемся к центру у границы
                if (hypot(x, y) > 1500.0) {
                    val back = atan2(-y, -x)
                    val diff = atan2(sin(back - heading), cos(back - heading))
                    heading += diff * 0.15
                }
                val nx = x + stepM * cos(heading)
                val ny = y + stepM * sin(heading)
                if (hypot(nx, ny) > 1990.0) {
                    heading = atan2(-y, -x) + rnd.nextDouble(-0.3, 0.3)
                    continue
                }
                x = nx; y = ny
                path += x to y
                len += stepM
            }
            if (path.size > best.size || best.isEmpty()) best = path
            val end = path.last()
            if (len >= targetM && hypot(end.first - sx, end.second - sy) >= targetM * 0.4) return path
        }
        return best
    }
}