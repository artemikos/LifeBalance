package com.lifebalance.ui.navigation

object Routes {
    const val HOME = "home"
    const val ROUTES = "routes"
    const val SCREEN = "screen"
    const val ACTIVITY = "activity"
    const val SLEEP = "sleep"

    const val PROFILE = "profile"
    const val GOAL = "goal"
    const val PERMISSIONS = "permissions"
    const val USAGE_ACCESS = "usage_access"

    const val DAY = "day/{date}"
    fun day(date: String) = "day/$date"

    const val WORKOUT_TYPE = "workout_type"
    const val PREPARE = "prepare/{type}"
    fun prepare(type: String) = "prepare/$type"
    const val RECORD = "record"
    const val SUMMARY = "summary/{id}"
    fun summary(id: Long) = "summary/$id"
    const val DETAIL = "route/{id}"
    fun detail(id: Long) = "route/$id"

    val tabs = listOf(HOME, ROUTES, SCREEN, SLEEP, ACTIVITY)
}
