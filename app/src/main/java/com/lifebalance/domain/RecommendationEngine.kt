package com.lifebalance.domain

import kotlin.math.max
import kotlin.math.roundToInt

enum class RecAction { RESUME_WORKOUT, START_WORKOUT, OPEN_ACTIVITY, OPEN_SCREEN, OPEN_PERMISSIONS, OPEN_USAGE_ACCESS }

data class Recommendation(
    val title: String,
    val text: String,
    val actionLabel: String,
    val action: RecAction,
)

data class RecInput(
    val steps: Int,
    val goal: Int,
    val hour: Int,
    val activityGranted: Boolean,
    val hasSensor: Boolean,
    val usageGranted: Boolean,
    val screenTodayMs: Long?,
    val screenAvgMs: Long?,
    val daysSinceLastWorkout: Int?,
    val recordingNow: Boolean,
)

/** Рекомендации строятся простыми правилами по реальным данным. */
object RecommendationEngine {
    fun build(i: RecInput): Recommendation {
        if (i.recordingNow) {
            return Recommendation("Запись идёт", "Тренировка продолжается — можно вернуться к карте.", "Вернуться", RecAction.RESUME_WORKOUT)
        }
        if (i.hasSensor && !i.activityGranted) {
            return Recommendation("Нужен доступ к шагам", "Разреши физическую активность, и счётчик начнёт работать.", "Открыть разрешения", RecAction.OPEN_PERMISSIONS)
        }
        val left = max(0, i.goal - i.steps)
        val minutes = (left / 100.0).roundToInt().coerceAtLeast(1)
        if (i.steps >= i.goal && i.goal > 0) {
            return Recommendation("Цель на сегодня выполнена", "Хороший день. Остальное — по желанию и по самочувствию.", "Посмотреть активность", RecAction.OPEN_ACTIVITY)
        }
        if (left in 1..2500 && i.hour < 21) {
            return Recommendation("Осталось немного", "До цели около ${left} шагов — это примерно $minutes мин спокойной прогулки.", "Начать прогулку", RecAction.START_WORKOUT)
        }
        val today = i.screenTodayMs
        val avg = i.screenAvgMs
        if (i.usageGranted && today != null && avg != null && avg > 0 && today >= 3_600_000L && today > avg * 1.25) {
            return Recommendation("Сегодня больше экрана, чем обычно", "Короткая прогулка поможет переключиться — без спешки.", "Выйти на прогулку", RecAction.START_WORKOUT)
        }
        if (i.hour >= 18 && i.steps < i.goal / 2) {
            return Recommendation("Вечерняя прогулка", "Сегодня было спокойно. Если есть силы, можно пройтись перед сном.", "Начать прогулку", RecAction.START_WORKOUT)
        }
        val d = i.daysSinceLastWorkout
        if (d == null || d >= 7) {
            return Recommendation("Запиши маршрут", "Прогулка или поездка с картой — удобный способ увидеть свой день иначе.", "Новая тренировка", RecAction.START_WORKOUT)
        }
        if (!i.usageGranted) {
            return Recommendation("Время за экраном", "Разреши доступ к статистике — и увидишь, куда уходит день.", "Настроить", RecAction.OPEN_USAGE_ACCESS)
        }
        return Recommendation("Спокойный ритм", "Всё идёт в твоём темпе. Загляни в активность, чтобы увидеть неделю.", "Открыть активность", RecAction.OPEN_ACTIVITY)
    }
}
