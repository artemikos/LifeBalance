package com.lifebalance.ui.workout

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifebalance.data.workout.LocationSource
import com.lifebalance.data.workout.TrackingService
import com.lifebalance.data.workout.WorkoutRecorder
import com.lifebalance.data.workout.WorkoutRepository
import com.lifebalance.domain.RecStatus
import com.lifebalance.domain.WorkoutType
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PrepareViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val locations: LocationSource,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    val type: WorkoutType = WorkoutType.from(handle["type"])
    fun updates() = locations.updates()
    fun start() = TrackingService.start(ctx, type)
}

@HiltViewModel
class RecordViewModel @Inject constructor(
    private val recorder: WorkoutRecorder,
    private val workouts: WorkoutRepository,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    val state = recorder.state
    val points = recorder.points
    val location = recorder.location
    val finished = recorder.finished

    /** После убийства процесса запись лежит в Room: поднимаем сервис, пока приложение на экране. */
    fun ensureRunning() {
        viewModelScope.launch {
            if (recorder.state.value.status == RecStatus.IDLE && workouts.hasUnfinished()) TrackingService.restore(ctx)
        }
    }

    suspend fun hasUnfinished() = workouts.hasUnfinished()

    fun pause() = TrackingService.command(ctx, TrackingService.ACTION_PAUSE)
    fun resume() = TrackingService.command(ctx, TrackingService.ACTION_RESUME)
    fun finish() = TrackingService.command(ctx, TrackingService.ACTION_STOP)
    fun discard() = TrackingService.command(ctx, TrackingService.ACTION_DISCARD)
}
