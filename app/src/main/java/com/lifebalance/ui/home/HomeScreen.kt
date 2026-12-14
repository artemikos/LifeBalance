package com.lifebalance.ui.home

import android.content.Context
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifebalance.core.Fmt
import com.lifebalance.domain.RecAction
import com.lifebalance.ui.components.AnimatedInt
import com.lifebalance.ui.components.AppCard
import com.lifebalance.ui.components.BarChart
import com.lifebalance.ui.components.EmptyState
import com.lifebalance.ui.components.PermissionCard
import com.lifebalance.ui.components.PrimaryButton
import com.lifebalance.ui.components.RingProgress
import com.lifebalance.ui.components.SecondaryButton
import com.lifebalance.ui.components.StatTile
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType

@Composable
fun HomeScreen(
    onOpenProfile: () -> Unit,
    onOpenGoal: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenScreen: () -> Unit,
    onStartWorkout: () -> Unit,
    onResumeWorkout: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val c = LbTheme.colors
    val ui by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose { }
    }
    var selected by remember { mutableStateOf<Int?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Твой день.", style = LbType.headlineL, color = c.text)
                Text(ui.dateLabel, style = LbType.body, color = c.textSecondary)
            }
            IconButton(onClick = onOpenProfile) { Icon(Icons.Rounded.Person, "Профиль", tint = c.text) }
        }
        Spacer(Modifier.height(24.dp))

        when {
            !ui.hasSensor -> EmptyState(
                Icons.Rounded.DirectionsWalk, "Нет датчика шагов",
                "На этом устройстве нет шагомера. Маршруты и экранное время работают как обычно.",
            )
            !ui.activityGranted -> PermissionCard(
                Icons.Rounded.DirectionsWalk, "Нужен доступ к шагам",
                "Разреши физическую активность, и счётчик начнёт считать шаги.",
                "Открыть разрешения", onOpenPermissions,
            )
            else -> {
                RingProgress(
                    progress = ui.progress,
                    modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 280.dp).fillMaxWidth(0.78f).clickable(onClick = onOpenGoal),
                    strokeWidth = 14.dp,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedInt(ui.steps, LbType.display, c.text)
                        Text("/ ${Fmt.int(ui.goal)}", style = LbType.bodyL, color = c.textSecondary)
                        Spacer(Modifier.height(10.dp))
                        Text(Fmt.percent(ui.progress), style = LbType.headlineM, color = c.text)
                        Text(
                            if (ui.steps >= ui.goal) "цель достигнута" else "осталось ${Fmt.int(ui.goal - ui.steps)}",
                            style = LbType.caption, color = c.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Нажми на кольцо, чтобы изменить цель", style = LbType.label, color = c.muted,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                "Расстояние", Fmt.km1(ui.distanceM), "км", caption = "оценка",
                modifier = Modifier.weight(1f), onClick = onOpenActivity,
            )
            if (ui.usageGranted) {
                StatTile(
                    "Экран", ui.screenTodayMs?.let { Fmt.human(it) } ?: "—", null, caption = "сегодня",
                    modifier = Modifier.weight(1f), onClick = onOpenScreen,
                )
            } else {
                StatTile(
                    "Экран", "—", null, caption = "нужен доступ",
                    modifier = Modifier.weight(1f), onClick = onOpenUsageAccess,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        AppCard(Modifier.fillMaxWidth()) {
            val sel = selected?.let { ui.week.getOrNull(it) }
            if (sel != null) {
                Text(Fmt.dateMedium(sel.date), style = LbType.caption, color = c.textSecondary)
                Text("${Fmt.int(sel.steps)} шагов", style = LbType.headlineM, color = c.text)
                Text("${Fmt.percent(sel.progress)} цели", style = LbType.caption, color = c.textSecondary)
            } else {
                Text("Шаги за 7 дней", style = LbType.caption, color = c.textSecondary)
                Text("Среднее ${Fmt.int(ui.weekAverage)}", style = LbType.headlineM, color = c.text)
                Text("Коснись столбца, чтобы увидеть день", style = LbType.caption, color = c.muted)
            }
            Spacer(Modifier.height(12.dp))
            BarChart(
                values = ui.week.map { it.steps.toFloat() },
                labels = ui.week.map { Fmt.weekday(it.date) },
                goal = ui.goal.toFloat(),
                selected = selected,
                onSelect = { selected = if (selected == it) null else it },
                highlight = c.text,
            )
        }

        Spacer(Modifier.height(12.dp))
        val rec = ui.recommendation
        AppCard(Modifier.fillMaxWidth(), elevated = true) {
            Text("Рекомендация", style = LbType.label, color = c.textSecondary)
            Spacer(Modifier.height(6.dp))
            Text(rec.title, style = LbType.headlineM, color = c.text)
            Spacer(Modifier.height(6.dp))
            Text(rec.text, style = LbType.body, color = c.textSecondary)
            Spacer(Modifier.height(16.dp))
            val act = {
                when (rec.action) {
                    RecAction.RESUME_WORKOUT -> onResumeWorkout()
                    RecAction.START_WORKOUT -> onStartWorkout()
                    RecAction.OPEN_ACTIVITY -> onOpenActivity()
                    RecAction.OPEN_SCREEN -> onOpenScreen()
                    RecAction.OPEN_PERMISSIONS -> onOpenPermissions()
                    RecAction.OPEN_USAGE_ACCESS -> onOpenUsageAccess()
                }
            }
            SecondaryButton(rec.actionLabel, act)
        }
        Spacer(Modifier.height(24.dp))
    }
}
