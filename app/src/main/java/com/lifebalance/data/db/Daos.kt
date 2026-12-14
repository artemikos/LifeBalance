package com.lifebalance.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface StepsDao {
    @Query("SELECT * FROM daily_steps WHERE date = :date")
    fun observeDay(date: String): Flow<DailySteps?>

    @Query("SELECT * FROM daily_steps WHERE date = :date")
    suspend fun getDay(date: String): DailySteps?

    @Query("SELECT * FROM daily_steps WHERE date < :date ORDER BY date DESC LIMIT 1")
    suspend fun getLastBefore(date: String): DailySteps?

    @Upsert
    suspend fun upsert(row: DailySteps)

    @Upsert
    suspend fun upsertAll(rows: List<DailySteps>)

    @Query("SELECT * FROM daily_steps WHERE date BETWEEN :from AND :to ORDER BY date")
    fun observeRange(from: String, to: String): Flow<List<DailySteps>>

    @Query("SELECT * FROM daily_steps ORDER BY date DESC")
    fun observeAll(): Flow<List<DailySteps>>

    @Query("UPDATE daily_steps SET goal = :goal WHERE date = :date")
    suspend fun updateGoal(date: String, goal: Int)

    @Query("SELECT * FROM hourly_steps WHERE date = :date ORDER BY hour")
    fun observeHourly(date: String): Flow<List<HourlySteps>>

    @Query("SELECT * FROM hourly_steps WHERE date = :date AND hour = :hour")
    suspend fun getHourly(date: String, hour: Int): HourlySteps?

    @Upsert
    suspend fun upsertHourly(row: HourlySteps)

    @Upsert
    suspend fun upsertHourlyAll(rows: List<HourlySteps>)
}

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insert(w: Workout): Long

    @Update
    suspend fun update(w: Workout)

    @Query("SELECT * FROM workouts WHERE id = :id")
    fun observe(id: Long): Flow<Workout?>

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun get(id: Long): Workout?

    @Query("SELECT * FROM workouts WHERE status = 'FINISHED' ORDER BY startTime DESC")
    fun observeFinished(): Flow<List<Workout>>

    @Query("SELECT * FROM workouts WHERE status != 'FINISHED' ORDER BY startTime DESC LIMIT 1")
    suspend fun getUnfinished(): Workout?

    @Query("SELECT * FROM workouts WHERE status != 'FINISHED' ORDER BY startTime DESC LIMIT 1")
    fun observeUnfinished(): Flow<Workout?>

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertPoint(p: TrackPoint)

    @Insert
    suspend fun insertPoints(list: List<TrackPoint>)

    @Query("SELECT * FROM track_points WHERE workoutId = :id ORDER BY time, id")
    suspend fun getPoints(id: Long): List<TrackPoint>

    @Query("SELECT COUNT(*) FROM track_points WHERE workoutId = :id")
    suspend fun countPoints(id: Long): Int
}

@Dao
abstract class ScreenDao {
    @Upsert
    abstract suspend fun upsertDay(d: DailyScreenTime)

    @Query("DELETE FROM app_usage_daily WHERE date = :date")
    abstract suspend fun deleteApps(date: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertApps(list: List<AppUsageDaily>)

    @Transaction
    open suspend fun replaceDay(day: DailyScreenTime, apps: List<AppUsageDaily>) {
        upsertDay(day)
        deleteApps(day.date)
        insertApps(apps)
    }

    @Query("SELECT * FROM daily_screen_time WHERE date BETWEEN :from AND :to ORDER BY date")
    abstract fun observeDays(from: String, to: String): Flow<List<DailyScreenTime>>

    @Query("SELECT * FROM app_usage_daily WHERE date BETWEEN :from AND :to")
    abstract fun observeApps(from: String, to: String): Flow<List<AppUsageDaily>>

    @Query("SELECT date FROM daily_screen_time WHERE date BETWEEN :from AND :to")
    abstract suspend fun cachedDates(from: String, to: String): List<String>
}

@Dao
interface SleepDao {
    @Upsert
    suspend fun upsert(n: SleepNight)

    @Query("SELECT * FROM sleep_night WHERE date = :date")
    suspend fun get(date: String): SleepNight?

    @Query("SELECT * FROM sleep_night WHERE date BETWEEN :from AND :to ORDER BY date DESC")
    fun observeRange(from: String, to: String): Flow<List<SleepNight>>
}
