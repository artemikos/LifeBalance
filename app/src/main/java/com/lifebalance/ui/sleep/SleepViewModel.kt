package com.lifebalance.ui.sleep

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifebalance.core.Dates
import com.lifebalance.data.db.SleepNight
import com.lifebalance.data.prefs.SettingsRepository
import com.lifebalance.data.prefs.UserSettings
import com.lifebalance.data.sleep.SleepReminderWorker
import com.lifebalance.data.sleep.SleepRepository
import com.lifebalance.ui.permissions.Perms
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SleepUi(
    val granted: Boolean = false,
    val loading: Boolean = false,
    val nights: List<SleepNight> = emptyList(),   // новые сверху
    val settings: UserSettings = UserSettings(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SleepViewModel @Inject constructor(
    private val repo: SleepRepository,
    private val settings: SettingsRepository,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    private val loading = MutableStateFlow(false)
    private val granted = MutableStateFlow(Perms.usageGranted(ctx))

    private val nights = Dates.ticker().flatMapLatest { d -> repo.observeRange(d.minusDays(29), d) }

    val state: StateFlow<SleepUi> = combine(nights, settings.settings, loading, granted) { n, s, l, g ->
        SleepUi(granted = g, loading = l, nights = n, settings = s)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SleepUi(granted = Perms.usageGranted(ctx)))

    fun refresh() {
        granted.value = Perms.usageGranted(ctx)
        if (!granted.value) return
        viewModelScope.launch {
            loading.value = true
            try { repo.refresh(8) } finally { loading.value = false }
        }
    }

    fun setBedtimeTarget(minutes: Int) {
        viewModelScope.launch {
            settings.setBedtimeTarget(minutes)
            SleepReminderWorker.schedule(ctx, minutes, state.value.settings.sleepReminder)
        }
    }

    fun setReminder(on: Boolean) {
        viewModelScope.launch {
            settings.setSleepReminder(on)
            SleepReminderWorker.schedule(ctx, state.value.settings.bedtimeMin, on)
        }
    }

    fun editNight(date: String, bedtime: Long, wake: Long) {
        viewModelScope.launch { repo.setManual(date, bedtime, wake) }
    }
}
