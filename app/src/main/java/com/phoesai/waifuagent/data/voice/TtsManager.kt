package com.phoesai.waifuagent.data.voice

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.phoesai.waifuagent.data.settings.VoiceLanguage
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local Android text-to-speech. Call from the main thread; engine callbacks are posted back to it.
 *
 * [state] only becomes [TtsState.Speaking] once the engine reports that audio really started.
 */
class TtsManager(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var engineReady = false
    private var engineGeneration = 0
    private var session = 0L // callbacks from an older speak() are ignored
    private var restartOnRefresh = false
    private var released = false

    private val _availability = MutableStateFlow(sameForAll(TtsAvailability.Initializing))
    val availability: StateFlow<Map<VoiceLanguage, TtsAvailability>> = _availability.asStateFlow()

    private val _state = MutableStateFlow<TtsState>(TtsState.Idle)
    val state: StateFlow<TtsState> = _state.asStateFlow()

    init {
        startEngine()
    }

    private fun startEngine() {
        val generation = ++engineGeneration
        engineReady = false
        restartOnRefresh = false
        _availability.value = sameForAll(TtsAvailability.Initializing)
        // Without an engine the listener can fire inside the constructor, before `engine` is set.
        engine = TextToSpeech(appContext) { status ->
            mainHandler.post { onEngineInit(generation, status) }
        }
    }

    private fun onEngineInit(generation: Int, status: Int) {
        if (released || generation != engineGeneration) return
        val tts = engine
        if (status != TextToSpeech.SUCCESS || tts == null) {
            Log.w(TAG, "TextToSpeech init failed (status $status)")
            _availability.value = sameForAll(
                TtsAvailability.Unavailable("No working text-to-speech engine was found on this phone."),
            )
            return
        }
        tts.setOnUtteranceProgressListener(progressListener)
        engineReady = true
        evaluateAll(tts)
    }

    /** Re-checks the engine, e.g. after the user comes back from installing a voice. */
    fun refreshAvailability() {
        if (released || _state.value is TtsState.Speaking) return
        val tts = engine
        when {
            tts != null && engineReady && !restartOnRefresh -> evaluateAll(tts)
            engineReady || _availability.value.values.any { it is TtsAvailability.Unavailable } -> restartEngine()
        }
    }

    private fun restartEngine() {
        session++
        engine?.shutdown()
        engine = null
        startEngine()
    }

    private fun evaluateAll(tts: TextToSpeech) {
        _availability.value = VoiceLanguage.entries.associateWith { selectVoice(tts, it) }
    }

    /** Selects [language] and reports what the engine answered. Nothing is assumed to be installed. */
    private fun selectVoice(tts: TextToSpeech, language: VoiceLanguage): TtsAvailability =
        try {
            when (tts.setLanguage(Locale.forLanguageTag(language.tag))) {
                TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED ->
                    TtsAvailability.MissingVoiceData(language.tag)
                else -> {
                    // Some engines accept a language whose voice is listed but not downloaded.
                    val voice = tts.voice
                    val notInstalled =
                        voice?.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
                    if (notInstalled && !voice.isNetworkConnectionRequired) {
                        TtsAvailability.MissingVoiceData(language.tag)
                    } else {
                        TtsAvailability.Ready(language.tag)
                    }
                }
            }
        } catch (e: RuntimeException) {
            Log.e(TAG, "Voice check failed for ${language.tag} (${e.javaClass.simpleName})")
            TtsAvailability.Unavailable("The text-to-speech engine failed: ${e.message ?: e.javaClass.simpleName}")
        }

    /** Returns false, with [state] set to the reason, when nothing could be queued. */
    fun speak(messageId: String, markdown: String, persona: WaifuPersona, preferred: VoiceLanguage): Boolean {
        if (released) return false
        stop()
        val text = cleanTextForTts(markdown)
        if (text.none { it.isLetterOrDigit() }) return failed("There is no text to read aloud.")
        val tts = engine
        if (tts == null || !engineReady) {
            val reason = _availability.value.values.firstNotNullOfOrNull { it as? TtsAvailability.Unavailable }
            return failed(reason?.message ?: "The voice engine is still starting. Try again in a moment.")
        }

        val language = speechLanguageFor(text, preferred)
        val voice = selectVoice(tts, language)
        _availability.value = _availability.value + (language to voice)
        when (voice) {
            is TtsAvailability.Ready -> Unit
            is TtsAvailability.Unavailable -> return failed(voice.message)
            else -> return failed("The ${language.tag} voice is not installed, so this reply cannot be read aloud.")
        }

        tts.setPitch(persona.voicePitch)
        tts.setSpeechRate(persona.voiceRate)
        val id = ++session
        val chunks = splitForTts(text, TextToSpeech.getMaxSpeechInputLength() - 1)
        chunks.forEachIndexed { index, chunk ->
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utterance = Utterance(id, isLast = index == chunks.lastIndex, messageId)
            if (tts.speak(chunk, queueMode, null, utterance.encode()) != TextToSpeech.SUCCESS) {
                restartEngine() // usually a dropped service connection, which never recovers by itself
                return failed("The voice engine did not accept the text and is restarting. Please try again.")
            }
        }
        return true
    }

    fun stop() {
        session++
        engine?.stop()
        _state.value = TtsState.Idle
    }

    fun dismissError() {
        if (_state.value is TtsState.Error) _state.value = TtsState.Idle
    }

    fun shutdown() {
        released = true
        session++
        engineGeneration++
        mainHandler.removeCallbacksAndMessages(null)
        engine?.stop()
        engine?.shutdown()
        engine = null
        engineReady = false
        _state.value = TtsState.Idle
    }

    fun installVoiceIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)

    /** Opens the engine's voice installer, or Android's TTS settings. Returns an error message or null. */
    fun openVoiceInstaller(context: Context): String? {
        for (intent in listOf(installVoiceIntent(), Intent(TTS_SETTINGS_ACTION))) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                restartOnRefresh = true
                return null
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "No screen handles ${intent.action}")
            } catch (e: SecurityException) {
                Log.w(TAG, "Not allowed to open ${intent.action}")
            }
        }
        return "No voice installer was found. Install \"Speech Recognition & Synthesis\" from Google first."
    }

    private fun failed(message: String): Boolean {
        _state.value = TtsState.Error(message)
        return false
    }

    /** Runs [block] on the main thread if [utteranceId] still belongs to the current speak() call. */
    private fun onCurrent(utteranceId: String?, block: (Utterance) -> Unit) {
        val utterance = Utterance.decode(utteranceId) ?: return
        mainHandler.post { if (!released && utterance.session == session) block(utterance) }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) =
            onCurrent(utteranceId) { _state.value = TtsState.Speaking(it.messageId) }

        override fun onDone(utteranceId: String?) =
            onCurrent(utteranceId) { if (it.isLast) _state.value = TtsState.Idle }

        override fun onStop(utteranceId: String?, interrupted: Boolean) =
            onCurrent(utteranceId) { _state.value = TtsState.Idle }

        @Deprecated("Replaced by onError(String, Int), but still abstract")
        override fun onError(utteranceId: String?) = onError(utteranceId, TextToSpeech.ERROR)

        override fun onError(utteranceId: String?, errorCode: Int) = onCurrent(utteranceId) {
            Log.w(TAG, "TTS error $errorCode")
            stop() // drops the remaining chunks
            failed(errorMessage(errorCode))
        }
    }

    private data class Utterance(val session: Long, val isLast: Boolean, val messageId: String) {
        fun encode() = "$session|$isLast|$messageId"

        companion object {
            fun decode(raw: String?): Utterance? {
                val parts = raw?.split('|', limit = 3)?.takeIf { it.size == 3 } ?: return null
                return Utterance(parts[0].toLongOrNull() ?: return null, parts[1].toBoolean(), parts[2])
            }
        }
    }

    private companion object {
        const val TAG = "TtsManager"
        const val TTS_SETTINGS_ACTION = "com.android.settings.TTS_SETTINGS"

        fun sameForAll(value: TtsAvailability): Map<VoiceLanguage, TtsAvailability> =
            VoiceLanguage.entries.associateWith { value }

        fun errorMessage(code: Int): String = when (code) {
            TextToSpeech.ERROR_NETWORK, TextToSpeech.ERROR_NETWORK_TIMEOUT ->
                "This voice needs a network connection."
            TextToSpeech.ERROR_NOT_INSTALLED_YET -> "The voice is still downloading. Try again later."
            TextToSpeech.ERROR_OUTPUT -> "The phone could not play the audio."
            TextToSpeech.ERROR_INVALID_REQUEST -> "The voice engine could not read this text."
            else -> "The voice engine failed while speaking (error $code)."
        }
    }
}
