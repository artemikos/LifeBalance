package com.lifebalance.ui.screentime

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifebalance.core.Dates
import com.lifebalance.data.db.AppUsageDaily
import com.lifebalance.data.db.DailyScreenTime
import com.lifebalance.data.usage.AppInfoProvider
import com.lifebalance.data.usage.UsageRepository
import com.lifebalance.ui.permissions.Perms
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

data class UsageItem(val key: String, val title: String, val pkg: String?, val ms: Long, val share: Float)
data class DayTotal(val date: LocalDate, val ms: Long)

data class ScreenUi(
    val granted: Boolean = false,
    val loading: Boolean = false,
    val period: Int = 0,          // 0 день, 1 неделя, 2 месяц
    val groupBy: Int = 0,         // 0 приложения, 1 категории
    val totalMs: Long = 0,
    val vsYesterdayMs: Long? = null,
    val avg7Ms: Long? = null,
    val unlocks: Int? = null,
    val bars: List<DayTotal> = emptyList(),
    val items: List<UsageItem> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ScreenTimeViewModel @Inject constructor(
    private val usage: UsageRepository,
    private val appInfo: AppInfoProvider,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    private val period = MutableStateFlow(0)
    private val groupBy = MutableStateFlow(0)
    private val loading = MutableStateFlow(false)
    private val granted = MutableStateFlow(Perms.usageGranted(ctx))

    fun setPeriod(p: Int) { period.value = p }
    fun setGroup(g: Int) { groupBy.value = g }

    suspend fun icon(pkg: String): ImageBitmap? = withContext(Dispatchers.Default) { appInfo.icon(pkg) }

    fun refresh() {
        granted.value = Perms.usageGranted(ctx)
        if (!granted.value) return
        viewModelScope.launch {
            loading.value = true
            try { usage.refresh(30) } finally { loading.value = false }
        }
    }

    private val days = Dates.ticker().flatMapLatest { d -> usage.observeDays(d.minusDays(29), d) }
    private val apps = combine(period, Dates.ticker()) { p, d -> from(p, d) to d }
        .flatMapLatest { (f, d) -> usage.observeApps(f, d) }

    private fun from(p: Int, d: LocalDate): LocalDate = when (p) { 0 -> d; 1 -> d.minusDays(6); else -> d.minusDays(29) }

    val state: StateFlow<ScreenUi> = combine(days, apps, period, groupBy, combine(loading, granted) { l, g -> l to g }) { dayList, appList, p, g, lg ->
        val today = Dates.today()
        val byDate = dayList.associateBy { it.date }
        val todayRow: DailyScreenTime? = byDate[Dates.key(today)]
        val yesterday = byDate[Dates.key(today.minusDays(1))]
        val last7 = (0..6).mapNotNull { byDate[Dates.key(today.minusDays(it.toLong()))]?.totalMs }
        val barDays = when (p) { 1 -> 7; 2 -> 30; else -> 0 }
        val bars = (barDays - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            DayTotal(d, byDate[Dates.key(d)]?.totalMs ?: 0L)
        }
        val total = when (p) {
            0 -> todayRow?.totalMs ?: 0L
            else -> bars.sumOf { it.ms }
        }
        ScreenUi(
            granted = lg.second, loading = lg.first, period = p, groupBy = g,
            totalMs = total,
            vsYesterdayMs = if (todayRow != null && yesterday != null) todayRow.totalMs - yesterday.totalMs else null,
            avg7Ms = if (last7.isNotEmpty()) last7.sum() / last7.size else null,
            unlocks = if (p == 0) todayRow?.unlocks else null,
            bars = bars,
            items = buildItems(appList, g),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScreenUi(granted = Perms.usageGranted(ctx)))

    private fun buildItems(list: List<AppUsageDaily>, group: Int): List<UsageItem> {
        val total = list.sumOf { it.durationMs }.coerceAtLeast(1L)
        return if (group == 0) {
            list.groupBy { it.packageName }.map { (pkg, rows) ->
                val ms = rows.sumOf { it.durationMs }
                UsageItem(pkg, appInfo.label(pkg) ?: pkg, pkg, ms, ms.toFloat() / total)
            }
        } else {
            list.groupBy { it.category }.map { (cat, rows) ->
                val ms = rows.sumOf { it.durationMs }
                UsageItem(cat, AppInfoProvider.categoryTitle(cat), null, ms, ms.toFloat() / total)
            }
        }.sortedByDescending { it.ms }
    }
}
