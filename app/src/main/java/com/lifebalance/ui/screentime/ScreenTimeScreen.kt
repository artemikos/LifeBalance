package com.lifebalance.ui.screentime

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifebalance.core.Fmt
import com.lifebalance.ui.components.AppCard
import com.lifebalance.ui.components.AppIcon
import com.lifebalance.ui.components.BarChart
import com.lifebalance.ui.components.DonutChart
import com.lifebalance.ui.components.DonutSegment
import com.lifebalance.ui.components.EmptyState
import com.lifebalance.ui.components.LbTopBar
import com.lifebalance.ui.components.PrimaryButton
import com.lifebalance.ui.components.SegmentedControl
import com.lifebalance.ui.components.StatTile
import com.lifebalance.ui.permissions.Perms
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType
import kotlin.math.abs

@Composable
fun ScreenTimeScreen(onOpenUsageAccess: () -> Unit, vm: ScreenTimeViewModel = hiltViewModel()) {
    val c = LbTheme.colors
    val ui by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(16.dp))
        Text("Экран", style = LbType.headlineL, color = c.text)
        Text("Куда уходит время в телефоне", style = LbType.body, color = c.textSecondary)
        Spacer(Modifier.height(20.dp))

        if (!ui.granted) {
            EmptyState(
                Icons.Rounded.Lock, "Нужен доступ к статистике",
                "Android не показывает время в приложениях без отдельного разрешения. Данные остаются на устройстве.",
                actionLabel = "Разрешить доступ", onAction = onOpenUsageAccess,
            )
            return@Column
        }

        SegmentedControl(listOf("День", "Неделя", "Месяц"), ui.period, vm::setPeriod)
        Spacer(Modifier.height(24.dp))

        val label = when (ui.period) { 0 -> "сегодня"; 1 -> "за 7 дней"; else -> "за 30 дней" }
        Text(Fmt.human(ui.totalMs), style = LbType.display, color = c.text)
        Text(label, style = LbType.body, color = c.textSecondary)
        val diff = ui.vsYesterdayMs
        if (ui.period == 0 && diff != null) {
            val txt = when {
                abs(diff) < 60_000 -> "Столько же, сколько вчера"
                diff < 0 -> "На ${Fmt.human(-diff)} меньше, чем вчера"
                else -> "На ${Fmt.human(diff)} больше, чем вчера"
            }
            Spacer(Modifier.height(4.dp))
            Text(txt, style = LbType.caption, color = c.textSecondary)
        }
        if (ui.loading && ui.items.isEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("Считаю…", style = LbType.caption, color = c.muted)
        }
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("В среднем за день", ui.avg7Ms?.let { Fmt.human(it) } ?: "—", null, caption = "последние 7 дней", modifier = Modifier.weight(1f))
            ui.unlocks?.let { StatTile("Разблокировки", it.toString(), null, caption = "сегодня", modifier = Modifier.weight(1f)) }
        }

        if (ui.period != 0) {
            Spacer(Modifier.height(12.dp))
            AppCard(Modifier.fillMaxWidth()) {
                Text("По дням", style = LbType.caption, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                BarChart(
                    values = ui.bars.map { it.ms / 3_600_000f },
                    labels = ui.bars.map { if (ui.period == 2) it.date.dayOfMonth.toString() else Fmt.weekday(it.date) },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        AppCard(Modifier.fillMaxWidth()) {
            SegmentedControl(listOf("Приложения", "Категории"), ui.groupBy, vm::setGroup)
            Spacer(Modifier.height(20.dp))
            if (ui.items.isEmpty()) {
                Text(
                    if (ui.loading) "Загружаю данные…" else "За этот период пока нет данных.",
                    style = LbType.body, color = c.textSecondary,
                )
            } else {
                val palette = listOf(c.accent, Color(0xFF8FB86B), Color(0xFF6E8F58), Color(0xFF566B49), Color(0xFF424F3F), c.muted)
                val top = ui.items.take(5)
                val rest = ui.items.drop(5).sumOf { it.ms }
                val segs = top.mapIndexed { i, it -> DonutSegment(it.ms.toFloat(), palette[i]) } +
                    if (rest > 0) listOf(DonutSegment(rest.toFloat(), palette[5])) else emptyList()
                DonutChart(segs, Modifier.align(Alignment.CenterHorizontally).widthIn(max = 220.dp).fillMaxWidth(0.62f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Fmt.human(ui.items.sumOf { it.ms }), style = LbType.headlineM, color = c.text)
                        Text(if (ui.groupBy == 0) "приложения" else "категории", style = LbType.label, color = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(20.dp))
                ui.items.forEachIndexed { i, item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (item.pkg != null) {
                            AppIcon(item.pkg, vm::icon)
                        } else {
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.elevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(palette[minOf(i, 5)]))
                            }
                        }
                        Spacer(Modifier.size(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = LbType.body, color = c.text, maxLines = 1)
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(c.divider)) {
                                Box(Modifier.fillMaxWidth(item.share.coerceIn(0.02f, 1f)).height(3.dp).background(palette[minOf(i, 5)]))
                            }
                        }
                        Spacer(Modifier.size(14.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.human(item.ms), style = LbType.body, color = c.text)
                            Text(Fmt.percent(item.share), style = LbType.label, color = c.textSecondary)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun UsageAccessScreen(onBack: () -> Unit) {
    val c = LbTheme.colors
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LifecycleResumeEffect(Unit) {
        if (Perms.usageGranted(ctx)) onBack()
        onPauseOrDispose { }
    }
    Column(Modifier.fillMaxSize()) {
        LbTopBar("Доступ к статистике", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(16.dp))
            Text("Зачем нужен доступ", style = LbType.headlineM, color = c.text)
            Spacer(Modifier.height(12.dp))
            Text(
                "Чтобы показать, сколько времени ты проводишь в приложениях, Life Balance читает системную статистику использования.",
                style = LbType.bodyL, color = c.textSecondary,
            )
            Spacer(Modifier.height(20.dp))
            AppCard(Modifier.fillMaxWidth(), elevated = true) {
                listOf(
                    "Данные считаются и хранятся только на устройстве.",
                    "Приложение не видит содержимое экранов и сообщений.",
                    "Доступ можно отозвать в любой момент в тех же настройках.",
                ).forEach {
                    Text("•  $it", style = LbType.body, color = c.text, modifier = Modifier.padding(vertical = 4.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "Откроются системные настройки: найди Life Balance в списке и включи переключатель. Потом вернись — экран закроется сам.",
                style = LbType.body, color = c.textSecondary,
            )
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Открыть настройки", { Perms.openUsageSettings(ctx) }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(24.dp))
        }
    }
}
