package com.phoesai.waifuagent.assist

import android.app.Activity
import android.os.Bundle
import com.phoesai.waifuagent.ui.navigation.AppTab

/** Receives VOICE_ASSIST / ASSIST and hands over to the chat. It never shows anything itself. */
class AssistActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(WaifuIntents.buildMainIntent(this, AppTab.CHAT, triggerVoice = true))
        finish()
    }
}
