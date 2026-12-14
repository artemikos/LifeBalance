package com.lifebalance.data.steps

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.lifebalance.core.Dates
import com.lifebalance.data.db.DailySteps
import com.lifebalance.data.db.HourlySteps
import com.lifebalance.data.db.StepsDao
import com.lifebalance.data.prefs.SettingsRepository
import com.lifebalance.di.AppScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.max

/**
 * TYPE_STEP_COUNTER считает шаги с момента загрузки устройства.
 * Для каждого дня храним baseline (значение счётчика на начало суток) и lastCounter:
 *   steps = counter - baseline.
 * Перезагрузка определяется по counter < lastCounter.
 */
@Singleton
class StepRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val sm: SensorManager,
    private val dao: StepsDao,
    settings: SettingsRepository,
    @AppScope private val scope: CoroutineScope,
) {
    private val sensor: Sensor? = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    val hasSensor: Boolean get() = sensor != null

    private val mutex = Mutex()
    @Volatile private var goal = 10_000
    private var listeners = 0
    private var registered = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val v = event.values[0].toLong()
            scope.launch { onCounter(v) }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    init {
        scope.launch {
            settings.settings.map { it.goal }.distinctUntilChanged().collect { g ->
                goal = g
                dao.updateGoal(Dates.todayKey(), g)
            }
        }
    }

    fun hasPermission(): Boolean = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    // ---- слушатель при открытом приложении / во время тренировки ----

    @Synchronized
    fun startListening() {
        listeners++
        register()
    }

    @Synchronized
    fun stopListening() {
        if (listeners > 0) listeners--
        if (listeners == 0 && registered) {
            sm.unregisterListener(listener)
            registered = false
        }
    }

    /** Вызывать после выдачи разрешения. */
    @Synchronized
    fun refreshRegistration() {
        if (listeners > 0) register()
    }

    private fun register() {
        val s = sensor ?: return
        if (registered || !hasPermission()) return
        registered = sm.registerListener(listener, s, SensorManager.SENSOR_DELAY_UI)
    }

    // ---- снимок для WorkManager ----

    suspend fun snapshot(): Boolean {
        val s = sensor ?: return false
        if (!hasPermission()) return false
        val value = withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine<Long> { cont ->
                val l = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        sm.unregisterListener(this)
                        if (cont.isActive) cont.resume(event.values[0].toLong())
                    }
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL)
                cont.invokeOnCancellation { sm.unregisterListener(l) }
            }
        } ?: return false
        onCounter(value)
        return true
    }

    // ---- накопление ----

    suspend fun onCounter(counter: Long) = mutex.withLock {
        val today = LocalDate.now(Dates.zone)
        val key = Dates.key(today)
        val hour = Dates.hourOfNow()
        val row = dao.getDay(key)

        if (row == null) {
            val prev = dao.getLastBefore(key)
            val yesterday = Dates.key(today.minusDays(1))
            val baseline = when {
                prev == null -> counter                                   // первый запуск: день с нуля
                prev.date == yesterday && counter >= prev.lastCounter -> prev.lastCounter
                prev.date == yesterday -> 0L                              // перезагрузка ночью
                else -> counter                                           // долгий перерыв
            }
            val steps = (counter - baseline).toInt().coerceAtLeast(0)
            dao.upsert(DailySteps(key, steps, goal, baseline, counter))
            if (steps > 0) addHour(key, hour, steps)
            return@withLock
        }
        if (counter == row.lastCounter) return@withLock

        val updated: DailySteps
        val delta: Int
        if (counter < row.lastCounter) {
            // перезагрузка: счётчик начался заново
            val steps = row.steps + counter.toInt()
            updated = row.copy(steps = steps, baseline = counter - steps, lastCounter = counter)
            delta = counter.toInt()
        } else {
            val steps = max((counter - row.baseline).toInt(), row.steps)
            updated = row.copy(steps = steps, lastCounter = counter)
            delta = steps - row.steps
        }
        dao.upsert(updated)
        if (delta > 0) addHour(key, hour, delta)
    }

    private suspend fun addHour(date: String, hour: Int, delta: Int) {
        val cur = dao.getHourly(date, hour)?.steps ?: 0
        dao.upsertHourly(HourlySteps(date, hour, cur + delta))
    }

    // ---- чтение ----

    suspend fun todaySteps(): Int = dao.getDay(Dates.todayKey())?.steps ?: 0

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeToday(): Flow<DailySteps?> = Dates.ticker().flatMapLatest { dao.observeDay(Dates.key(it)) }

    fun observeRange(from: LocalDate, to: LocalDate): Flow<List<DailySteps>> =
        dao.observeRange(Dates.key(from), Dates.key(to))

    fun observeAll(): Flow<List<DailySteps>> = dao.observeAll()

    fun observeDay(date: String): Flow<DailySteps?> = dao.observeDay(date)

    fun observeHourly(date: String): Flow<List<HourlySteps>> = dao.observeHourly(date)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTodayHourly(): Flow<List<HourlySteps>> =
        Dates.ticker().flatMapLatest { dao.observeHourly(Dates.key(it)) }
}
