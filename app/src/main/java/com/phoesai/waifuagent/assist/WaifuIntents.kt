package com.phoesai.waifuagent.assist

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.phoesai.waifuagent.MainActivity
import com.phoesai.waifuagent.ui.navigation.AppTab

/** A request from outside the app's own UI (assistant, orb, notification) to open a tab. */
data class LaunchAction(
    val tab: AppTab,
    val triggerVoice: Boolean,
    private val receivedAt: Long = SystemClock.elapsedRealtime(),
) {
    /** False for an old request, e.g. one made on the lock screen long before the phone was unlocked. */
    fun isVoiceStillWanted(): Boolean =
        triggerVoice && SystemClock.elapsedRealtime() - receivedAt <= VOICE_REQUEST_MAX_AGE_MS

    private companion object {
        const val VOICE_REQUEST_MAX_AGE_MS = 30_000L
    }
}

object WaifuIntents {
    const val EXTRA_OPEN_TAB = "com.phoesai.waifuagent.extra.OPEN_TAB"
    const val EXTRA_TRIGGER_VOICE = "com.phoesai.waifuagent.extra.TRIGGER_VOICE"

    fun buildMainIntent(context: Context, tab: AppTab, triggerVoice: Boolean = false): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
            .putExtra(EXTRA_OPEN_TAB, tab.name)
            .putExtra(EXTRA_TRIGGER_VOICE, triggerVoice)

    /** Null for a normal launch, and when Recents replays the intent that first created the task. */
    fun parse(intent: Intent?): LaunchAction? {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        val tabName = intent.getStringExtra(EXTRA_OPEN_TAB) ?: return null
        val tab = AppTab.entries.firstOrNull { it.name == tabName } ?: return null
        return LaunchAction(tab, triggerVoice = intent.getBooleanExtra(EXTRA_TRIGGER_VOICE, false))
    }
}
