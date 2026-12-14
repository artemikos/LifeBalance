package com.lifebalance.ui.workout

import android.location.Location
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.flowWithLifecycle
import com.lifebalance.core.Dates
import com.lifebalance.core.Fmt
import com.lifebalance.domain.MarkerState
import com.lifebalance.domain.RecStatus
import com.lifebalance.domain.WorkoutType
import com.lifebalance.ui.components.AnimatedNumber
import com.lifebalance.ui.components.AppCard
import com.lifebalance.ui.components.LbTopBar
import com.lifebalance.ui.components.PermissionCard
import com.lifebalance.ui.components.PrimaryButton
import com.lifebalance.ui.components.icon
import com.lifebalance.ui.map.RouteMap
import com.lifebalance.ui.permissions.Perms
import com.lifebalance.ui.permissions.rememberPermissionState
import com.lifebalance.ui.permissions.rememberRuntimeRequester
import com.lifebalance.ui.routes.RouteDetailViewModel
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType
import kotlinx.coroutines.delay

// ---------- 1. выбор типа ----------

@Composable
fun TypePickerScreen(onBack: () -> Unit, onPick: (WorkoutType) -> Unit) {
    val c = LbTheme.colors
    Column(Modifier.fillMaxSize()) {
        LbTopBar("Тренировка", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp)) {
            Text("Как двигаешься сегодня?", style = LbType.headlineL, color = c.text)
            Spacer(Modifier.height(4.dp))
            Text("Тип нужен для маркера на карте и фильтрации GPS.", style = LbType.body, color = c.textSecondary)
            Spacer(Modifier.height(24.dp))
            WorkoutType.entries.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { t ->
                        AppCard(Modifier.weight(1f), onClick = { onPick(t) }) {
                            Icon(t.icon, null, tint = c.text, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(28.dp))
                            Text(t.label, style = LbType.bodyL, color = c.text)
                        }
                    }
                }
            }
        }
    }
}

// ---------- 2. подготовка ----------

private enum class GpsStatus(val text: String) {
    SEARCHING("Ищу сигнал…"), WEAK("Слабый сигнал"), GOOD("Хороший сигнал"), EXCELLENT("Отличный сигнал"), NONE("Нет сигнала GPS")
}

