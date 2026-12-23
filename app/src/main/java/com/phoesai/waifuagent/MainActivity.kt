package com.phoesai.waifuagent

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.phoesai.waifuagent.assist.LaunchAction
import com.phoesai.waifuagent.assist.WaifuIntents
import com.phoesai.waifuagent.data.db.WaifuDatabase
import com.phoesai.waifuagent.data.memory.ImageStore
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.reminders.ReminderScheduler
import com.phoesai.waifuagent.data.safety.SafetyPolicyRepository
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettingsRepository
import com.phoesai.waifuagent.data.sync.TursoSyncRepository
import com.phoesai.waifuagent.data.voice.SttManager
import com.phoesai.waifuagent.data.voice.TtsManager
import com.phoesai.waifuagent.ui.navigation.WaifuApp
import kotlinx.coroutines.flow.MutableStateFlow

/** Entry point: opens the 5-tab shell. Insets are handled inside [WaifuApp]. */
class MainActivity : ComponentActivity() {
    private lateinit var sttManager: SttManager
    private lateinit var ttsManager: TtsManager

    /** Waits here until [WaifuApp] takes it, once. */
    private val launchAction = MutableStateFlow<LaunchAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated activity still holds its old intent, which must not open the microphone again.
        if (savedInstanceState == null) launchAction.value = WaifuIntents.parse(intent)
        // The UI is always dark. The default "auto" style would draw dark icons on it whenever the
        // phone itself is in light mode.
        val darkBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBars, navigationBarStyle = darkBars)

        val settingsRepository = AppSettingsRepository(this)
        val secretStore = SecretStore(this)
        val database = WaifuDatabase.getInstance(applicationContext)
        val imageStore = ImageStore(applicationContext)
        val waifuRepository = WaifuRepository(database, imageStore)
        val tursoSync = TursoSyncRepository(applicationContext, database, secretStore)
        val reminderScheduler = ReminderScheduler(this)
        val safetyPolicy = SafetyPolicyRepository(this)
        sttManager = SttManager(this)
        ttsManager = TtsManager(this)
        setContent {
            WaifuApp(
                settingsRepository = settingsRepository,
                secretStore = secretStore,
                repository = waifuRepository,
                tursoSync = tursoSync,
                sttManager = sttManager,
                ttsManager = ttsManager,
                reminderScheduler = reminderScheduler,
                safetyPolicy = safetyPolicy,
                isAppInFront = { isInFront },
                launchAction = launchAction,
                onTakeLaunchAction = { launchAction.compareAndSet(it, null) },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        WaifuIntents.parse(intent)?.let { launchAction.value = it }
    }

    override fun onResume() {
        super.onResume()
        isInFront = true
    }

    override fun onPause() {
        isInFront = false
        super.onPause()
    }

    override fun onDestroy() {
        sttManager.release()
        ttsManager.shutdown()
        super.onDestroy()
    }

    private companion object {
        /** Shared by all instances, so an action that outlives one still gets the right answer. */
        @Volatile
        var isInFront = false
    }
}
