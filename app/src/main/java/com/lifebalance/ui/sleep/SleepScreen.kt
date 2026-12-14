@file:OptIn(ExperimentalMaterial3Api::class)

package com.lifebalance.ui.sleep

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifebalance.core.Dates
import com.lifebalance.core.Fmt
import com.lifebalance.data.db.SleepNight
import com.lifebalance.ui.components.AnimatedNumber
import com.lifebalance.ui.components.AppCard
import com.lifebalance.ui.components.BarChart
import com.lifebalance.ui.components.EmptyState
import com.lifebalance.ui.components.SecondaryButton
import com.lifebalance.ui.components.StatTile
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

private const val HOUR_MS = 3_600_000L

/** Минуты от полуночи, сдвинутые так, чтобы ночь не рвалась: 00:30 -> 24:30. */
private fun shifted(minOfDay: Int) = if (minOfDay < 12 * 60) minOfDay + 24 * 60 else minOfDay
private fun minOfDay(ms: Long): Int {
    val t = Instant.ofEpochMilli(ms).atZone(Dates.zone)
    return t.hour * 60 + t.minute
}
private fun clock(minutes: Int): String {
    val m = ((minutes % 1440) + 1440) % 1440
    return "%02d:%02d".format(m / 60, m % 60)
}
private fun durationOf(n: SleepNight) = n.wake - n.bedtime

