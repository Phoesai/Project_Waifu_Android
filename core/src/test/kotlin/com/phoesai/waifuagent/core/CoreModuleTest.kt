package com.phoesai.waifuagent.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CoreModuleTest {

    @Test
    fun coreModuleNameMatchesExpectedIdentifier() {
        assertEquals("waifu-core", CoreModule.NAME)
    }
}
