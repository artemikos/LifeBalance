package com.lifebalance.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifebalance.core.Dates
import com.lifebalance.core.Fmt
import com.lifebalance.data.db.DailyScreenTime
import com.lifebalance.data.db.DailySteps
import com.lifebalance.data.db.Workout
import com.lifebalance.data.prefs.SettingsRepository
import com.lifebalance.data.prefs.UserSettings
import com.lifebalance.data.steps.StepRepository
import com.lifebalance.data.usage.UsageRepository
import com.lifebalance.data.workout.WorkoutRecorder
import com.lifebalance.data.workout.WorkoutRepository
import com.lifebalance.domain.DayBar
import com.lifebalance.domain.RecInput
import com.lifebalance.domain.RecStatus
import com.lifebalance.domain.Recommendation
import com.lifebalance.domain.RecommendationEngine
import com.lifebalance.domain.StepEstimates
import com.lifebalance.ui.permissions.Perms
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class HomeUi(
    val dateLabel: String = Fmt.dateLong(Dates.today()),
    val steps: Int = 0,
    val goal: Int = 10_000,
    val progress: Float = 0f,
    val week: List<DayBar> = emptyList(),
    val weekAverage: Int = 0,
    val distanceM: Double = 0.0,
    val screenTodayMs: Long? = null,
    val hasSensor: Boolean = true,
    val activityGranted: Boolean = true,
    val usageGranted: Boolean = false,
    val recommendation: Recommendation = Recommendation("", "", "", com.lifebalance.domain.RecAction.OPEN_ACTIVITY),
)

private data class Core(val settings: UserSettings, val today: DailySteps?, val week: List<DailySteps>, val date: LocalDate)
private data class Extra(
    val screen: List<DailyScreenTime>, val workouts: List<Workout>, val unfinished: Workout?,
    val activity: Boolean, val usage: Boolean, val recording: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val steps: StepRepository,
    settings: SettingsRepository,
    private val usage: UsageRepository,
    workouts: WorkoutRepository,
    recorder: WorkoutRecorder,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    private val tick = MutableStateFlow(0)

    private val core = combine(
        settings.settings, steps.observeToday(),
        Dates.ticker().flatMapLatest { d -> steps.observeRange(d.minusDays(6), d) },
        Dates.ticker(),
    ) { s, t, w, d -> Core(s, t, w, d) }

    private val extra = combine(
        Dates.ticker().flatMapLatest { d -> usage.observeDays(d.minusDays(6), d) },
        workouts.observeFinished(), workouts.observeUnfinished(), tick, recorder.state,
    ) { screen, done, unfinished, _, rec ->
        val p = Perms.read(ctx)
        Extra(screen, done, unfinished, p.activity, p.usage, rec.status != RecStatus.IDLE)
    }

    val state: StateFlow<HomeUi> = combine(core, extra) { c, e ->
        val goal = c.settings.goal
        val stepsToday = c.today?.steps ?: 0
        val byDate = c.week.associateBy { it.date }
        val week = (6 downTo 0).map { back ->
            val d = c.date.minusDays(back.toLong())
            val row = byDate[Dates.key(d)]
            DayBar(d, row?.steps ?: 0, row?.goal ?: goal)
        }
        val todayKey = Dates.key(c.date)
        val screenToday = e.screen.firstOrNull { it.date == todayKey }?.totalMs
        val prevDays = e.screen.filter { it.date != todayKey }
        val avg = if (prevDays.isNotEmpty()) prevDays.sumOf { it.totalMs } / prevDays.size else null
        val lastWorkout = e.workouts.firstOrNull()?.startTime
        val daysSince = lastWorkout?.let { ChronoUnit.DAYS.between(Dates.toLocalDate(it), c.date).toInt() }
        val rec = RecommendationEngine.build(
            RecInput(
                steps = stepsToday, goal = goal, hour = Dates.hourOfNow(),
                activityGranted = e.activity, hasSensor = steps.hasSensor, usageGranted = e.usage,
                screenTodayMs = screenToday, screenAvgMs = avg, daysSinceLastWorkout = daysSince,
                recordingNow = e.recording || e.unfinished != null,
            ),
        )
        HomeUi(
            dateLabel = Fmt.dateLong(c.date),
            steps = stepsToday, goal = goal,
            progress = if (goal > 0) stepsToday.toFloat() / goal else 0f,
            week = week, weekAverage = week.sumOf { it.steps } / 7,
            distanceM = StepEstimates.distanceM(stepsToday, c.settings.heightCm),
            screenTodayMs = screenToday,
            hasSensor = steps.hasSensor, activityGranted = e.activity, usageGranted = e.usage,
            recommendation = rec,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUi())

    fun onResume() {
        tick.value++
        steps.refreshRegistration()
        viewModelScope.launch {
            steps.snapshot()
            if (usage.hasAccess()) usage.refresh(8)
        }
    }
}
