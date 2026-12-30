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

        val app = WaifuApplication.from(this)
        sttManager = SttManager(this)
        ttsManager = TtsManager(this)
        setContent {
            WaifuApp(
                settingsRepository = app.settingsRepository,
                secretStore = app.secretStore,
                repository = app.repository,
                tursoSync = app.tursoSync,
                sttManager = sttManager,
                ttsManager = ttsManager,
                reminderScheduler = app.reminderScheduler,
                safetyPolicy = app.safetyPolicy,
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
