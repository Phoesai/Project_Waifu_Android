package com.phoesai.waifuagent.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Honest runtime state for the Floating 3D Cube HUD (ported from My_AI_Waifu's HologramState).
 * Never shows fake telemetry — reflects only what the service/app is really doing.
 */
enum class HologramState(val label: String) {
    STANDBY("STANDBY"),
    LISTENING("LISTENING"),
    THINKING("THINKING"),
    SPEAKING("SPEAKING"),
}

/**
 * Honest state model for `FloatingCubeHud`, strictly derived from real runtime signals.
 */
enum class FloatingCubeHudState(val label: String) {
    STANDBY("STANDBY"),
    LISTENING("LISTENING"),
    THINKING("THINKING"),
    SPEAKING("SPEAKING");

    fun toHologramState(): HologramState = when (this) {
        STANDBY -> HologramState.STANDBY
        LISTENING -> HologramState.LISTENING
        THINKING -> HologramState.THINKING
        SPEAKING -> HologramState.SPEAKING
    }
}

/**
 * Resolves the honest [FloatingCubeHudState] strictly from real runtime signals with no fake or
 * simulated status:
 * - [talking] -> [FloatingCubeHudState.LISTENING]
 * - [needCount] > 0 -> [FloatingCubeHudState.SPEAKING]
 * - [count] > 0 -> [FloatingCubeHudState.THINKING]
 * - default -> [FloatingCubeHudState.STANDBY]
 */
fun resolveFloatingCubeHudState(
    talking: Boolean,
    needCount: Int,
    count: Int,
): FloatingCubeHudState = when {
    talking -> FloatingCubeHudState.LISTENING
    needCount > 0 -> FloatingCubeHudState.SPEAKING
    count > 0 -> FloatingCubeHudState.THINKING
    else -> FloatingCubeHudState.STANDBY
}

data class OrbRuntimeState(
    val isRunning: Boolean = false,
    val hologramState: HologramState = HologramState.STANDBY,
    val lastError: String? = null,
)

/**
 * What [FloatingOrbService] is really doing. It lives in the same process as the service, so if that
 * process dies this starts again as "not running".
 */
object OrbState {
    private val _state = MutableStateFlow(OrbRuntimeState())
    val state: StateFlow<OrbRuntimeState> = _state.asStateFlow()

    /** Only call once the orb window has really been added. */
    internal fun onStarted() {
        _state.value = OrbRuntimeState(isRunning = true, hologramState = HologramState.STANDBY)
    }

    internal fun onStopped() = _state.update {
        it.copy(isRunning = false, hologramState = HologramState.STANDBY)
    }

    internal fun onError(message: String?) = _state.update { it.copy(lastError = message) }

    /** Update the floating cube visual state from real runtime activity. */
    fun setHologramState(hologramState: HologramState) = _state.update {
        it.copy(hologramState = hologramState)
    }

    /** Resolves and applies the honest [FloatingCubeHudState] from real runtime signals. */
    fun updateFromSignals(
        talking: Boolean,
        needCount: Int,
        count: Int,
    ): FloatingCubeHudState {
        val mapped = resolveFloatingCubeHudState(
            talking = talking,
            needCount = needCount,
            count = count,
        )
        setHologramState(mapped.toHologramState())
        return mapped
    }
}