@Composable
fun PrepareScreen(onBack: () -> Unit, onStarted: () -> Unit, vm: PrepareViewModel = hiltViewModel()) {
    val c = LbTheme.colors
    val perms = rememberPermissionState()
    var locGranted by remember(perms.location) { mutableStateOf(perms.location) }
    val ctx = LocalContext.current
    val request = rememberRuntimeRequester { ok -> locGranted = ok || Perms.read(ctx).location }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val notifRequest = rememberRuntimeRequester { }

    val loc by produceState<Location?>(null, locGranted) {
        if (locGranted) vm.updates().flowWithLifecycle(lifecycle, Lifecycle.State.STARTED).collect { value = it }
    }
    var timedOut by remember { mutableStateOf(false) }
    LaunchedEffect(locGranted) { if (locGranted) { delay(12_000); timedOut = true } }

    val status = when {
        loc == null && timedOut -> GpsStatus.NONE
        loc == null -> GpsStatus.SEARCHING
        loc!!.accuracy <= 10f -> GpsStatus.EXCELLENT
        loc!!.accuracy <= 25f -> GpsStatus.GOOD
        else -> GpsStatus.WEAK
    }

    Box(Modifier.fillMaxSize()) {
        RouteMap(
            Modifier.fillMaxSize(),
            marker = loc?.let { MarkerState(it.latitude, it.longitude, if (it.hasBearing()) it.bearing else null) },
            markerType = vm.type, follow = true,
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier.statusBarsPadding().padding(8.dp).clip(CircleShape).background(c.background.copy(alpha = 0.85f)),
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = c.text) }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.background)
                .navigationBarsPadding().padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(vm.type.icon, null, tint = c.text, modifier = Modifier.size(24.dp))
                Spacer(Modifier.size(10.dp))
                Text(vm.type.label, style = LbType.headlineM, color = c.text, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.LocationOn, null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(4.dp))
                Text(if (locGranted) status.text else "Нет доступа", style = LbType.caption, color = c.textSecondary)
            }
            Spacer(Modifier.height(16.dp))
            if (!locGranted) {
                PermissionCard(
                    Icons.Rounded.LocationOn, "Нужна точная геолокация",
                    "Чтобы рисовать маршрут, нужен доступ к точному местоположению. Запись идёт, пока приложение работает в фоне.",
                    "Разрешить", { request(Perms.LOCATION) },
                )
            } else {
                if (!perms.notifications && Perms.NOTIFICATIONS.isNotEmpty()) {
                    Text(
                        "Уведомления выключены: запись всё равно будет идти, но кнопок Пауза/Стоп в шторке не будет.",
                        style = LbType.caption, color = c.textSecondary,
                        modifier = Modifier.clickable { notifRequest(Perms.NOTIFICATIONS) },
                    )
                    Spacer(Modifier.height(12.dp))
                }
                PrimaryButton(
                    "Начать", { vm.start(); onStarted() }, Modifier.fillMaxWidth(),
                    enabled = status != GpsStatus.NONE || loc != null,
                )
                if (status == GpsStatus.NONE) {
                    Spacer(Modifier.height(8.dp))
                    Text("Выйди на открытое место и включи геолокацию на телефоне.", style = LbType.caption, color = c.textSecondary)
                }
            }
        }
    }
}

// ---------- 3. запись ----------

@Composable
fun RecordScreen(onBack: () -> Unit, onFinished: (Long?) -> Unit, vm: RecordViewModel = hiltViewModel()) {
    val c = LbTheme.colors
    val st by vm.state.collectAsStateWithLifecycle()
    val points by vm.points.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    var follow by remember { mutableStateOf(true) }
    var confirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.ensureRunning() }
    LaunchedEffect(Unit) { vm.finished.collect { onFinished(it) } }
    // запись не началась и не восстанавливается — выходим
    LaunchedEffect(st.status) {
        if (st.status == RecStatus.IDLE) {
            delay(3_000)
            if (vm.state.value.status == RecStatus.IDLE && !vm.hasUnfinished()) onBack()
        }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            RouteMap(
                Modifier.fillMaxSize(), points = points, gradient = false,
                marker = loc?.let { MarkerState(it.lat, it.lon, it.bearing) },
                markerType = st.type, follow = follow, showEnds = true,
            )
            IconButton(
                onClick = onBack,
                modifier = Modifier.statusBarsPadding().padding(8.dp).clip(CircleShape).background(c.background.copy(alpha = 0.85f)),
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Свернуть", tint = c.text) }
            IconButton(
                onClick = { follow = !follow },
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp).clip(CircleShape)
                    .background(c.background.copy(alpha = 0.85f)),
            ) { Icon(Icons.Rounded.MyLocation, "Следить", tint = if (follow) c.text else c.muted) }
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.surface)
                .navigationBarsPadding().padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Text(
                if (st.status == RecStatus.PAUSED) "Пауза" else st.type.label,
                style = LbType.caption, color = c.textSecondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            Text(
                Fmt.duration(st.movingTimeMs), style = LbType.display, color = c.text,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                Metric("Расстояние", Fmt.km(st.distanceM), "км", Modifier.weight(1f))
                Metric("Скорость", Fmt.speedKmh(st.speedMps), "км/ч", Modifier.weight(1f))
                Metric("Средняя", Fmt.speedKmh(st.avgSpeedMps), "км/ч", Modifier.weight(1f))
                Metric("Шаги", Fmt.int(st.steps), "", Modifier.weight(1f))
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val paused = st.status == RecStatus.PAUSED
                Box(
                    Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(22.dp)).background(c.accent)
                        .clickable { if (paused) vm.resume() else vm.pause() },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, tint = c.onAccent)
                        Spacer(Modifier.size(8.dp))
                        Text(if (paused) "Продолжить" else "Пауза", style = LbType.bodyL, color = c.onAccent)
                    }
                }
                Box(
                    Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(22.dp)).background(c.elevated)
                        .clickable { confirm = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Stop, null, tint = c.text)
                        Spacer(Modifier.size(8.dp))
                        Text("Завершить", style = LbType.bodyL, color = c.text)
                    }
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Завершить тренировку?") },
            text = { Text("Маршрут сохранится в истории. Если точек слишком мало, запись будет удалена.") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.finish() }) { Text("Завершить") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirm = false; vm.discard() }) { Text("Удалить запись") }
                    TextButton(onClick = { confirm = false }) { Text("Продолжить") }
                }
            },
        )
    }
}

