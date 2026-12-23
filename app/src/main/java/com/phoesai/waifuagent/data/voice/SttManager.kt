package com.phoesai.waifuagent.data.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.phoesai.waifuagent.data.settings.VoiceLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground push-to-talk speech recognition. There is no wake word and no background listening:
 * the UI starts a session on a tap and cancels it as soon as the app leaves the screen.
 *
 * The caller must already hold RECORD_AUDIO. [SpeechRecognizer] only works on the main thread, so
 * every entry point hops there.
 */
class SttManager(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var session = 0L // callbacks from an older session are ignored
    private var stopRequested = false
    private var released = false

    private val _state = MutableStateFlow<SttState>(SttState.Idle)
    val state: StateFlow<SttState> = _state.asStateFlow()

    /** True while the current Burmese transcript contains Chinese characters. */
    private val _cjkDetected = MutableStateFlow(false)
    val cjkDetected: StateFlow<Boolean> = _cjkDetected.asStateFlow()

    private val finishTimeout = Runnable {
        Log.w(TAG, "Recognizer returned nothing after stopListening")
        fail(SttState.Error("The speech service did not return a result. Please try again."))
    }

    /** Whether a speech service exists. It says nothing about which languages that service supports. */
    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    /** [onFinal] receives the real transcript and whether it is suspicious Chinese text in Burmese mode. */
    fun start(language: VoiceLanguage, onFinal: (transcript: String, cjkDetected: Boolean) -> Unit) = onMain {
        if (released) return@onMain
        endSession()
        if (!isAvailable()) {
            _state.value = SttState.Unavailable(UNAVAILABLE_MESSAGE)
            return@onMain
        }
        val id = session
        try {
            val active = recognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also { recognizer = it }
            active.setRecognitionListener(SessionListener(id, language, onFinal))
            _state.value = SttState.Listening()
            active.startListening(recognitionIntent(language))
        } catch (e: RuntimeException) { // SecurityException, or a broken vendor speech service
            Log.e(TAG, "startListening failed (${e.javaClass.simpleName})")
            fail(SttState.Error("Could not start speech recognition: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    /** Ends recording and waits for the final transcript. A second call gives up and discards it. */
    fun stop() = onMain {
        if (_state.value !is SttState.Listening) return@onMain
        if (stopRequested) {
            cancelNow()
            return@onMain
        }
        stopRequested = true
        recognizer?.stopListening()
        mainHandler.postDelayed(finishTimeout, FINISH_TIMEOUT_MS)
    }

    /** Discards the current session without a transcript. */
    fun cancel() = onMain {
        if (_state.value is SttState.Listening) cancelNow()
    }

    fun dismissError() = onMain {
        if (_state.value !is SttState.Listening) _state.value = SttState.Idle
    }

    fun release() = onMain {
        released = true
        endSession()
        destroyRecognizer()
        _state.value = SttState.Idle
    }

    private fun cancelNow() {
        endSession()
        recognizer?.cancel()
        _state.value = SttState.Idle
    }

    private fun endSession() {
        session++
        stopRequested = false
        mainHandler.removeCallbacks(finishTimeout)
        _cjkDetected.value = false
    }

    private fun fail(next: SttState) {
        endSession()
        destroyRecognizer() // the next tap then starts from a clean service connection
        _state.value = next
    }

    private fun destroyRecognizer() {
        val old = recognizer ?: return
        recognizer = null
        old.destroy()
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    private fun recognitionIntent(language: VoiceLanguage) =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.tag)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)

    private inner class SessionListener(
        private val id: Long,
        private val language: VoiceLanguage,
        private val onFinal: (String, Boolean) -> Unit,
    ) : RecognitionListener {
        private val isCurrent get() = id == session && !released

        override fun onPartialResults(partialResults: Bundle?) {
            if (!isCurrent) return
            val text = transcriptOf(partialResults) ?: return
            _cjkDetected.value = isSuspicious(text)
            _state.value = SttState.Listening(text)
        }

        override fun onResults(results: Bundle?) {
            if (!isCurrent) return
            val text = transcriptOf(results)
            if (text == null) {
                fail(SttState.Error(errorMessage(SpeechRecognizer.ERROR_NO_MATCH, language)))
                return
            }
            endSession()
            val suspicious = isSuspicious(text)
            _cjkDetected.value = suspicious
            _state.value = SttState.Idle
            onFinal(text, suspicious)
        }

        override fun onError(error: Int) {
            if (!isCurrent) return
            Log.w(TAG, "Speech recognition error $error")
            fail(SttState.Error(errorMessage(error, language)))
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        private fun transcriptOf(bundle: Bundle?): String? =
            pickTranscript(bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty(), language)

        private fun isSuspicious(text: String) = language == VoiceLanguage.BURMESE && containsCjkScript(text)
    }

    companion object {
        private const val TAG = "SttManager"
        private const val FINISH_TIMEOUT_MS = 6_000L
        const val UNAVAILABLE_MESSAGE =
            "No speech recognition service was found. Install or enable the Google app " +
                "(Speech Recognition & Synthesis), then try again."

        internal fun errorMessage(code: Int, language: VoiceLanguage): String = when (code) {
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition timed out. Check your connection."
            SpeechRecognizer.ERROR_NETWORK -> "Speech recognition needs a network connection."
            SpeechRecognizer.ERROR_AUDIO -> "The microphone could not record. Another app may be using it."
            SpeechRecognizer.ERROR_SERVER -> "The speech server returned an error. Try again later."
            SpeechRecognizer.ERROR_CLIENT ->
                "The speech service rejected the request. Check the default voice input app in Android settings."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech was heard."
            SpeechRecognizer.ERROR_NO_MATCH -> "The speech was not understood. Please try again."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The speech service is busy. Try again in a moment."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Microphone permission is missing for this app or for the speech service."
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "Too many speech requests. Wait a moment and try again."
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "The speech service disconnected. Please try again."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
                "This phone's speech service does not support ${language.tag}."
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                "${language.tag} speech data is not downloaded yet. Add it in your voice input settings."
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> "The speech service cannot check language support."
            SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS ->
                "The speech service cannot report its language download."
            else -> "Speech recognition failed (error $code)."
        }
    }
}
