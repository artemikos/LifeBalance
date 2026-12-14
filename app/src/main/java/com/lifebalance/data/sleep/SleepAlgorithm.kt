package com.lifebalance.data.sleep

import com.lifebalance.core.Dates
import java.time.Instant
import java.time.ZoneId
import kotlin.math.max

/** Эпизод реального использования телефона (разблокировка или приложение, не случайное включение экрана). */
data class Episode(val start: Long, val end: Long, val activeMs: Long, val alarm: Boolean)

data class Detected(val bedtime: Long, val wake: Long, val viaAlarm: Boolean)

/**
 * Находит отход ко сну и финальный подъём. Ночные просыпания (короткие изолированные
 * использования телефона посреди тишины) отбрасываются и нигде не сохраняются.
 */
object SleepAlgorithm {
    private const val MIN = 60_000L

    const val SESSION_GAP = 45 * MIN        // эпизоды ближе этого склеиваются в сессию
    const val MIN_SLEEP = 3 * 60 * MIN      // меньше — не считаем сном
    const val MAX_SLEEP = 12 * 60 * MIN     // длиннее — подозрительно, ищем реальный подъём внутри

    private const val BRIEF_ACTIVE = 15 * MIN
    private const val BRIEF_SPAN = 45 * MIN
    private const val BRIEF_QUIET = 60 * MIN
    private const val MEDIUM_ACTIVE = 60 * MIN
    private const val MEDIUM_SPAN = 90 * MIN
    private const val MEDIUM_QUIET = 120 * MIN

    private const val NIGHT_FROM_HOUR = 0       // просыпанием может быть только сессия,
    private const val NIGHT_TO_HOUR = 6         // начавшаяся между 00:00 и 06:00

    private class Session(var start: Long, var end: Long, var active: Long, var alarm: Boolean)

    fun detect(
        episodes: List<Episode>,
        windowStart: Long,
        windowEnd: Long,
        zone: ZoneId = Dates.zone,
    ): Detected? {
        if (episodes.size < 2) return null

        // 1. эпизоды -> сессии
        val s = ArrayList<Session>()
        for (e in episodes.sortedBy { it.start }) {
            val last = s.lastOrNull()
            if (last != null && e.start - last.end < SESSION_GAP) {
                last.end = max(last.end, e.end)
                last.active += e.activeMs
                last.alarm = last.alarm || e.alarm
            } else s += Session(e.start, e.end, e.activeMs, e.alarm)
        }
        if (s.size < 2) return null

        // 2. ночные просыпания: внутренние, ночные, изолированные тишиной с обеих сторон
        val awake = BooleanArray(s.size)
        for (i in 1 until s.lastIndex) {
            val x = s[i]
            val before = x.start - s[i - 1].end
            val after = s[i + 1].start - x.end
            val span = x.end - x.start
            val hour = Instant.ofEpochMilli(x.start).atZone(zone).hour
            if (hour < NIGHT_FROM_HOUR || hour >= NIGHT_TO_HOUR) continue
            val brief = x.active <= BRIEF_ACTIVE && span <= BRIEF_SPAN && before >= BRIEF_QUIET && after >= BRIEF_QUIET
            val medium = x.active <= MEDIUM_ACTIVE && span <= MEDIUM_SPAN && before >= MEDIUM_QUIET && after >= MEDIUM_QUIET
            if (brief || medium) awake[i] = true
        }

        // 3. интервалы между «якорями» (все сессии, не признанные просыпаниями)
        val anchors = s.indices.filter { !awake[it] }
        var best: Detected? = null
        var bestLen = 0L
        for (k in 0 until anchors.lastIndex) {
            val a = anchors[k]
            val b = anchors[k + 1]
            val bed = s[a].end
            var wakeIdx = b
            var wake = s[b].start
            if (bed < windowStart || wake > windowEnd) continue
            if (wake - bed > MAX_SLEEP) {
                // слишком длинно: последнее ночное «просыпание» внутри могло быть настоящим подъёмом
                val cut = (a + 1 until b).lastOrNull { awake[it] && s[it].start - bed >= MIN_SLEEP }
                if (cut != null) { wakeIdx = cut; wake = s[cut].start }
            }
            val len = wake - bed
            if (len >= MIN_SLEEP && len > bestLen) {
                bestLen = len
                best = Detected(bed, wake, s[wakeIdx].alarm)
            }
        }
        return best
    }
}