@Composable
private fun Metric(label: String, value: String, unit: String, modifier: Modifier) {
    val c = LbTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = LbType.bodyL.copy(fontFeatureSettings = "tnum"), color = c.text, maxLines = 1)
        Text(if (unit.isEmpty()) label else "$label, $unit", style = LbType.label, color = c.textSecondary, maxLines = 1)
    }
}

// ---------- 4. итог ----------

@Composable
fun SummaryScreen(onDone: () -> Unit, vm: RouteDetailViewModel = hiltViewModel()) {
    val c = LbTheme.colors
    val w by vm.workout.collectAsStateWithLifecycle()
    val points by vm.points.collectAsStateWithLifecycle()
    val draw = remember { Animatable(0f) }
    LaunchedEffect(points.size) {
        if (points.size >= 2) { draw.snapTo(0f); draw.animateTo(1f, tween(2400, easing = FastOutSlowInEasing)) }
    }
    val type = WorkoutType.from(w?.type)
    Column(Modifier.fillMaxSize().background(c.background)) {
        RouteMap(
            Modifier.weight(1f).fillMaxWidth(), points = points, drawFraction = draw.value, gradient = true,
            fitRoute = true, showEnds = true, markerType = type, fitPaddingDp = 40,
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.surface)
                .navigationBarsPadding().padding(20.dp),
        ) {
            val wk = w
            Text("Готово", style = LbType.caption, color = c.textSecondary)
            Text(
                wk?.let { "${type.label} · ${Fmt.dateShort(Dates.toLocalDate(it.startTime))}, ${Fmt.timeOfDay(it.startTime)}" } ?: "",
                style = LbType.headlineM, color = c.text,
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                SummaryNumber("Дистанция, км", (wk?.distance ?: 0.0).toFloat() / 1000f, { Fmt.km(it * 1000.0) }, Modifier.weight(1f))
                SummaryNumber("Время", ((wk?.movingTime ?: 0L) / 1000f), { Fmt.duration((it * 1000).toLong()) }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                SummaryNumber("Средняя, км/ч", ((wk?.avgSpeed ?: 0.0) * 3.6).toFloat(), { String.format(java.util.Locale("ru"), "%.1f", it) }, Modifier.weight(1f))
                SummaryNumber("Макс., км/ч", ((wk?.maxSpeed ?: 0.0) * 3.6).toFloat(), { String.format(java.util.Locale("ru"), "%.1f", it) }, Modifier.weight(1f))
                SummaryNumber("Шаги", (wk?.steps ?: 0).toFloat(), { Fmt.int(it.toInt()) }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton("Готово", onDone, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SummaryNumber(label: String, value: Float, format: (Float) -> String, modifier: Modifier) {
    val c = LbTheme.colors
    Column(modifier) {
        AnimatedNumber(value, format, LbType.numberM, c.text)
        Text(label, style = LbType.label, color = c.textSecondary)
    }
}
