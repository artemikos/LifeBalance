package com.lifebalance.di

import android.content.Context
import android.hardware.SensorManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.lifebalance.data.db.AppDatabase
import com.lifebalance.data.db.ScreenDao
import com.lifebalance.data.db.SleepDao
import com.lifebalance.data.db.StepsDao
import com.lifebalance.data.db.WorkoutDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun database(@ApplicationContext c: Context): AppDatabase =
        Room.databaseBuilder(c, AppDatabase::class.java, "lifebalance.db")
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()

    @Provides fun stepsDao(db: AppDatabase): StepsDao = db.stepsDao()
    @Provides fun workoutDao(db: AppDatabase): WorkoutDao = db.workoutDao()
    @Provides fun screenDao(db: AppDatabase): ScreenDao = db.screenDao()
    @Provides fun sleepDao(db: AppDatabase): SleepDao = db.sleepDao()

    @Provides @Singleton
    fun dataStore(@ApplicationContext c: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { c.preferencesDataStoreFile("settings") }

    @Provides @Singleton
    fun fusedClient(@ApplicationContext c: Context): FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(c)

    @Provides @Singleton
    fun sensorManager(@ApplicationContext c: Context): SensorManager =
        c.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    @Provides @Singleton @AppScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
