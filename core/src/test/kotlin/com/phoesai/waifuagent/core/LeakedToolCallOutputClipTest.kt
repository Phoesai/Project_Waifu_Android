package com.phoesai.waifuagent.core

import com.phoesai.waifuagent.core.ai.LeakedToolCallMatch
import com.phoesai.waifuagent.core.ai.detectLeakedToolCall
import com.phoesai.waifuagent.core.tool.clipHeadTail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LeakedToolCallOutputClipTest {

    private val knownTools = listOf("get_weather", "search", "calendar_create_event")

    // --- LeakedToolCall tests ---

    @Test
    fun detectLeakedToolCallIgnoresCleanProseAndBlankInput() {
        assertNull(detectLeakedToolCall("", knownTools))
        assertNull(detectLeakedToolCall("   ", knownTools))
        assertNull(detectLeakedToolCall("<tool_call>{\"name\":\"search\"}</tool_call>", emptyList()))
        assertNull(
            detectLeakedToolCall(
                "I can use the search or get_weather tools if you want me to check.",
                knownTools,
            ),
        )
    }

    @Test
    fun detectLeakedToolCallMatchesAllMarkersWithKnownTool() {
        val cases = listOf(
            "<tool_call>{\"name\": \"get_weather\", \"args\": {}}</tool_call>" to
                LeakedToolCallMatch("<tool_call>", "get_weather"),
            "<tool_calls>[{\"name\":\"search\"}]</tool_calls>" to
                LeakedToolCallMatch("<tool_calls>", "search"),
            "[TOOL_CALLS] [{\"name\": \"calendar_create_event\", \"arguments\": {}}]" to
                LeakedToolCallMatch("[TOOL_CALLS]", "calendar_create_event"),
            "<function=get_weather>{\"city\": \"Seoul\"}</function>" to
                LeakedToolCallMatch("<function=", "get_weather"),
            "<|python_tag|>get_weather(city=\"Seoul\")" to
                LeakedToolCallMatch("<|python_tag|>", "get_weather"),
            "<invoke name=\"search\"><parameter name=\"q\">news</parameter></invoke>" to
                LeakedToolCallMatch("<invoke name=", "search"),
            "<function_call>{\"name\": \"search\"}</function_call>" to
                LeakedToolCallMatch("<function_call>", "search"),
            "<|tool_call|>{\"name\": \"get_weather\"}" to
                LeakedToolCallMatch("<|tool_call|>", "get_weather"),
        )

        for ((input, expected) in cases) {
            assertEquals("Failed for input: $input", expected, detectLeakedToolCall(input, knownTools))
        }
    }

    @Test
    fun detectLeakedToolCallIgnoresUnknownAndPartialToolNames() {
        assertNull(
            detectLeakedToolCall(
                "<tool_call>{\"name\": \"delete_everything\"}</tool_call>",
                knownTools,
            ),
        )
        // Partial / identifier-embedded matches must not trigger false positives for "search"
        assertNull(
            detectLeakedToolCall(
                "<tool_call>{\"name\": \"research\"}</tool_call>",
                knownTools,
            ),
        )
        assertNull(
            detectLeakedToolCall(
                "<function=search_index>{\"q\": \"test\"}</function>",
                knownTools,
            ),
        )
    }

    @Test
    fun detectLeakedToolCallIsCaseInsensitive() {
        val match = detectLeakedToolCall(
            "<TOOL_CALL>{\"name\": \"GET_WEATHER\"}</TOOL_CALL>",
            knownTools,
        )
        assertNotNull(match)
        assertEquals("<tool_call>", match?.marker)
        assertEquals("get_weather", match?.toolName)
    }

    @Test
    fun detectLeakedToolCallIgnoresToolMentionOnlyBeforeMarker() {
        assertNull(
            detectLeakedToolCall(
                "I know about search, here is an example tag: <tool_call>{\"name\":\"other\"}</tool_call>",
                knownTools,
            ),
        )
    }

    // --- OutputClip tests ---

    @Test
    fun clipHeadTailLeavesShortAndExactLimitStringsUnchanged() {
        assertEquals("", clipHeadTail("hello", 0))
        assertEquals("", clipHeadTail("hello", -5))
        assertEquals("hello", clipHeadTail("hello", 10))
        assertEquals("hello", clipHeadTail("hello", 5))
    }

    @Test
    fun clipHeadTailIncludesAccurateOmissionCountAndRespectsMaxChars() {
        val input = (0 until 200).joinToString("") { "a" }
        val maxChars = 60
        val markerFormat: (Int) -> String = { omitted -> "[...$omitted...]" }

        val clipped = clipHeadTail(input, maxChars = maxChars, headRatio = 0.65, markerFormat = markerFormat)
        assertTrue("Expected length <= $maxChars, got ${clipped.length}", clipped.length <= maxChars)

        val match = Regex("""\[\.\.\.(\d+)\.\.\.]""").find(clipped)
        assertNotNull("Missing omission marker in: $clipped", match)
        val omitted = match!!.groupValues[1].toInt()
        val keptChars = clipped.length - match.value.length
        assertEquals(input.length, keptChars + omitted)
        assertTrue(clipped.startsWith("a"))
        assertTrue(clipped.endsWith("a"))
    }

    @Test
    fun clipHeadTailNeverSplitsSurrogatePairs() {
        // Each rocket emoji is a UTF-16 surrogate pair (2 chars).
        val emojiStream = "\uD83D\uDE80".repeat(50)
        for (maxChars in 25..75) {
            val clipped = clipHeadTail(
                text = emojiStream,
                maxChars = maxChars,
                headRatio = 0.5,
                markerFormat = { "..." },
            )
            assertTrue("Length exceeded maxChars=$maxChars: ${clipped.length}", clipped.length <= maxChars)
            assertFalse(
                "Found lone surrogate for maxChars=$maxChars",
                containsLoneSurrogate(clipped),
            )
        }
    }

    @Test
    fun clipHeadTailPreservesBurmeseUnicodeText() {
        val burmeseLine = "မင်္ဂလာပါ ကျွန်တော်က မြန်မာဘာသာဖြင့် ကူညီပေးနိုင်ပါတယ်။ "
        val input = burmeseLine.repeat(10)
        val maxChars = 120
        val clipped = clipHeadTail(
            text = input,
            maxChars = maxChars,
            headRatio = 0.65,
            markerFormat = { omitted -> " ...[$omitted]... " },
        )

        assertTrue("Expected length <= $maxChars, got ${clipped.length}", clipped.length <= maxChars)
        assertFalse(containsLoneSurrogate(clipped))
        assertTrue(clipped.startsWith("မင်္ဂလာပါ"))
        assertTrue(clipped.contains("..."))
        assertTrue(clipped.endsWith("။ "))
    }

    @Test
    fun clipHeadTailHandlesMarkerLongerThanMaxCharsSafely() {
        val emojiStream = "\uD83D\uDE00".repeat(20)
        val clipped = clipHeadTail(
            text = emojiStream,
            maxChars = 5,
            markerFormat = { omitted -> "[truncated $omitted characters]" },
        )
        assertTrue(clipped.length <= 5)
        assertFalse(containsLoneSurrogate(clipped))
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
