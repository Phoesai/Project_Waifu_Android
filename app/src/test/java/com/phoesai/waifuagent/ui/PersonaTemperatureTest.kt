package com.phoesai.waifuagent.ui

import com.phoesai.waifuagent.ui.theme.WaifuPersona
import org.junit.Assert.assertEquals
import org.junit.Test

class PersonaTemperatureTest {

    @Test
    fun personaTemperaturesMatchAlignedTargets() {
        assertEquals(0.7f, WaifuPersona.ALICE.temperature, 0.0001f)
        assertEquals(0.3f, WaifuPersona.ZERO_TWO.temperature, 0.0001f)
        assertEquals(0.4f, WaifuPersona.MIKASA.temperature, 0.0001f)
    }
}
