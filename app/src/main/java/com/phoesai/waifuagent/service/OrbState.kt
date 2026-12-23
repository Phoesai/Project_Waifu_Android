package com.phoesai.waifuagent.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class OrbRuntimeState(val isRunning: Boolean = false, val lastError: String? = null)

/**
 * What [FloatingOrbService] is really doing. It lives in the same process as the service, so if that
 * process dies this starts again as "not running".
 */
object OrbState {
    private val _state = MutableStateFlow(OrbRuntimeState())
    val state: StateFlow<OrbRuntimeState> = _state.asStateFlow()

    /** Only call once the orb window has really been added. */
    internal fun onStarted() {
        _state.value = OrbRuntimeState(isRunning = true)
    }

    internal fun onStopped() = _state.update { it.copy(isRunning = false) }

    internal fun onError(message: String?) = _state.update { it.copy(lastError = message) }
}
