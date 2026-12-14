package com.lifebalance.ui.permissions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lifebalance.ui.components.AppCard
import com.lifebalance.ui.components.LbTopBar
import com.lifebalance.ui.components.SecondaryButton
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment

@Composable
fun PermissionsScreen(onBack: () -> Unit, onOpenUsageAccess: () -> Unit) {
    val ctx = LocalContext.current
    val state = rememberPermissionState()
    var refresh by remember { mutableStateOf(0) }
    var deniedActivity by remember { mutableStateOf(false) }
    var deniedLocation by remember { mutableStateOf(false) }
    var deniedNotif by remember { mutableStateOf(false) }

    val reqActivity = rememberRuntimeRequester { ok -> deniedActivity = !ok; refresh++ }
    val reqLocation = rememberRuntimeRequester { ok -> deniedLocation = !ok; refresh++ }
    val reqNotif = rememberRuntimeRequester { ok -> deniedNotif = !ok; refresh++ }
    val live = remember(state, refresh) { Perms.read(ctx) }

    Column(Modifier.fillMaxSize()) {
        LbTopBar("Разрешения", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PermRow(
                Icons.Rounded.DirectionsWalk, "Физическая активность",
                "Нужна для счётчика шагов.", live.activity,
                if (deniedActivity) "Открыть настройки" else "Разрешить",
            ) { if (deniedActivity) Perms.openAppSettings(ctx) else reqActivity(Perms.ACTIVITY) }

            PermRow(
                Icons.Rounded.LocationOn, "Геолокация",
                "Нужна точная геолокация, чтобы записывать маршрут тренировки.", live.location,
                if (deniedLocation) "Открыть настройки" else "Разрешить",
            ) { if (deniedLocation) Perms.openAppSettings(ctx) else reqLocation(Perms.LOCATION) }

            PermRow(
                Icons.Rounded.Smartphone, "Доступ к статистике использования",
                "Выдаётся вручную в системных настройках. Нужен для экранного времени.", live.usage, "Настроить",
            ) { onOpenUsageAccess() }

            PermRow(
                Icons.Rounded.Notifications, "Уведомления",
                "Показывают запись тренировки с кнопками Пауза и Стоп.", live.notifications,
                if (deniedNotif) "Открыть настройки" else "Разрешить",
            ) { if (deniedNotif) Perms.openAppSettings(ctx) else reqNotif(Perms.NOTIFICATIONS) }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PermRow(icon: ImageVector, title: String, text: String, granted: Boolean, action: String, onClick: () -> Unit) {
    val c = LbTheme.colors
    AppCard(Modifier.fillMaxWidth(), elevated = !granted) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.size(12.dp))
            Text(title, style = LbType.bodyL, color = c.text, modifier = Modifier.weight(1f))
            Text(if (granted) "включено" else "выключено", style = LbType.caption, color = if (granted) c.textSecondary else c.muted)
        }
        Spacer(Modifier.height(8.dp))
        Text(text, style = LbType.body, color = c.textSecondary)
        if (!granted) {
            Spacer(Modifier.height(14.dp))
            SecondaryButton(action, onClick)
        }
    }
}
