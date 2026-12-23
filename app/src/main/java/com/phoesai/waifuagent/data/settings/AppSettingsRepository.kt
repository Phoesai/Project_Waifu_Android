package com.phoesai.waifuagent.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.phoesai.waifuagent.data.ai.AiProvider
import com.phoesai.waifuagent.data.ai.validateModelId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoiceLanguage(val tag: String) {
    BURMESE("my-MM"),
    ENGLISH("en-US"),
}

/** Non-secret preferences; the defaults are the spec defaults. Secrets belong in SecretStore. */
data class AppSettings(
    val activePersonaId: String = "alice",
    val personaLocked: Boolean = false,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.BURMESE,
    val autoSpeak: Boolean = true,
    val timezone: String = "Asia/Yangon",
    /** Optional `:free` OpenRouter model slug override; blank uses the built-in default. */
    val openRouterModelOverride: String = "",
)

class AppSettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("waifu_settings", Context.MODE_PRIVATE)

    // Read up front so the first frame already has the saved persona's colours.
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /** Call from the main thread. */
    fun update(change: (AppSettings) -> AppSettings) {
        val next = change(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString(ACTIVE_PERSONA_ID, next.activePersonaId)
            .putBoolean(PERSONA_LOCKED, next.personaLocked)
            .putString(VOICE_LANGUAGE, next.voiceLanguage.tag)
            .putBoolean(AUTO_SPEAK, next.autoSpeak)
            .putString(TIMEZONE, next.timezone)
            .putString(OPENROUTER_MODEL_OVERRIDE, next.openRouterModelOverride.trim())
            .apply()
    }

    private fun load(): AppSettings {
        val defaults = AppSettings()
        val languageTag = prefs.getString(VOICE_LANGUAGE, null)
        val storedModel = prefs.getString(OPENROUTER_MODEL_OVERRIDE, null)?.trim().orEmpty()
        val safeModel = if (
            storedModel.isNotEmpty() &&
            storedModel.none { it.isWhitespace() } &&
            validateModelId(AiProvider.OPENROUTER, storedModel) == null
        ) {
            storedModel
        } else {
            ""
        }
        return AppSettings(
            activePersonaId = prefs.getString(ACTIVE_PERSONA_ID, null) ?: defaults.activePersonaId,
            personaLocked = prefs.getBoolean(PERSONA_LOCKED, defaults.personaLocked),
            voiceLanguage = VoiceLanguage.entries.firstOrNull { it.tag == languageTag } ?: defaults.voiceLanguage,
            autoSpeak = prefs.getBoolean(AUTO_SPEAK, defaults.autoSpeak),
            timezone = prefs.getString(TIMEZONE, null) ?: defaults.timezone,
            openRouterModelOverride = safeModel,
        )
    }

    private companion object {
        const val ACTIVE_PERSONA_ID = "active_persona_id"
        const val PERSONA_LOCKED = "persona_locked"
        const val VOICE_LANGUAGE = "voice_language"
        const val AUTO_SPEAK = "auto_speak"
        const val TIMEZONE = "timezone"
        const val OPENROUTER_MODEL_OVERRIDE = "openrouter_model_override"
    }
}
