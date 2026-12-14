package com.lifebalance.data.workout

import com.lifebalance.data.db.TrackPoint
import com.lifebalance.data.db.Workout
import com.lifebalance.data.db.WorkoutDao
import com.lifebalance.domain.NormPoint
import com.lifebalance.domain.RoutePoint
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.max

@Singleton
class WorkoutRepository @Inject constructor(private val dao: WorkoutDao) {
    private val thumbs = ConcurrentHashMap<Long, List<NormPoint>>()

    fun observeFinished(): Flow<List<Workout>> = dao.observeFinished()
    fun observeUnfinished(): Flow<Workout?> = dao.observeUnfinished()
    fun observe(id: Long): Flow<Workout?> = dao.observe(id)
    suspend fun hasUnfinished(): Boolean = dao.getUnfinished() != null

    suspend fun points(id: Long): List<RoutePoint> =
        dao.getPoints(id).map { RoutePoint(it.lat, it.lon, it.speed) }

    suspend fun delete(id: Long) {
        thumbs.remove(id)
        dao.delete(id)
    }

    /** Миниатюра: нормализованные координаты 0..1 (без загрузки тайлов). */
    suspend fun thumbnail(id: Long): List<NormPoint> {
        thumbs[id]?.let { return it }
        val n = normalize(points(id), 70)
        thumbs[id] = n
        return n
    }

    companion object {
        fun normalize(points: List<RoutePoint>, maxPoints: Int): List<NormPoint> {
            if (points.size < 2) return emptyList()
            val step = max(1, points.size / maxPoints)
            val sampled = points.filterIndexed { i, _ -> i % step == 0 || i == points.lastIndex }
            val minLat = sampled.minOf { it.lat }
            val maxLat = sampled.maxOf { it.lat }
            val minLon = sampled.minOf { it.lon }
            val maxLon = sampled.maxOf { it.lon }
            val k = cos(Math.toRadians((minLat + maxLat) / 2))
            val w = (maxLon - minLon) * k
            val h = maxLat - minLat
            val s = max(max(w, h), 1e-9)
            val offX = (1.0 - w / s) / 2
            val offY = (1.0 - h / s) / 2
            return sampled.map {
                NormPoint(
                    x = (((it.lon - minLon) * k) / s + offX).toFloat(),
                    y = (((maxLat - it.lat)) / s + offY).toFloat(),
                )
            }
        }
    }
}
