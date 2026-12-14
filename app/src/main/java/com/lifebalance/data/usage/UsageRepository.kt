package com.lifebalance.data.usage

import android.annotation.SuppressLint
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.lifebalance.core.Dates
import com.lifebalance.data.db.AppUsageDaily
import com.lifebalance.data.db.DailyScreenTime
import com.lifebalance.data.db.ScreenDao
import com.lifebalance.ui.permissions.Perms
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

/**
 * Экранное время считается по событиям queryEvents:
 * ACTIVITY_RESUMED / ACTIVITY_PAUSED (+ выключение экрана закрывает открытые сессии).
 * Сессии на стыке суток обрезаются границами дня: запрашиваем события с запасом назад.
 */
@Singleton
class UsageRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val dao: ScreenDao,
    private val apps: AppInfoProvider,
) {
    private val usm get() = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    fun hasAccess(): Boolean = Perms.usageGranted(ctx)

    fun observeDays(from: LocalDate, to: LocalDate): Flow<List<DailyScreenTime>> =
        dao.observeDays(Dates.key(from), Dates.key(to))

    fun observeApps(from: LocalDate, to: LocalDate): Flow<List<AppUsageDaily>> =
        dao.observeApps(Dates.key(from), Dates.key(to))

    /** Пересчитывает сегодня и вчера, а недостающие прошлые дни (до [days]) считает один раз и кэширует. */
    suspend fun refresh(days: Int = 30) = withContext(Dispatchers.Default) {
        if (!hasAccess()) return@withContext
        val today = Dates.today()
        val from = today.minusDays((days - 1).toLong())
        val cached = dao.cachedDates(Dates.key(from), Dates.key(today)).toSet()
        var d = from
        while (!d.isAfter(today)) {
            val recent = d.isAfter(today.minusDays(2))
            if (recent || Dates.key(d) !in cached) {
                val (day, list) = computeDay(d)
                dao.replaceDay(day, list)
            }
            d = d.plusDays(1)
        }
    }

    @SuppressLint("InlinedApi")
    private fun computeDay(date: LocalDate): Pair<DailyScreenTime, List<AppUsageDaily>> {
        val start = Dates.startOfDayMs(date)
        val now = System.currentTimeMillis()
        val end = min(Dates.startOfDayMs(date.plusDays(1)), now)
        val key = Dates.key(date)
        if (end <= start) return DailyScreenTime(key, 0, null) to emptyList()

        val excluded = HashSet<String>().apply {
            add(ctx.packageName)
            addAll(apps.launchers)
            add("com.android.systemui")
            add("android")
        }

        val events = usm.queryEvents(start - LOOKBACK_MS, end)
        val ev = UsageEvents.Event()
        val openClasses = HashMap<String, MutableSet<String>>()
        val startedAt = HashMap<String, Long>()
        val seen = HashSet<String>()
        val totals = HashMap<String, Long>()
        var unlocks = 0

        fun close(pkg: String, t: Long, fallbackStart: Long?) {
            val s = startedAt.remove(pkg) ?: fallbackStart ?: return
            val a = max(s, start)
            val b = min(t, end)
            if (b > a) totals[pkg] = (totals[pkg] ?: 0L) + (b - a)
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val t = ev.timeStamp
            val pkg = ev.packageName ?: continue
            when (ev.eventType) {
                RESUMED -> {
                    openClasses.getOrPut(pkg) { mutableSetOf() }.add(ev.className ?: "")
                    if (!startedAt.containsKey(pkg)) startedAt[pkg] = t
                    seen += pkg
                }
                PAUSED -> {
                    val set = openClasses[pkg]
                    set?.remove(ev.className ?: "")
                    if (set.isNullOrEmpty()) {
                        // PAUSED без RESUMED в окне: сессия началась до запаса — считаем с начала окна
                        close(pkg, t, if (pkg !in seen) start - LOOKBACK_MS else null)
                    }
                    seen += pkg
                }
                SCREEN_OFF -> {
                    for (p in startedAt.keys.toList()) close(p, t, null)
                    openClasses.clear()
                }
                KEYGUARD_HIDDEN -> if (t in start until end) unlocks++
            }
        }
        for (p in startedAt.keys.toList()) close(p, end, null)

        val list = totals.entries
            .filter { it.key !in excluded && it.value >= 1_000 }
            .mapNotNull { (pkg, ms) ->
                apps.label(pkg) ?: return@mapNotNull null
                AppUsageDaily(key, pkg, ms, apps.category(pkg))
            }
        val total = list.sumOf { it.durationMs }
        return DailyScreenTime(key, total, unlocks.takeIf { it > 0 }) to list
    }

    private companion object {
        const val LOOKBACK_MS = 4L * 60 * 60 * 1000
        const val RESUMED = 1            // ACTIVITY_RESUMED / MOVE_TO_FOREGROUND
        const val PAUSED = 2             // ACTIVITY_PAUSED / MOVE_TO_BACKGROUND
        const val SCREEN_OFF = 16        // SCREEN_NON_INTERACTIVE
        const val KEYGUARD_HIDDEN = 18
    }
}
