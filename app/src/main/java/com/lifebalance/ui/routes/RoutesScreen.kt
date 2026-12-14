package com.lifebalance.ui.routes

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifebalance.core.Dates
import com.lifebalance.core.Fmt
import com.lifebalance.data.db.Workout
import com.lifebalance.domain.NormPoint
import com.lifebalance.domain.WorkoutType
import com.lifebalance.ui.components.AppCard
import com.lifebalance.ui.components.EmptyState
import com.lifebalance.ui.components.PrimaryButton
import com.lifebalance.ui.components.SecondaryButton
import com.lifebalance.ui.components.icon
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType

@Composable
fun RoutesScreen(
    onStartWorkout: () -> Unit,
    onResumeWorkout: () -> Unit,
    onOpenRoute: (Long) -> Unit,
    vm: RoutesViewModel = hiltViewModel(),
) {
    val c = LbTheme.colors
    val ui by vm.state.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Spacer(Modifier.height(16.dp))
            Text("Маршруты", style = LbType.headlineL, color = c.text)
            Text("История твоих тренировок", style = LbType.body, color = c.textSecondary)
            Spacer(Modifier.height(16.dp))
            if (ui.recording) {
                AppCard(Modifier.fillMaxWidth(), elevated = true) {
                    Text("Запись идёт", style = LbType.headlineM, color = c.text)
                    Text("Вернись к карте, чтобы продолжить или завершить.", style = LbType.body, color = c.textSecondary)
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton("Вернуться к записи", onResumeWorkout, Modifier.fillMaxWidth())
                }
            } else {
                PrimaryButton("Начать тренировку", onStartWorkout, Modifier.fillMaxWidth())
            }
        }
        if (ui.loaded && ui.groups.isEmpty()) {
            item {
                EmptyState(
                    Icons.Rounded.Route, "Пока нет маршрутов",
                    "Запиши первую прогулку или поездку — маршрут появится здесь вместе с картой и скоростью.",
                )
            }
        }
        ui.groups.forEach { (group, list) ->
            item(key = "h_${group.name}") {
                Spacer(Modifier.height(10.dp))
                Text(group.title, style = LbType.caption, color = c.textSecondary)
            }
            items(list, key = { it.id }) { w -> RouteRow(w, vm, onOpenRoute) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun RouteRow(w: Workout, vm: RoutesViewModel, onOpen: (Long) -> Unit) {
    val c = LbTheme.colors
    val type = WorkoutType.from(w.type)
    val thumb by produceState<List<NormPoint>>(emptyList(), w.id) { value = vm.thumbnail(w.id) }
    AppCard(Modifier.fillMaxWidth(), onClick = { onOpen(w.id) }, contentPadding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(c.elevated)) { RouteThumbnail(thumb) }
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(type.icon, null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(type.label, style = LbType.body, color = c.text)
                }
                Text(
                    "${Fmt.dateMedium(Dates.toLocalDate(w.startTime))} · ${Fmt.timeOfDay(w.startTime)}",
                    style = LbType.caption, color = c.textSecondary,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${Fmt.km(w.distance)} км", style = LbType.bodyL, color = c.text)
                Text(Fmt.duration(w.movingTime), style = LbType.caption, color = c.textSecondary)
            }
        }
    }
}
