package com.lifebalance.ui.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifebalance.core.Fmt
import com.lifebalance.domain.DayBar
import com.lifebalance.domain.StepEstimates
import com.lifebalance.ui.components.AnimatedInt
import com.lifebalance.ui.components.AppCard
import com.lifebalance.ui.components.BarChart
import com.lifebalance.ui.components.LbTopBar
import com.lifebalance.ui.components.PermissionCard
import com.lifebalance.ui.components.PrimaryButton
import com.lifebalance.ui.components.RingProgress
import com.lifebalance.ui.components.SegmentedControl
import com.lifebalance.ui.components.StatTile
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType

@Composable
fun ActivityScreen(
    onOpenGoal: () -> Unit,
    onOpenDay: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    vm: ActivityViewModel = hiltViewModel(),
) {
    val c = LbTheme.colors
    val ui by vm.state.collectAsStateWithLifecycle()
    var selected by remember(ui.period) { mutableStateOf<Int?>(null) }
    val bars = if (ui.period == 2) ui.month else ui.week

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(16.dp))
            Text("Активность", style = LbType.headlineL, color = c.text)
            Spacer(Modifier.height(16.dp))
            SegmentedControl(listOf("День", "Неделя", "Месяц"), ui.period, vm::setPeriod)
        }
        if (!ui.activityGranted && ui.hasSensor) {
            item {
                PermissionCard(
                    Icons.Rounded.DirectionsWalk, "Нужен доступ к шагам",
                    "Без разрешения счётчик не работает.", "Открыть разрешения", onOpenPermissions,
                )
            }
        }
        if (ui.period == 0) {
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RingProgress(
                            progress = if (ui.goal > 0) ui.today.toFloat() / ui.goal else 0f,
                            modifier = Modifier.size(104.dp).clickable(onClick = onOpenGoal),
                            strokeWidth = 10.dp,
                        ) { Text(Fmt.percent(if (ui.goal > 0) ui.today.toFloat() / ui.goal else 0f), style = LbType.bodyL, color = c.text) }
                        Spacer(Modifier.size(20.dp))
                        Column {
                            AnimatedInt(ui.today, LbType.number, c.text)
                            Text("из ${Fmt.int(ui.goal)} шагов", style = LbType.caption, color = c.textSecondary)
                            Text("Цель можно изменить по нажатию на кольцо", style = LbType.label, color = c.muted)
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("Расстояние", Fmt.km1(StepEstimates.distanceM(ui.today, ui.settings.heightCm)), "км", caption = "оценка", modifier = Modifier.weight(1f))
                    StatTile("Калории", Fmt.int(StepEstimates.kcal(ui.today, ui.settings.heightCm, ui.settings.weightKg)), "ккал", caption = "оценка", modifier = Modifier.weight(1f))
                }
            }
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Text("По часам", style = LbType.caption, color = c.textSecondary)
                    Spacer(Modifier.height(12.dp))
                    BarChart(
                        values = ui.hourly,
                        labels = List(24) { it.toString() },
                    )
                }
            }
        } else {
            item {
                val sel = selected?.let { bars.getOrNull(it) }
                val total = bars.sumOf { it.steps }
                val avg = if (bars.isNotEmpty()) total / bars.size else 0
                val reached = bars.count { it.steps >= it.goal && it.goal > 0 }
                AppCard(Modifier.fillMaxWidth()) {
                    if (sel != null) {
                        Text(Fmt.dateMedium(sel.date), style = LbType.caption, color = c.textSecondary)
                        Text("${Fmt.int(sel.steps)} шагов", style = LbType.number, color = c.text)
                        Text("${Fmt.percent(sel.progress)} цели", style = LbType.caption, color = c.textSecondary)
                    } else {
                        Text("В среднем за день", style = LbType.caption, color = c.textSecondary)
                        Text(Fmt.int(avg), style = LbType.number, color = c.text)
                        Text("Цель достигнута в $reached из ${bars.size} дн.", style = LbType.caption, color = c.textSecondary)
                    }
                    Spacer(Modifier.height(12.dp))
                    BarChart(
                        values = bars.map { it.steps.toFloat() },
                        labels = bars.map { if (ui.period == 2) it.date.dayOfMonth.toString() else Fmt.weekday(it.date) },
                        goal = ui.goal.toFloat(),
                        selected = selected,
                        onSelect = { selected = if (selected == it) null else it },
                    )
                }
            }
            item {
                val total = bars.sumOf { it.steps }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile("Всего шагов", Fmt.int(total), null, modifier = Modifier.weight(1f))
                    StatTile("Расстояние", Fmt.km1(StepEstimates.distanceM(total, ui.settings.heightCm)), "км", caption = "оценка", modifier = Modifier.weight(1f))
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text("История дней", style = LbType.headlineM, color = c.text)
        }
        if (ui.history.isEmpty()) {
            item { Text("Пока нет сохранённых дней. Они появятся, когда счётчик начнёт копить шаги.", style = LbType.body, color = c.textSecondary) }
        }
        items(ui.history, key = { it.date.toString() }) { d ->
            HistoryRow(d) { onOpenDay(d.date.toString()) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun HistoryRow(d: DayBar, onClick: () -> Unit) {
    val c = LbTheme.colors
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Fmt.dateMedium(d.date), style = LbType.body, color = c.text)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.divider)) {
                    Box(Modifier.fillMaxWidth(d.progress.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.textSecondary))
                }
            }
            Spacer(Modifier.size(16.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.int(d.steps), style = LbType.bodyL, color = c.text)
                Text(Fmt.percent(d.progress), style = LbType.label, color = c.textSecondary)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = c.muted)
        }
    }
}

