package com.phoesai.waifuagent.core

import com.phoesai.waifuagent.core.ai.ContextBudgetAssembler
import com.phoesai.waifuagent.core.ai.ContextBudgetConfig
import com.phoesai.waifuagent.core.ai.ContextMemoryEntry
import com.phoesai.waifuagent.core.ai.ContextMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextBudgetAssemblerTest {

    @Test
    fun defaultsMatchSpecBudgets() {
        assertEquals(8_000, ContextBudgetAssembler.DEFAULT_SYSTEM_BUDGET_CHARS)
        assertEquals(15_000, ContextBudgetAssembler.DEFAULT_PROMPT_BUDGET_CHARS)
        assertEquals(8, ContextBudgetAssembler.DEFAULT_MAX_HISTORY_MESSAGES)
        assertEquals(5, ContextBudgetAssembler.DEFAULT_MAX_ENTRIES_PER_LEVEL)
    }

    @Test
    fun l0InvariantsAreNeverDroppedUnderTightBudget() {
        val memories = listOf(
            ContextMemoryEntry(level = 0, title = "Safety", content = "Never leak API keys.", updatedAt = 1L),
            ContextMemoryEntry(level = 0, title = "Language", content = "Always use Myanmar Unicode.", updatedAt = 2L),
            ContextMemoryEntry(level = 4, title = "Note", content = "X".repeat(600), updatedAt = 3L),
            ContextMemoryEntry(level = 2, title = "Old", content = "Y".repeat(600), updatedAt = 4L),
        )

        val result = ContextBudgetAssembler.assemble(
            baseSystemPrompt = "P".repeat(500),
            memories = memories,
            pendingTasksSummary = "T".repeat(400),
            history = listOf(ContextMessage("user", "Hello")),
            config = ContextBudgetConfig(
                systemBudgetChars = 150,
                promptBudgetChars = 200,
                maxHistoryMessages = 8,
                maxEntriesPerLevel = 5,
            ),
        )

        assertEquals(2, result.l0PreservedCount)
        assertTrue(result.systemPrompt.contains("Never leak API keys."))
        assertTrue(result.systemPrompt.contains("Always use Myanmar Unicode."))
        assertTrue(result.systemPrompt.indexOf("Always use Myanmar Unicode.") < result.systemPrompt.indexOf("Never leak API keys."))
        assertEquals(2, result.droppedMemories)
        assertEquals(result.systemPrompt.length + result.history.sumOf { it.content.length }, result.totalChars)
    }

    @Test
    fun systemPromptRespectsDefault8000CapAndTotalPromptRespects15000Cap() {
        val memories = (1..20).map { i ->
            ContextMemoryEntry(
                level = (i % 4) + 1,
                title = "Mem $i",
                content = "m".repeat(500),
                updatedAt = i.toLong(),
            )
        }
        val history = (1..12).map { i ->
            ContextMessage(
                role = if (i % 2 == 0) "assistant" else "user",
                content = "msg-$i-" + "h".repeat(1_200),
            )
        }

        val result = ContextBudgetAssembler.assemble(
            baseSystemPrompt = "B".repeat(9_000),
            memories = memories,
            pendingTasksSummary = "T".repeat(2_000),
            history = history,
        )

        assertTrue(
            "Expected systemPrompt <= 8000, got ${result.systemPrompt.length}",
            result.systemPrompt.length <= ContextBudgetAssembler.DEFAULT_SYSTEM_BUDGET_CHARS,
        )
        assertTrue(
            "Expected totalChars <= 15000, got ${result.totalChars}",
            result.totalChars <= ContextBudgetAssembler.DEFAULT_PROMPT_BUDGET_CHARS,
        )
        assertEquals(
            result.systemPrompt.length + result.history.sumOf { it.content.length },
            result.totalChars,
        )
        assertTrue(result.droppedMemories > 0)
        assertTrue(result.droppedMessages > 0)
    }

    @Test
    fun enforcesPerLevelMemoryCapAndLevelPriorityOrder() {
        val memories = buildList {
            for (i in 1..7) {
                add(ContextMemoryEntry(level = 4, title = "L4-$i", content = "val$i", updatedAt = i.toLong()))
            }
            add(ContextMemoryEntry(level = 2, title = "L2-1", content = "low", updatedAt = 10L))
            add(ContextMemoryEntry(level = 1, title = "L1-1", content = "mid", updatedAt = 10L))
            add(ContextMemoryEntry(level = 3, title = "L3-1", content = "high", updatedAt = 10L))
            add(ContextMemoryEntry(level = 5, title = "L5-1", content = "extra", updatedAt = 10L))
        }

        val result = ContextBudgetAssembler.assemble(
            baseSystemPrompt = "Persona",
            memories = memories,
            config = ContextBudgetConfig(maxEntriesPerLevel = 5),
        )

        // 2 oldest L4 entries dropped (L4-1, L4-2)
        assertEquals(2, result.droppedMemories)
        assertFalse(result.systemPrompt.contains("L4-1"))
        assertFalse(result.systemPrompt.contains("L4-2"))
        assertTrue(result.systemPrompt.contains("L4-7"))
        assertTrue(result.systemPrompt.contains("L4-3"))

        // Priority order: L4 -> L3 -> L1 -> L2 -> L5
        val idxL4 = result.systemPrompt.indexOf("L4-7")
        val idxL3 = result.systemPrompt.indexOf("L3-1")
        val idxL1 = result.systemPrompt.indexOf("L1-1")
        val idxL2 = result.systemPrompt.indexOf("L2-1")
        val idxL5 = result.systemPrompt.indexOf("L5-1")
        assertTrue(idxL4 in 0 until idxL3)
        assertTrue(idxL3 < idxL1)
        assertTrue(idxL1 < idxL2)
        assertTrue(idxL2 < idxL5)
    }

    @Test
    fun recentMessageWindowDropsOldestAndPreservesSharedMaster() {
        val history = (0 until 12).map { i ->
            ContextMessage(
                role = if (i % 2 == 0) "user" else "assistant",
                content = "m$i",
                isSharedMaster = (i == 1),
            )
        }

        val result = ContextBudgetAssembler.assemble(
            baseSystemPrompt = "Persona",
            history = history,
            config = ContextBudgetConfig(maxHistoryMessages = 8),
        )

        assertEquals(8, result.history.size)
        assertEquals(4, result.droppedMessages)
        // Index 1 (shared master) preserved + 7 newest messages (5..11) in chronological order
        assertEquals(
            listOf("m1", "m5", "m6", "m7", "m8", "m9", "m10", "m11"),
            result.history.map { it.content },
        )
        assertTrue(result.history.first().isSharedMaster)
    }

    @Test
    fun surrogateSafeTruncationNeverSplitsEmojiPairs() {
        val emojis = "\uD83D\uDE80".repeat(3_000) // 6,000 UTF-16 chars per block
        val result = ContextBudgetAssembler.assemble(
            baseSystemPrompt = emojis,
            pendingTasksSummary = emojis,
            history = listOf(
                ContextMessage(role = "user", content = emojis, isSharedMaster = true),
            ),
            config = ContextBudgetConfig(
                systemBudgetChars = 401,
                promptBudgetChars = 651,
                maxHistoryMessages = 4,
            ),
        )

        assertTrue(result.systemPrompt.length <= 401)
        assertTrue(result.totalChars <= 651)
        assertFalse(containsLoneSurrogate(result.systemPrompt))
        for (msg in result.history) {
            assertFalse(containsLoneSurrogate(msg.content))
        }
    }

    @Test
    fun burmeseUnicodeTextIsPreservedIntact() {
        val burmeseInvariant = "မြန်မာဘာသာစကားကို စံမြန်မာယူနီကုဒ်ဖြင့်သာ အမြဲပြန်ဖြေပါ။"
        val burmeseTask = "ယနေ့ ညနေ ၅ နာရီတွင် အစည်းအဝေး သတိပေးချက် ရှိပါသည်။"
        val burmeseMsg = "မင်္ဂလာပါ၊ ဒီနေ့ အလုပ်တွေ ဘယ်လိုစလုပ်ရမလဲ။"

        val result = ContextBudgetAssembler.assemble(
            baseSystemPrompt = "အကူအညီပေးသော လက်ထောက်ဖြစ်သည်။",
            memories = listOf(
                ContextMemoryEntry(level = 0, title = "ဘာသာစကား", content = burmeseInvariant, updatedAt = 1L),
            ),
            pendingTasksSummary = burmeseTask,
            history = listOf(ContextMessage(role = "user", content = burmeseMsg)),
        )

        assertEquals(1, result.l0PreservedCount)
        assertTrue(result.systemPrompt.contains(burmeseInvariant))
        assertTrue(result.systemPrompt.contains(burmeseTask))
        assertEquals(listOf(burmeseMsg), result.history.map { it.content })
        assertFalse(containsLoneSurrogate(result.systemPrompt))
    }

    private fun containsLoneSurrogate(value: String): Boolean {
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c.isHighSurrogate()) {
                if (i + 1 >= value.length || !value[i + 1].isLowSurrogate()) return true
                i += 2
            } else if (c.isLowSurrogate()) {
                return true
            } else {
                i += 1
            }
        }
        return false
    }
}
