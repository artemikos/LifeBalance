package com.lifebalance.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DailySteps::class,
        HourlySteps::class,
        Workout::class,
        TrackPoint::class,
        DailyScreenTime::class,
        AppUsageDaily::class,
        SleepNight::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun stepsDao(): StepsDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun screenDao(): ScreenDao
    abstract fun sleepDao(): SleepDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sleep_night` (`date` TEXT NOT NULL, `bedtime` INTEGER NOT NULL, " +
                        "`wake` INTEGER NOT NULL, `preSleepScreenMs` INTEGER NOT NULL, `viaAlarm` INTEGER NOT NULL, " +
                        "`manual` INTEGER NOT NULL, PRIMARY KEY(`date`))",
                )
            }
        }
    }
}
