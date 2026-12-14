package com.lifebalance.ui.profile

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.lifebalance.data.DataRepository
import com.lifebalance.data.prefs.SettingsRepository
import com.lifebalance.data.prefs.ThemeMode
import com.lifebalance.data.prefs.UserSettings
import com.lifebalance.ui.permissions.Perms
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.coroutines.resume

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val data: DataRepository,
    private val fused: FusedLocationProviderClient,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {
    val state: StateFlow<UserSettings?> = settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _seedStatus = MutableStateFlow<String?>(null)
    val seedStatus: StateFlow<String?> = _seedStatus.asStateFlow()

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { settings.setTheme(mode) } }

    fun save(name: String, height: Int?, weight: Float?) {
        viewModelScope.launch { settings.setProfile(name, height?.takeIf { it in 80..250 }, weight?.takeIf { it in 20f..300f }) }
    }

    fun clearAll(done: () -> Unit) {
        viewModelScope.launch {
            data.clearAll()
            done()
        }
    }

    /** Debug: 5 случайных маршрутов в радиусе 2 км от текущей геолокации. */
    fun seedDebug() {
        viewModelScope.launch {
            _seedStatus.value = "Определяю геолокацию…"
            val loc = currentLocation()
            if (loc == null) {
                _seedStatus.value = "Нет геолокации: выдай разрешение и включи GPS"
                return@launch
            }
            data.seedDebug(loc.latitude, loc.longitude)
            _seedStatus.value = "Готово: 5 маршрутов рядом с тобой"
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(): Location? {
        if (!Perms.read(ctx).location) return null
        val last = suspendCancellableCoroutine<Location?> { c ->
            fused.lastLocation
                .addOnSuccessListener { if (c.isActive) c.resume(it) }
                .addOnFailureListener { if (c.isActive) c.resume(null) }
        }
        if (last != null) return last
        return withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine<Location?> { c ->
                val cts = CancellationTokenSource()
                c.invokeOnCancellation { cts.cancel() }
                fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                    .addOnSuccessListener { if (c.isActive) c.resume(it) }
                    .addOnFailureListener { if (c.isActive) c.resume(null) }
            }
        }
    }
}