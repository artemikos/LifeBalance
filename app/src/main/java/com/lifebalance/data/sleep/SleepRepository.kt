package com.lifebalance.data.sleep

import com.lifebalance.core.Dates
import com.lifebalance.data.db.SleepDao
import com.lifebalance.data.db.SleepNight
import com.lifebalance.data.usage.UsageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

@Singleton
class SleepRepository @Inject constructor(
    private val dao: SleepDao,
    private val analyzer: SleepAnalyzer,
    private val usage: UsageRepository,
) {
    fun observeRange(from: LocalDate, to: LocalDate): Flow<List<SleepNight>> =
        dao.observeRange(Dates.key(from), Dates.key(to))

    /**
     * Ночь относится к дате пробуждения. Сегодня и вчера пересчитываются, остальные дни
     * считаются один раз и кэшируются (события использования хранятся системой всего 7–10 дней).
     * Вручную исправленные ночи не трогаем.
     */
    suspend fun refresh(days: Int = 8) = withContext(Dispatchers.Default) {
        if (!usage.hasAccess()) return@withContext
        val today = Dates.today()
        val now = System.currentTimeMillis()
        for (back in 0 until days) {
            val wakeDate = today.minusDays(back.toLong())
            val key = Dates.key(wakeDate)
            val existing = dao.get(key)
            if (existing?.manual == true) continue
            if (existing != null && back > 1) continue

            val dayStart = Dates.startOfDayMs(wakeDate)
            val windowStart = dayStart - 8 * HOUR           // 16:00 предыдущего дня
            val windowEnd = min(dayStart + 14 * HOUR, now)  // до 14:00 или до «сейчас»
            if (windowEnd < dayStart + 5 * HOUR) continue   // ночь ещё не закончилась

            val raw = analyzer.load(windowStart, windowEnd)
            val det = SleepAlgorithm.detect(raw.episodes, windowStart, windowEnd) ?: continue
            dao.upsert(
                SleepNight(
                    date = key,
                    bedtime = det.bedtime,
                    wake = det.wake,
                    preSleepScreenMs = analyzer.preSleepScreenMs(raw.foreground, det.bedtime),
                    viaAlarm = det.viaAlarm,
                    manual = false,
                ),
            )
        }
    }

    /** Ручная правка: перекрывает автоматический расчёт. */
    suspend fun setManual(date: String, bedtime: Long, wake: Long) = withContext(Dispatchers.Default) {
        val old = dao.get(date)
        val pre = if (usage.hasAccess()) {
            analyzer.preSleepScreenMs(analyzer.load(bedtime - 2 * HOUR, bedtime).foreground, bedtime)
        } else old?.preSleepScreenMs ?: 0L
        dao.upsert(SleepNight(date, bedtime, wake, pre, old?.viaAlarm ?: false, manual = true))
    }

    private companion object {
        const val HOUR = 60 * 60_000L
    }
}
