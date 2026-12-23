package com.phoesai.waifuagent.assist

import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession

/**
 * Lets the user pick this app as the default digital assistant. It has no hotword detector and never
 * opens the microphone; the system uses it only to start a [WaifuVoiceInteractionSession].
 */
class WaifuVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        // Ask the system not to collect screen text or a screenshot for this assistant at all.
        setDisabledShowContext(
            VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT,
        )
    }
}
