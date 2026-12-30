package com.phoesai.waifuagent.service

import com.phoesai.waifuagent.ui.components.AICoreState
import com.phoesai.waifuagent.ui.components.toFloatingCubeHudState
import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingCubeHudStateTest {

    @Test
    fun talkingMapsToListeningAndTakesHighestPrecedence() {
        assertEquals(
            FloatingCubeHudState.LISTENING,
            resolveFloatingCubeHudState(talking = true, needCount = 0, count = 0),
        )
        assertEquals(
            FloatingCubeHudState.LISTENING,
            resolveFloatingCubeHudState(talking = true, needCount = 2, count = 5),
        )
        assertEquals(
            FloatingCubeHudState.LISTENING,
            resolveFloatingCubeHudState(talking = true, needCount = -1, count = -3),
        )
    }

    @Test
    fun needCountPositiveMapsToSpeakingOverCount() {
        assertEquals(
            FloatingCubeHudState.SPEAKING,
            resolveFloatingCubeHudState(talking = false, needCount = 1, count = 0),
        )
        assertEquals(
            FloatingCubeHudState.SPEAKING,
            resolveFloatingCubeHudState(talking = false, needCount = 3, count = 10),
        )
        assertEquals(
            FloatingCubeHudState.SPEAKING,
            resolveFloatingCubeHudState(talking = false, needCount = 1, count = -2),
        )
    }

    @Test
    fun countPositiveMapsToThinkingWhenNotTalkingAndNeedCountNotPositive() {
        assertEquals(
            FloatingCubeHudState.THINKING,
            resolveFloatingCubeHudState(talking = false, needCount = 0, count = 1),
        )
        assertEquals(
            FloatingCubeHudState.THINKING,
            resolveFloatingCubeHudState(talking = false, needCount = -4, count = 2),
        )
    }

    @Test
    fun zeroAndNegativeCountsDefaultToStandby() {
        assertEquals(
            FloatingCubeHudState.STANDBY,
            resolveFloatingCubeHudState(talking = false, needCount = 0, count = 0),
        )
        assertEquals(
            FloatingCubeHudState.STANDBY,
            resolveFloatingCubeHudState(talking = false, needCount = -1, count = 0),
        )
        assertEquals(
            FloatingCubeHudState.STANDBY,
            resolveFloatingCubeHudState(talking = false, needCount = 0, count = -5),
        )
        assertEquals(
            FloatingCubeHudState.STANDBY,
            resolveFloatingCubeHudState(talking = false, needCount = -1, count = -2),
        )
    }

    @Test
    fun mapsToHologramStateOneToOne() {
        assertEquals(HologramState.STANDBY, FloatingCubeHudState.STANDBY.toHologramState())
        assertEquals(HologramState.LISTENING, FloatingCubeHudState.LISTENING.toHologramState())
        assertEquals(HologramState.THINKING, FloatingCubeHudState.THINKING.toHologramState())
        assertEquals(HologramState.SPEAKING, FloatingCubeHudState.SPEAKING.toHologramState())
    }

    @Test
    fun orbStateUpdateFromSignalsAppliesHonestMapping() {
        try {
            assertEquals(FloatingCubeHudState.LISTENING, OrbState.updateFromSignals(true, 2, 3))
            assertEquals(HologramState.LISTENING, OrbState.state.value.hologramState)

            assertEquals(FloatingCubeHudState.SPEAKING, OrbState.updateFromSignals(false, 1, 3))
            assertEquals(HologramState.SPEAKING, OrbState.state.value.hologramState)

            assertEquals(FloatingCubeHudState.THINKING, OrbState.updateFromSignals(false, 0, 2))
            assertEquals(HologramState.THINKING, OrbState.state.value.hologramState)

            assertEquals(FloatingCubeHudState.STANDBY, OrbState.updateFromSignals(false, 0, 0))
            assertEquals(HologramState.STANDBY, OrbState.state.value.hologramState)
        } finally {
            OrbState.setHologramState(HologramState.STANDBY)
        }
    }

    @Test
    fun aiCoreStateMapsCompatiblyToFloatingCubeHudState() {
        assertEquals(FloatingCubeHudState.LISTENING, AICoreState.LISTENING.toFloatingCubeHudState())
        assertEquals(FloatingCubeHudState.SPEAKING, AICoreState.SPEAKING.toFloatingCubeHudState())
        assertEquals(FloatingCubeHudState.THINKING, AICoreState.THINKING.toFloatingCubeHudState())
        assertEquals(FloatingCubeHudState.THINKING, AICoreState.EXECUTING.toFloatingCubeHudState())
        assertEquals(FloatingCubeHudState.STANDBY, AICoreState.IDLE.toFloatingCubeHudState())
        assertEquals(FloatingCubeHudState.STANDBY, AICoreState.WAITING_APPROVAL.toFloatingCubeHudState())
        assertEquals(FloatingCubeHudState.STANDBY, AICoreState.SUCCESS.toFloatingCubeHudState())
        assertEquals(FloatingCubeHudState.STANDBY, AICoreState.ERROR.toFloatingCubeHudState())
    }
}
