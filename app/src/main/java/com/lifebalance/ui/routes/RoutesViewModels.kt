package com.lifebalance.ui.routes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifebalance.core.Dates
import com.lifebalance.data.db.Workout
import com.lifebalance.data.workout.WorkoutRecorder
import com.lifebalance.data.workout.WorkoutRepository
import com.lifebalance.domain.NormPoint
import com.lifebalance.domain.RecStatus
import com.lifebalance.domain.RoutePoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.temporal.ChronoUnit
import javax.inject.Inject

enum class RouteGroup(val title: String) { TODAY("Сегодня"), YESTERDAY("Вчера"), WEEK("На этой неделе"), EARLIER("Ранее") }

data class RoutesUi(
    val groups: List<Pair<RouteGroup, List<Workout>>> = emptyList(),
    val recording: Boolean = false,
    val loaded: Boolean = false,
)

@HiltViewModel
class RoutesViewModel @Inject constructor(
    private val repo: WorkoutRepository,
    recorder: WorkoutRecorder,
) : ViewModel() {
    val state: StateFlow<RoutesUi> = combine(repo.observeFinished(), repo.observeUnfinished(), recorder.state) { list, unfinished, rec ->
        val today = Dates.today()
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val grouped = list.groupBy { w ->
            val d = Dates.toLocalDate(w.startTime)
            when {
                d == today -> RouteGroup.TODAY
                d == today.minusDays(1) -> RouteGroup.YESTERDAY
                !d.isBefore(monday) -> RouteGroup.WEEK
                else -> RouteGroup.EARLIER
            }
        }
        RoutesUi(
            groups = RouteGroup.entries.mapNotNull { g -> grouped[g]?.let { g to it } },
            recording = rec.status != RecStatus.IDLE || unfinished != null,
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoutesUi())

    suspend fun thumbnail(id: Long): List<NormPoint> = repo.thumbnail(id)
}

@HiltViewModel
class RouteDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: WorkoutRepository,
) : ViewModel() {
    private val id: Long = handle["id"] ?: 0L

    val workout: StateFlow<Workout?> = repo.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _points = MutableStateFlow<List<RoutePoint>>(emptyList())
    val points: StateFlow<List<RoutePoint>> = _points.asStateFlow()

    init {
        viewModelScope.launch { _points.value = repo.points(id) }
    }

    fun delete(done: () -> Unit) {
        viewModelScope.launch {
            repo.delete(id)
            done()
        }
    }
}