@Composable
fun SleepScreen(onOpenUsageAccess: () -> Unit, vm: SleepViewModel = hiltViewModel()) {
    val c = LbTheme.colors
    val ui by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }
    var editing by remember { mutableStateOf<SleepNight?>(null) }
    var editStep by remember { mutableIntStateOf(0) }
    var editBedMin by remember { mutableIntStateOf(0) }
    var pickTarget by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Int?>(null) }

    val last = ui.nights.firstOrNull()
    val week = ui.nights.take(7).reversed()
    val avgDuration = if (week.isNotEmpty()) week.sumOf { durationOf(it) } / week.size else 0L
    val avgBed = if (week.isNotEmpty()) week.sumOf { shifted(minOfDay(it.bedtime)) } / week.size else 0
    val avgWake = if (week.isNotEmpty()) week.sumOf { minOfDay(it.wake) } / week.size else 0
    val avgPre = week.map { it.preSleepScreenMs }.filter { it > 0 }.let { if (it.isNotEmpty()) it.sum() / it.size else null }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(16.dp))
            Text("Сон", style = LbType.headlineL, color = c.text)
            Text("Оценка по использованию телефона", style = LbType.body, color = c.textSecondary)
        }

        if (!ui.granted) {
            item {
                EmptyState(
                    Icons.Rounded.Bedtime, "Нужен доступ к статистике",
                    "Время сна определяется по тому, когда ты берёшь телефон вечером и утром. Данные остаются на устройстве.",
                    actionLabel = "Разрешить доступ", onAction = onOpenUsageAccess,
                )
            }
            return@LazyColumn
        }

        if (last == null) {
            item {
                EmptyState(
                    Icons.Rounded.Bedtime,
                    if (ui.loading) "Считаю…" else "Пока нет данных",
                    "Первая ночь появится утром, после того как ты возьмёшь телефон. Система хранит историю использования всего несколько дней, поэтому старые ночи могут отсутствовать.",
                )
            }
        } else {
            item {
                val dur = durationOf(last)
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Ночь на ${Fmt.dateShort(Dates.parse(last.date))}",
                            style = LbType.caption, color = c.textSecondary, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { editing = last; editStep = 0 }) {
                            Icon(Icons.Rounded.Edit, "Исправить время", tint = c.textSecondary)
                        }
                    }
                    AnimatedNumber(
                        dur / 60_000f, { Fmt.human((it * 60_000).toLong()) }, LbType.display, c.text,
                    )
                    Text(
                        "${Fmt.timeOfDay(last.bedtime)} → ${Fmt.timeOfDay(last.wake)}" +
                            (if (last.viaAlarm) " · по будильнику" else "") +
                            (if (last.manual) " · исправлено" else ""),
                        style = LbType.body, color = c.textSecondary,
                    )
                    Spacer(Modifier.height(20.dp))
                    NightBar(last.bedtime, last.wake)
                }
            }
            item {
                val pre = last.preSleepScreenMs
                val avg = avgPre
                AppCard(Modifier.fillMaxWidth()) {
                    Text("За 2 часа до сна", style = LbType.caption, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(Fmt.human(pre), style = LbType.number, color = c.text)
                    if (avg != null) {
                        val diff = pre - avg
                        Text(
                            when {
                                abs(diff) < 5 * 60_000 -> "Как обычно: в среднем ${Fmt.human(avg)}"
                                diff < 0 -> "На ${Fmt.human(-diff)} меньше обычного"
                                else -> "На ${Fmt.human(diff)} больше обычного"
                            },
                            style = LbType.caption, color = c.textSecondary,
                        )
                    }
                }
            }
        }

        item {
            val target = ui.settings.bedtimeMin
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Хочу ложиться в", style = LbType.caption, color = c.textSecondary)
                        Text(clock(target), style = LbType.number, color = c.text)
                    }
                    SecondaryButton("Изменить", { pickTarget = true })
                }
                if (last != null) {
                    val diff = shifted(minOfDay(last.bedtime)) - shifted(target)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when {
                            abs(diff) <= 15 -> "Прошлой ночью лёг вовремя"
                            diff > 0 -> "Прошлой ночью лёг на ${Fmt.human(diff * 60_000L)} позже"
                            else -> "Прошлой ночью лёг на ${Fmt.human(-diff * 60_000L)} раньше"
                        },
                        style = LbType.caption, color = c.textSecondary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Напомнить за час", style = LbType.body, color = c.text, modifier = Modifier.weight(1f))
                    Switch(
                        checked = ui.settings.sleepReminder, onCheckedChange = vm::setReminder,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = c.accent, checkedThumbColor = c.onAccent,
                            uncheckedTrackColor = c.divider, uncheckedThumbColor = c.textSecondary,
                            uncheckedBorderColor = c.divider,
                        ),
                    )
                }
            }
        }

        if (week.size >= 2) {
            item {
                val sel = selected?.let { week.getOrNull(it) }
                AppCard(Modifier.fillMaxWidth()) {
                    if (sel != null) {
                        Text(Fmt.dateMedium(Dates.parse(sel.date)), style = LbType.caption, color = c.textSecondary)
                        Text(Fmt.human(durationOf(sel)), style = LbType.number, color = c.text)
                        Text("${Fmt.timeOfDay(sel.bedtime)} → ${Fmt.timeOfDay(sel.wake)}", style = LbType.caption, color = c.textSecondary)
                    } else {
                        Text("В среднем за неделю", style = LbType.caption, color = c.textSecondary)
                        Text(Fmt.human(avgDuration), style = LbType.number, color = c.text)
                        Text("Коснись столбца, чтобы увидеть ночь", style = LbType.caption, color = c.muted)
                    }
                    Spacer(Modifier.height(12.dp))
                    BarChart(
                        values = week.map { durationOf(it) / HOUR_MS.toFloat() },
                        labels = week.map { Fmt.weekday(Dates.parse(it.date)) },
                        selected = selected,
                        onSelect = { selected = if (selected == it) null else it },
                        highlight = c.text,
                    )
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("Отход ко сну", clock(avgBed), null, caption = "в среднем", modifier = Modifier.weight(1f))
                    StatTile("Подъём", clock(avgWake), null, caption = "в среднем", modifier = Modifier.weight(1f))
                }
            }
        }

        if (ui.nights.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Text("История", style = LbType.headlineM, color = c.text)
            }
            items(ui.nights, key = { it.date }) { n ->
                AppCard(
                    Modifier.fillMaxWidth(), onClick = { editing = n; editStep = 0 },
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Fmt.dateMedium(Dates.parse(n.date)), style = LbType.body, color = c.text)
                            Text("${Fmt.timeOfDay(n.bedtime)} → ${Fmt.timeOfDay(n.wake)}", style = LbType.caption, color = c.textSecondary)
                        }
                        Text(Fmt.human(durationOf(n)), style = LbType.bodyL, color = c.text)
                        Icon(Icons.Rounded.ChevronRight, null, tint = c.muted)
                    }
                }
            }
        }
        item {
            Text(
                "Это оценка: если ты не брал телефон, а уже проснулся, подъём окажется позже реального. Время можно исправить вручную. Фазы сна приложение не определяет.",
                style = LbType.label, color = c.muted,
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    // ---- диалоги ----
    if (pickTarget) {
        TimeDialog("Хочу ложиться в", ui.settings.bedtimeMin, null, { pickTarget = false }) {
            vm.setBedtimeTarget(it); pickTarget = false
        }
    }
    editing?.let { n ->
        if (editStep == 0) {
            TimeDialog("Отход ко сну", minOfDay(n.bedtime), null, { editing = null }) {
                editBedMin = it; editStep = 1
            }
        } else {
            var error by remember { mutableStateOf<String?>(null) }
            TimeDialog("Подъём", minOfDay(n.wake), error, { editing = null }) { wakeMin ->
                val wakeDate = Dates.parse(n.date)
                val bedDate = if (editBedMin >= 12 * 60) wakeDate.minusDays(1) else wakeDate
                val bed = Dates.startOfDayMs(bedDate) + editBedMin * 60_000L
                val wake = Dates.startOfDayMs(wakeDate) + wakeMin * 60_000L
                if (wake - bed < HOUR_MS || wake - bed > 16 * HOUR_MS) {
                    error = "Сон должен длиться от 1 до 16 часов"
                } else {
                    vm.editNight(n.date, bed, wake)
                    editing = null
                }
            }
        }
    }
}

@Composable
private fun NightBar(bedtime: Long, wake: Long) {
    val c = LbTheme.colors
    val wakeDate = Instant.ofEpochMilli(wake).atZone(Dates.zone).toLocalDate()
    val axisStart = Dates.startOfDayMs(wakeDate.minusDays(1)) + 20 * HOUR_MS   // 20:00
    val total = 16 * HOUR_MS                                                   // до 12:00
    val a = ((bedtime - axisStart).toFloat() / total).coerceIn(0f, 1f)
    val b = ((wake - axisStart).toFloat() / total).coerceIn(0f, 1f)
    Column {
        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.divider)) {
            Spacer(Modifier.weight(a.coerceAtLeast(0.0001f)))
            Box(Modifier.weight((b - a).coerceAtLeast(0.0001f)).height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.accent))
            Spacer(Modifier.weight((1f - b).coerceAtLeast(0.0001f)))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("20", "00", "04", "08", "12").forEach { Text(it, style = LbType.label, color = c.muted) }
        }
    }
}

@Composable
private fun TimeDialog(
    title: String,
    initialMin: Int,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val c = LbTheme.colors
    val st = rememberTimePickerState(initialHour = initialMin / 60, initialMinute = initialMin % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                TimeInput(state = st)
                error?.let { Text(it, style = LbType.caption, color = c.textSecondary) }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(st.hour * 60 + st.minute) }) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
