package com.lifebalance.data.sleep

import android.annotation.SuppressLint
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.lifebalance.data.usage.AppInfoProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

/**
 * Читает события использования телефона. В эпизоды попадают только разблокировки и приложения
 * (от 15 секунд; приложения часов/будильника — от 1 секунды). Просто включение экрана — это шум и игнорируется.
 */
@Singleton
class SleepAnalyzer @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val apps: AppInfoProvider,
) {
    private val usm get() = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    data class Fg(val pkg: String, val start: Long, val end: Long)
    class Raw(val episodes: List<Episode>, val foreground: List<Fg>)

    private class Piece(val start: Long, val end: Long, val active: Long, val alarm: Boolean)

    @SuppressLint("InlinedApi")
    fun load(start: Long, end: Long): Raw {
        val events = usm.queryEvents(start, end)
        val ev = UsageEvents.Event()
        val open = HashMap<String, MutableSet<String>>()
        val startedAt = HashMap<String, Long>()
        val fg = ArrayList<Fg>()
        val unlocks = ArrayList<Long>()

        fun close(pkg: String, t: Long) {
            val s = startedAt.remove(pkg) ?: return
            if (t > s) fg += Fg(pkg, s, t)
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val pkg = ev.packageName ?: continue
            val t = ev.timeStamp
            when (ev.eventType) {
                RESUMED -> {
                    open.getOrPut(pkg) { mutableSetOf() }.add(ev.className ?: "")
                    if (!startedAt.containsKey(pkg)) startedAt[pkg] = t
                }
                PAUSED -> {
                    val set = open[pkg]
                    set?.remove(ev.className ?: "")
                    if (set.isNullOrEmpty()) close(pkg, t)
                }
                SCREEN_OFF -> {
                    for (p in startedAt.keys.toList()) close(p, t)
                    open.clear()
                }
                KEYGUARD_HIDDEN -> unlocks += t
            }
        }
        for (p in startedAt.keys.toList()) close(p, end)

        val pieces = ArrayList<Piece>()
        for (f in fg) {
            if (f.pkg in IGNORED) continue
            val d = f.end - f.start
            val clock = isClock(f.pkg)
            if (d >= MIN_USE_MS || (clock && d >= 1_000)) pieces += Piece(f.start, f.end, d, clock)
        }
        for (u in unlocks) pieces += Piece(u, u + 20_000, 5_000, false)
        pieces.sortBy { it.start }

        val eps = ArrayList<Episode>()
        for (p in pieces) {
            val last = eps.lastOrNull()
            if (last != null && p.start - last.end < MERGE_GAP_MS) {
                eps[eps.lastIndex] = Episode(last.start, max(last.end, p.end), last.activeMs + p.active, last.alarm || p.alarm)
            } else eps += Episode(p.start, p.end, p.active, p.alarm)
        }
        return Raw(eps, fg)
    }

    /** Экранное время (без своего приложения и лаунчеров) за 2 часа до отхода ко сну. */
    fun preSleepScreenMs(fg: List<Fg>, bedtime: Long): Long {
        val from = bedtime - 2 * 60 * 60_000L
        var sum = 0L
        for (f in fg) {
            if (f.pkg == ctx.packageName || f.pkg in IGNORED || f.pkg in apps.launchers) continue
            val a = max(f.start, from)
            val b = min(f.end, bedtime)
            if (b > a && apps.label(f.pkg) != null) sum += b - a
        }
        return sum
    }

    private fun isClock(pkg: String) = pkg.contains("clock", true) || pkg.contains("alarm", true)

    private companion object {
        val IGNORED = setOf("com.android.systemui", "android")
        const val MIN_USE_MS = 15_000L
        const val MERGE_GAP_MS = 5 * 60_000L
        const val RESUMED = 1
        const val PAUSED = 2
        const val SCREEN_OFF = 16
        const val KEYGUARD_HIDDEN = 18
    }
}
