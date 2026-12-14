package com.lifebalance.data.workout

import android.location.Location
import android.os.SystemClock
import com.lifebalance.data.db.STATUS_ACTIVE
import com.lifebalance.data.db.STATUS_FINISHED
import com.lifebalance.data.db.STATUS_PAUSED
import com.lifebalance.data.db.TrackPoint
import com.lifebalance.data.db.Workout
import com.lifebalance.data.db.WorkoutDao
import com.lifebalance.data.steps.StepRepository
import com.lifebalance.di.AppScope
import com.lifebalance.domain.LiveLocation
import com.lifebalance.domain.RecStatus
import com.lifebalance.domain.RecordingState
import com.lifebalance.domain.RoutePoint
import com.lifebalance.domain.WorkoutType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/**
 * Состояние и логика записи тренировки. Сервис ([TrackingService]) только поставляет
 * локации и держит foreground. Точки пишутся в Room сразу; незавершённая запись
 * (status != FINISHED) восстанавливается через [restore].
 * movingTime — время активной записи (без пауз).
 */
@Singleton
class WorkoutRecorder @Inject constructor(
    private val dao: WorkoutDao,
    private val steps: StepRepository,
    @AppScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val gps = GpsFilter()
    private var workout: Workout? = null
    private var ticker: Job? = null
    private var lastAcceptedAt = 0L

    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val _points = MutableStateFlow<List<RoutePoint>>(emptyList())
    val points: StateFlow<List<RoutePoint>> = _points.asStateFlow()

    private val _location = MutableStateFlow<LiveLocation?>(null)
    val location: StateFlow<LiveLocation?> = _location.asStateFlow()

    /** id завершённой тренировки или null (удалена / слишком короткая). */
    private val _finished = MutableSharedFlow<Long?>(extraBufferCapacity = 4)
    val finished: SharedFlow<Long?> = _finished.asSharedFlow()

    suspend fun start(type: WorkoutType) {
        mutex.withLock {
            if (workout != null) return
            val w = Workout(
                type = type.name,
                startTime = System.currentTimeMillis(),
                stepsAtStart = steps.todaySteps(),
                status = STATUS_ACTIVE,
            )
            val id = dao.insert(w)
            workout = w.copy(id = id)
            gps.reset()
            _points.value = emptyList()
            _state.value = RecordingState(workoutId = id, type = type, status = RecStatus.ACTIVE)
            startTicker()
        }
    }

    suspend fun restore(): Boolean = mutex.withLock {
        if (workout != null) return@withLock true
        val w = dao.getUnfinished() ?: return@withLock false
        workout = w
        _points.value = dao.getPoints(w.id).map { RoutePoint(it.lat, it.lon, it.speed) }
        gps.reset()
        _state.value = RecordingState(
            workoutId = w.id,
            type = WorkoutType.from(w.type),
            status = if (w.status == STATUS_PAUSED) RecStatus.PAUSED else RecStatus.ACTIVE,
            movingTimeMs = w.movingTime,
            distanceM = w.distance,
            avgSpeedMps = w.avgSpeed,
            maxSpeedMps = w.maxSpeed,
            steps = max(0, steps.todaySteps() - w.stepsAtStart),
        )
        startTicker()
        true
    }

    suspend fun pause() {
        mutex.withLock {
            val st = _state.value
            if (st.status != RecStatus.ACTIVE) return
            _state.value = st.copy(status = RecStatus.PAUSED, speedMps = 0.0)
            persist(STATUS_PAUSED)
        }
    }

    suspend fun resume() {
        mutex.withLock {
            val st = _state.value
            if (st.status != RecStatus.PAUSED) return
            gps.reset() // дистанция за время паузы не считается
            _state.value = st.copy(status = RecStatus.ACTIVE)
            persist(STATUS_ACTIVE)
        }
    }

    suspend fun finish(): Long? = mutex.withLock {
        val w = workout ?: return@withLock null
        ticker?.cancel()
        val st = _state.value
        val id: Long?
        if (dao.countPoints(w.id) < 2) {
            dao.delete(w.id)
            id = null
        } else {
            val avg = if (st.movingTimeMs > 0) st.distanceM / (st.movingTimeMs / 1000.0) else 0.0
            dao.update(
                w.copy(
                    endTime = System.currentTimeMillis(),
                    distance = st.distanceM,
                    movingTime = st.movingTimeMs,
                    avgSpeed = avg,
                    maxSpeed = st.maxSpeedMps,
                    steps = max(0, steps.todaySteps() - w.stepsAtStart),
                    status = STATUS_FINISHED,
                ),
            )
            id = w.id
        }
        clear()
        _finished.tryEmit(id)
        id
    }

    suspend fun discard() {
        mutex.withLock {
            val w = workout ?: return
            ticker?.cancel()
            dao.delete(w.id)
            clear()
            _finished.tryEmit(null)
        }
    }

    fun onLocation(loc: Location) {
        scope.launch { mutex.withLock { handle(loc) } }
    }

    private suspend fun handle(loc: Location) {
        val prevBearing = _location.value?.bearing
        val bearing = if (loc.hasBearing() && loc.speed > 0.8f) loc.bearing else prevBearing
        _location.value = LiveLocation(loc.latitude, loc.longitude, bearing, loc.accuracy)

        val w = workout ?: return
        val st = _state.value
        if (st.status != RecStatus.ACTIVE) return

        val r = gps.accept(loc, st.type)
        if (r !is GpsFilter.Result.Accepted) return

        dao.insertPoint(
            TrackPoint(
                workoutId = w.id,
                lat = loc.latitude,
                lon = loc.longitude,
                time = loc.time,
                speed = r.speed.toFloat(),
                accuracy = loc.accuracy,
                bearing = r.bearing,
            ),
        )
        lastAcceptedAt = SystemClock.elapsedRealtime()
        _location.value = LiveLocation(loc.latitude, loc.longitude, r.bearing, loc.accuracy)
        _points.value = _points.value + RoutePoint(loc.latitude, loc.longitude, r.speed.toFloat())

        val dist = st.distanceM + r.distance
        val maxSpeed = if (r.speed <= st.type.maxSpeedMps * 1.5) max(st.maxSpeedMps, r.speed) else st.maxSpeedMps
        val avg = if (st.movingTimeMs > 0) dist / (st.movingTimeMs / 1000.0) else 0.0
        _state.value = st.copy(distanceM = dist, speedMps = r.speed, avgSpeedMps = avg, maxSpeedMps = maxSpeed)
        persist(null)
    }

    private fun startTicker() {
        ticker?.cancel()
        var last = SystemClock.elapsedRealtime()
        ticker = scope.launch {
            var n = 0
            while (isActive) {
                delay(1000)
                val now = SystemClock.elapsedRealtime()
                val dt = now - last
                last = now
                mutex.withLock {
                    val st = _state.value
                    if (st.status == RecStatus.ACTIVE && workout != null) {
                        val t = st.movingTimeMs + dt
                        val avg = if (t > 0) st.distanceM / (t / 1000.0) else 0.0
                        val speed = if (now - lastAcceptedAt > 5000) 0.0 else st.speedMps
                        val stepsNow = max(0, steps.todaySteps() - (workout?.stepsAtStart ?: 0))
                        _state.value = st.copy(movingTimeMs = t, avgSpeedMps = avg, speedMps = speed, steps = stepsNow)
                        n++
                        if (n % 5 == 0) persist(null)
                    }
                }
            }
        }
    }

    private suspend fun persist(status: String?) {
        val w = workout ?: return
        val st = _state.value
        val updated = w.copy(
            status = status ?: w.status,
            distance = st.distanceM,
            movingTime = st.movingTimeMs,
            avgSpeed = st.avgSpeedMps,
            maxSpeed = st.maxSpeedMps,
        )
        workout = updated
        dao.update(updated)
    }

    private fun clear() {
        workout = null
        ticker = null
        _state.value = RecordingState()
        _points.value = emptyList()
    }
}
