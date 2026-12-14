package com.lifebalance

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.lifebalance.data.sleep.SleepReminderWorker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.lifebalance.data.prefs.SettingsRepository
import com.lifebalance.data.prefs.UserSettings
import com.lifebalance.data.steps.StepRepository
import com.lifebalance.ui.navigation.LifeBalanceNav
import com.lifebalance.ui.theme.LifeBalanceTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var steps: StepRepository
    @Inject lateinit var settings: SettingsRepository

    private var openRecord by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openRecord = intent?.getBooleanExtra(EXTRA_OPEN_RECORD, false) == true
        lifecycleScope.launch {
            val st = settings.settings.first()
            SleepReminderWorker.schedule(this@MainActivity, st.bedtimeMin, st.sleepReminder)
        }
        setContent {
            val s by settings.settings.collectAsStateWithLifecycle(initialValue = UserSettings())
            LifeBalanceTheme(mode = s.theme) {
                LifeBalanceNav(
                    openRecordRequest = openRecord,
                    onOpenRecordConsumed = { openRecord = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_RECORD, false)) openRecord = true
    }

    override fun onStart() {
        super.onStart()
        steps.startListening()
    }

    override fun onResume() {
        super.onResume()
        steps.refreshRegistration()
    }

    override fun onStop() {
        steps.stopListening()
        super.onStop()
    }

    companion object {
        const val EXTRA_OPEN_RECORD = "open_record"
    }
}
