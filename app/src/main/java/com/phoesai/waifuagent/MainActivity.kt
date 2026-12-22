package com.phoesai.waifuagent

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettingsRepository
import com.phoesai.waifuagent.ui.navigation.WaifuApp

/** Entry point: opens the 5-tab shell. Insets are handled inside [WaifuApp]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The UI is always dark. The default "auto" style would draw dark icons on it whenever the
        // phone itself is in light mode.
        val darkBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBars, navigationBarStyle = darkBars)

        val settingsRepository = AppSettingsRepository(this)
        val secretStore = SecretStore(this)
        setContent { WaifuApp(settingsRepository, secretStore) }
    }
}
