package com.lifebalance.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifebalance.BuildConfig
import com.lifebalance.core.Fmt
import com.lifebalance.data.prefs.ThemeMode
import com.lifebalance.ui.components.AppCard
import com.lifebalance.ui.components.LbTopBar
import com.lifebalance.ui.components.PrimaryButton
import com.lifebalance.ui.components.SecondaryButton
import com.lifebalance.ui.components.SegmentedControl
import com.lifebalance.ui.permissions.rememberPermissionState
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType

@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onOpenGoal: () -> Unit,
    onOpenPermissions: () -> Unit,
    vm: ProfileViewModel = hiltViewModel(),
) {
    val c = LbTheme.colors
    val s by vm.state.collectAsStateWithLifecycle()
    val perms = rememberPermissionState()
    val seedStatus by vm.seedStatus.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(s) {
        val cur = s ?: return@LaunchedEffect
        if (!loaded) {
            loaded = true
            name = cur.name
            height = cur.heightCm?.toString() ?: ""
            weight = cur.weightKg?.let { if (it % 1f == 0f) it.toInt().toString() else it.toString() } ?: ""
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        LbTopBar("Профиль", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppCard(Modifier.fillMaxWidth()) {
                Text("О тебе", style = LbType.caption, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        height, { height = it.filter(Char::isDigit).take(3) }, label = { Text("Рост, см") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
                    )
                    OutlinedTextField(
                        weight, { weight = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) }, label = { Text("Вес, кг") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Рост и вес необязательны — они нужны только для оценки расстояния и калорий.", style = LbType.label, color = c.muted)
                Spacer(Modifier.height(14.dp))
                SecondaryButton("Сохранить", { vm.save(name, height.toIntOrNull(), weight.toFloatOrNull()) })
            }

            AppCard(Modifier.fillMaxWidth(), onClick = onOpenGoal) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Цель на день", style = LbType.caption, color = c.textSecondary)
                        Text("${Fmt.int(s?.goal ?: 10_000)} шагов", style = LbType.headlineM, color = c.text)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = c.muted)
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Text("Тема", style = LbType.caption, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                SegmentedControl(
                    listOf("Системная", "Светлая", "Тёмная"),
                    when (s?.theme) { ThemeMode.LIGHT -> 1; ThemeMode.DARK -> 2; else -> 0 },
                    { vm.setTheme(ThemeMode.entries[it]) },
                )
            }

            AppCard(Modifier.fillMaxWidth(), onClick = onOpenPermissions) {
                Text("Разрешения", style = LbType.caption, color = c.textSecondary)
                Spacer(Modifier.height(10.dp))
                listOf(
                    "Физическая активность" to perms.activity,
                    "Геолокация" to perms.location,
                    "Доступ к статистике" to perms.usage,
                    "Уведомления" to perms.notifications,
                ).forEach { (t, ok) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t, style = LbType.body, color = c.text, modifier = Modifier.weight(1f))
                        Text(if (ok) "включено" else "выключено", style = LbType.caption, color = if (ok) c.textSecondary else c.muted)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Нажми, чтобы настроить", style = LbType.label, color = c.muted)
            }

            if (BuildConfig.DEBUG) {
                AppCard(Modifier.fillMaxWidth(), elevated = true) {
                    Text("Debug", style = LbType.caption, color = c.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Заполнить тестовыми данными", { vm.seedDebug() })
                    seedStatus?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = LbType.caption, color = c.textSecondary)
                    }
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Text("Данные", style = LbType.caption, color = c.textSecondary)
                Spacer(Modifier.height(6.dp))
                Text("Шаги, маршруты, экранное время и настройки хранятся только на этом устройстве.", style = LbType.body, color = c.textSecondary)
                Spacer(Modifier.height(14.dp))
                SecondaryButton("Удалить все данные", { confirmClear = true })
            }
            Text("Life Balance ${BuildConfig.VERSION_NAME}", style = LbType.label, color = c.muted)
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Удалить все данные?") },
            text = { Text("Шаги, маршруты, кэш экранного времени и настройки будут стёрты. Это нельзя отменить.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; vm.clearAll { name = ""; height = ""; weight = "" } }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Отмена") } },
        )
    }
}
