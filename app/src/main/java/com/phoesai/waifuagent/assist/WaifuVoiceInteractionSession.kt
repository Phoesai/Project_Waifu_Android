package com.phoesai.waifuagent.assist

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.util.Log
import android.widget.Toast
import com.phoesai.waifuagent.ui.navigation.AppTab

/** Opens the chat with push-to-talk and closes. The session itself has no UI and reads nothing. */
class WaifuVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

    override fun onPrepareShow(args: Bundle?, showFlags: Int) {
        super.onPrepareShow(args, showFlags)
        setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        try {
            context.startActivity(WaifuIntents.buildMainIntent(context, AppTab.CHAT, triggerVoice = true))
        } catch (e: RuntimeException) { // some systems reject activity starts with a SecurityException
            Log.e("WaifuVoiceSession", "Could not open the chat (${e.javaClass.simpleName})")
            Toast.makeText(context, "Android did not let Project Waifu open.", Toast.LENGTH_LONG).show()
        }
        hide()
    }

    // Screens are only read through "Read Screen Once" in TOOLS, which checks the blocklist, so anything
    // the system still delivers is dropped unread. The AssistState variant (Android 10+) ends up here as well.
    @Deprecated("Deprecated in Java")
    override fun onHandleAssist(data: Bundle?, structure: AssistStructure?, content: AssistContent?) = Unit

    override fun onHandleScreenshot(screenshot: Bitmap?) = Unit
}
