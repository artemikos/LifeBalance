package com.lifebalance.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object Dates {
    val zone: ZoneId get() = ZoneId.systemDefault()

    fun today(): LocalDate = LocalDate.now(zone)
    fun key(d: LocalDate): String = d.toString()
    fun todayKey(): String = key(today())
    fun parse(s: String): LocalDate = LocalDate.parse(s)
    fun startOfDayMs(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun toLocalDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    fun hourOfNow(): Int = LocalDateTime.now(zone).hour

    /** Эмитит текущую дату и обновляется после полуночи. */
    fun ticker(): Flow<LocalDate> = flow {
        while (true) {
            val now = LocalDateTime.now(zone)
            emit(now.toLocalDate())
            val next = now.toLocalDate().plusDays(1).atStartOfDay()
            delay(Duration.between(now, next).toMillis() + 500)
        }
    }.distinctUntilChanged()
}
