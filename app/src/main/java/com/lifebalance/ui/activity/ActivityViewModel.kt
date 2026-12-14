package com.lifebalance.ui.activity

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifebalance.core.Dates
import com.lifebalance.data.db.DailySteps
import com.lifebalance.data.prefs.SettingsRepository
import com.lifebalance.data.prefs.UserSettings
import com.lifebalance.data.steps.StepRepository
import com.lifebalance.domain.DayBar
import com.lifebalance.domain.StepEstimates
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class ActivityUi(
    val period: Int = 0,
    val today: Int = 0,
    val goal: Int = 10_000,
    val settings: UserSettings = UserSettings(),
    val hourly: List<Float> = List(24) { 0f },
    val week: List<DayBar> = emptyList(),
    val month: List<DayBar> = emptyList(),
    val history: List<DayBar> = emptyList(),
    val hasSensor: Boolean = true,
    val activityGranted: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ActivityViewModel @Inject constructor(
    private val steps: StepRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val period = MutableStateFlow(0)
    fun setPeriod(p: Int) { period.value = p }

    val state: StateFlow<ActivityUi> = combine(
        period, settings.settings, steps.observeAll(), steps.observeTodayHourly(), Dates.ticker(),
    ) { p, s, all, hourly, date ->
        val byDate = all.associateBy { it.date }
        fun bars(n: Int) = (n - 1 downTo 0).map { back ->
            val d = date.minusDays(back.toLong())
            val r = byDate[Dates.key(d)]
            DayBar(d, r?.steps ?: 0, r?.goal ?: s.goal)
        }
        val h = FloatArray(24)
        hourly.forEach { h[it.hour.coerceIn(0, 23)] = it.steps.toFloat() }
        ActivityUi(
            period = p, today = byDate[Dates.key(date)]?.steps ?: 0, goal = s.goal, settings = s,
            hourly = h.toList(), week = bars(7), month = bars(30),
            history = all.map { DayBar(Dates.parse(it.date), it.steps, it.goal) },
            hasSensor = steps.hasSensor, activityGranted = steps.hasPermission(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityUi())
}

data class DayUi(
    val date: LocalDate = Dates.today(),
    val steps: Int = 0,
    val goal: Int = 10_000,
    val distanceM: Double = 0.0,
    val kcal: Int = 0,
    val hourly: List<Float> = List(24) { 0f },
)

@HiltViewModel
class DayDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    steps: StepRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val dateKey: String = handle["date"] ?: Dates.todayKey()

    val state: StateFlow<DayUi> = combine(
        steps.observeDay(dateKey), steps.observeHourly(dateKey), settings.settings,
    ) { row: DailySteps?, hourly, s ->
        val h = FloatArray(24)
        hourly.forEach { h[it.hour.coerceIn(0, 23)] = it.steps.toFloat() }
        val st = row?.steps ?: 0
        DayUi(
            date = Dates.parse(dateKey), steps = st, goal = row?.goal ?: s.goal,
            distanceM = StepEstimates.distanceM(st, s.heightCm),
            kcal = StepEstimates.kcal(st, s.heightCm, s.weightKg), hourly = h.toList(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DayUi(date = Dates.parse(dateKey)))
}

@HiltViewModel
class GoalViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    val goal: StateFlow<Int> = settings.settings.map { it.goal }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 10_000)

    fun save(goal: Int, done: () -> Unit) {
        viewModelScope.launch {
            settings.setGoal(goal)
            done()
        }
    }
}
