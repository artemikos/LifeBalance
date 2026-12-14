package com.lifebalance.ui.routes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifebalance.core.Dates
import com.lifebalance.core.Fmt
import com.lifebalance.core.Geo
import com.lifebalance.domain.MarkerState
import com.lifebalance.domain.WorkoutType
import com.lifebalance.ui.components.AppCard
import com.lifebalance.ui.components.LineChart
import com.lifebalance.ui.components.StatTile
import com.lifebalance.ui.map.RouteMap
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min

@Composable
fun RouteDetailScreen(onBack: () -> Unit, vm: RouteDetailViewModel = hiltViewModel()) {
    val c = LbTheme.colors
    val w by vm.workout.collectAsStateWithLifecycle()
    val points by vm.points.collectAsStateWithLifecycle()
    val type = WorkoutType.from(w?.type)

    val speeds = remember(points) { Geo.smooth(Geo.downsample(points.map { it.speed * 3.6f }, 150)) }
    var selected by remember { mutableStateOf<Int?>(null) }
    val highlight = selected?.let { s ->
        if (points.isEmpty() || speeds.isEmpty()) null
        else points[(s.toFloat() / (speeds.size - 1).coerceAtLeast(1) * points.lastIndex).toInt().coerceIn(0, points.lastIndex)]
    }

    // ---- воспроизведение ----
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var scrubbing by remember { mutableStateOf(false) }
    val durationMs = remember(points) { (points.size * 60L).coerceIn(6_000L, 25_000L) }
    LaunchedEffect(playing, points) {
        if (!playing || points.size < 2) return@LaunchedEffect
        if (progress >= 1f) progress = 0f
        var last = withFrameNanos { it }
        while (playing && progress < 1f) {
            val now = withFrameNanos { it }
            if (!scrubbing) progress = min(1f, progress + (now - last) / 1_000_000f / durationMs)
            last = now
        }
        playing = false
    }
    val showPlay = playing || progress > 0f
    val playMarker = if (showPlay && points.size >= 2) {
        val pos = progress * points.lastIndex
        val i = floor(pos).toInt().coerceIn(0, points.lastIndex - 1)
        val f = (pos - i).coerceIn(0f, 1f)
        val a = points[i]
        val b = points[i + 1]
        MarkerState(Geo.lerp(a.lat, b.lat, f), Geo.lerp(a.lon, b.lon, f), Geo.bearing(a, b))
    } else null

    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Box(Modifier.weight(0.9f).fillMaxWidth()) {
            RouteMap(
                Modifier.fillMaxSize(), points = points, gradient = true, fitRoute = true, showEnds = true,
                highlight = highlight, marker = playMarker, markerType = type, smoothMarker = false,
            )
            IconButton(
                onClick = onBack,
                modifier = Modifier.statusBarsPadding().padding(8.dp).clip(CircleShape).background(c.background.copy(alpha = 0.85f)),
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = c.text) }
            IconButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp).clip(CircleShape)
                    .background(c.background.copy(alpha = 0.85f)),
            ) { Icon(Icons.Rounded.Delete, "Удалить", tint = c.text) }
        }

        Column(
            Modifier.weight(1.1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(c.surface).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
        ) {
            val wk = w
            Text(
                wk?.let { "${type.label} · ${Fmt.dateMedium(Dates.toLocalDate(it.startTime))}, ${Fmt.timeOfDay(it.startTime)}" } ?: "",
                style = LbType.headlineM, color = c.text,
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Дистанция", Fmt.km(wk?.distance ?: 0.0), "км", modifier = Modifier.weight(1f))
                StatTile("Время", Fmt.duration(wk?.movingTime ?: 0L), null, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Средняя", Fmt.speedKmh(wk?.avgSpeed ?: 0.0), "км/ч", modifier = Modifier.weight(1f))
                StatTile("Макс.", Fmt.speedKmh(wk?.maxSpeed ?: 0.0), "км/ч", modifier = Modifier.weight(1f))
                StatTile("Шаги", Fmt.int(wk?.steps ?: 0), null, modifier = Modifier.weight(1f))
            }

            Spacer(Modifier.height(16.dp))
            AppCard(Modifier.fillMaxWidth(), elevated = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Скорость", style = LbType.caption, color = c.textSecondary, modifier = Modifier.weight(1f))
                    val s = selected?.let { speeds.getOrNull(it) }
                    Text(
                        if (s != null) String.format(Locale("ru"), "%.1f км/ч", s) else "коснись графика",
                        style = LbType.caption, color = if (s != null) c.text else c.muted,
                    )
                }
                Spacer(Modifier.height(8.dp))
                LineChart(speeds, selected = selected, onSelect = { selected = it })
            }

            Spacer(Modifier.height(16.dp))
            AppCard(Modifier.fillMaxWidth(), elevated = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { playing = !playing },
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(c.accent),
                    ) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Воспроизвести", tint = c.onAccent) }
                    Spacer(Modifier.size(12.dp))
                    Slider(
                        value = progress,
                        onValueChange = { scrubbing = true; progress = it },
                        onValueChangeFinished = { scrubbing = false },
                        colors = SliderDefaults.colors(
                            thumbColor = c.text, activeTrackColor = c.textSecondary, inactiveTrackColor = c.divider,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить маршрут?") },
            text = { Text("Маршрут и все его точки будут удалены без возможности восстановления.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}
