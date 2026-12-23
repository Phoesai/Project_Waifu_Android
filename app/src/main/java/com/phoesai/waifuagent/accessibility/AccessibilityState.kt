package com.phoesai.waifuagent.accessibility

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AccessibilityRuntimeState(
    val isConnected: Boolean = false,
    /** Package name of the app in front. Kept in memory only: never logged, stored or synced. */
    val currentPackage: String? = null,
    val lastBlockedReason: String? = null,
    val lastError: String? = null,
    /** A read was asked for and is waiting for Master to switch apps. */
    val isReadPending: Boolean = false,
    /** The latest screen text. Memory only, until it is cleared, sent to Chat or the app closes. */
    val lastRead: ScreenReadResult.Success? = null,
)

/** What [WaifuAccessibilityService] is really doing in this process. */
object AccessibilityState {
    private val _state = MutableStateFlow(AccessibilityRuntimeState())
    val state: StateFlow<AccessibilityRuntimeState> = _state.asStateFlow()

    internal fun onConnected() = _state.update { it.copy(isConnected = true, lastError = null) }

    internal fun onDisconnected() = _state.update { it.copy(isConnected = false, currentPackage = null) }

    internal fun onAppChanged(packageName: String) = _state.update { it.copy(currentPackage = packageName) }

    internal fun onReadFinished(result: ScreenReadResult) = _state.update {
        it.copy(
            lastBlockedReason = (result as? ScreenReadResult.Blocked)?.reason,
            lastError = (result as? ScreenReadResult.Failed)?.message,
            lastRead = result as? ScreenReadResult.Success,
        )
    }

    /** False if a read is already waiting. Call from the main thread. */
    internal fun tryStartRead(): Boolean {
        if (_state.value.isReadPending) return false
        _state.update { it.copy(isReadPending = true, lastRead = null, lastBlockedReason = null, lastError = null) }
        return true
    }

    internal fun endRead() = _state.update { it.copy(isReadPending = false) }

    fun clearLastRead() = _state.update { it.copy(lastRead = null) }

    internal fun onError(message: String) = _state.update { it.copy(lastError = message) }
}
