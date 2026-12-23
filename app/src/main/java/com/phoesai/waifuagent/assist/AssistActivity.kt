package com.phoesai.waifuagent.assist

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import com.phoesai.waifuagent.ui.navigation.AppTab

/** Receives VOICE_ASSIST / ASSIST and hands over to the chat. It never shows anything itself. */
class AssistActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            startActivity(WaifuIntents.buildMainIntent(this, AppTab.CHAT, triggerVoice = true))
        } catch (e: RuntimeException) { // some systems block activity starts with a SecurityException
            Log.e("AssistActivity", "Could not open the chat (${e.javaClass.simpleName})")
            Toast.makeText(this, "Android did not let Project Waifu open.", Toast.LENGTH_LONG).show()
        }
        finish()
    }
}
