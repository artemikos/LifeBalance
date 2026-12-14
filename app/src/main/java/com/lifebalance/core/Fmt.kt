package com.lifebalance.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Fmt {
    private val ru = Locale("ru")

    fun int(n: Int): String = String.format(Locale.US, "%,d", n).replace(',', '\u00A0')

    fun km(meters: Double): String = String.format(ru, "%.2f", meters / 1000.0)
    fun km1(meters: Double): String = String.format(ru, "%.1f", meters / 1000.0)

    fun duration(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.US, "%02d:%02d", m, sec)
    }

    fun human(ms: Long): String {
        val min = ms / 60_000
        return if (min >= 60) "${min / 60} ч ${min % 60} мин" else "$min мин"
    }

    fun speedKmh(mps: Double): String = String.format(ru, "%.1f", mps * 3.6)

    fun dateLong(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", ru))
    fun dateShort(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMM", ru))
    fun dateMedium(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEE, d MMM", ru))

    fun weekday(d: LocalDate): String =
        d.dayOfWeek.getDisplayName(TextStyle.SHORT, ru).replaceFirstChar { it.uppercase() }

    fun timeOfDay(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(Dates.zone)
        .format(DateTimeFormatter.ofPattern("HH:mm"))

    fun percent(p: Float): String = "${(p * 100).toInt()}%"
}