@Composable
fun DayDetailScreen(onBack: () -> Unit, vm: DayDetailViewModel = hiltViewModel()) {
    val c = LbTheme.colors
    val ui by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        LbTopBar(Fmt.dateLong(ui.date).replaceFirstChar { it.uppercase() }, onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val p = if (ui.goal > 0) ui.steps.toFloat() / ui.goal else 0f
            AppCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RingProgress(p, Modifier.size(112.dp), strokeWidth = 10.dp) {
                        Text(Fmt.percent(p), style = LbType.bodyL, color = c.text)
                    }
                    Spacer(Modifier.size(20.dp))
                    Column {
                        AnimatedInt(ui.steps, LbType.number, c.text)
                        Text("цель ${Fmt.int(ui.goal)}", style = LbType.caption, color = c.textSecondary)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Расстояние", Fmt.km1(ui.distanceM), "км", caption = "оценка", modifier = Modifier.weight(1f))
                StatTile("Калории", Fmt.int(ui.kcal), "ккал", caption = "оценка", modifier = Modifier.weight(1f))
            }
            AppCard(Modifier.fillMaxWidth()) {
                Text("По часам", style = LbType.caption, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                BarChart(ui.hourly, List(24) { it.toString() })
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun GoalScreen(onBack: () -> Unit, vm: GoalViewModel = hiltViewModel()) {
    val c = LbTheme.colors
    val current by vm.goal.collectAsStateWithLifecycle()
    var picked by remember(current) { mutableStateOf(current) }
    var custom by remember { mutableStateOf("") }
    val presets = listOf(5_000, 8_000, 10_000, 12_000)
    val value = custom.toIntOrNull()?.takeIf { it in 500..100_000 } ?: picked

    Column(Modifier.fillMaxSize().imePadding()) {
        LbTopBar("Цель на день", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(24.dp))
            Text(Fmt.int(value), style = LbType.display, color = c.text, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text("шагов в день", style = LbType.body, color = c.textSecondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Spacer(Modifier.height(32.dp))
            presets.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { p ->
                        val sel = custom.isEmpty() && picked == p
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                                .background(if (sel) c.elevated else c.surface)
                                .clickable { custom = ""; picked = p }.padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(Fmt.int(p), style = LbType.bodyL, color = if (sel) c.text else c.textSecondary) }
                    }
                }
            }
            OutlinedTextField(
                value = custom, onValueChange = { custom = it.filter(Char::isDigit).take(6) },
                label = { Text("Своё число") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                supportingText = { Text("От 500 до 100 000") },
            )
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Сохранить", { vm.save(value, onBack) }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(24.dp))
        }
    }
}
