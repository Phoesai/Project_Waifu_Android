package com.phoesai.waifuagent.ui

import com.phoesai.waifuagent.data.proposals.WaifuTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolLabelsTest {

    @Test
    fun allWaifuToolsHaveNonBlankEnglishAndBurmeseLabels() {
        val allLabels = ToolLabels.all()
        assertEquals(WaifuTool.entries.size, allLabels.size)

        WaifuTool.entries.forEach { tool ->
            val label = ToolLabels.forTool(tool)
            assertEquals(tool.id, label.toolId)
            assertTrue("English label blank for ${tool.id}", label.english.isNotBlank())
            assertTrue("Burmese label blank for ${tool.id}", label.burmese.isNotBlank())
            assertTrue(
                "Expected Myanmar Unicode characters in Burmese label for ${tool.id}: ${label.burmese}",
                label.burmese.any { ch -> ch in '\u1000'..'\u109F' },
            )
        }
    }

    @Test
    fun forIdResolvesKnownToolsAndTrimsWhitespace() {
        val readScreen = ToolLabels.forId("  read_screen  ")
        assertEquals("read_screen", readScreen.toolId)
        assertEquals("Read Screen", readScreen.localized(preferBurmese = false))
        assertEquals(readScreen.burmese, readScreen.localized(preferBurmese = true))

        assertEquals("Clear Chat History", ToolLabels.labelFor("clear_chat_history"))
        assertEquals(
            ToolLabels.forTool(WaifuTool.WIPE_MEMORIES).burmese,
            ToolLabels.labelFor("wipe_non_l0_memories", preferBurmese = true),
        )
    }

    @Test
    fun unknownToolIdsUseHumanizedTitleCaseFallback() {
        assertEquals("Send Calendar Invite", ToolLabels.labelFor("send_calendar_invite"))
        assertEquals("Sync Notes", ToolLabels.labelFor("sync-notes"))
        assertEquals("Device Battery Level", ToolLabels.labelFor("device.battery.level"))
        assertEquals("Custom Action", ToolLabels.labelFor("CUSTOM_ACTION", preferBurmese = true))
    }

    @Test
    fun blankOrPunctuationOnlyIdsFallBackToUnknownTool() {
        assertEquals("Unknown Tool", ToolLabels.humanize(""))
        assertEquals("Unknown Tool", ToolLabels.humanize("   "))
        assertEquals("Unknown Tool", ToolLabels.humanize("___---"))
    }
}
