package com.phoesai.waifuagent.ui

import com.phoesai.waifuagent.ui.components.stabilizeStreamingMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingMarkdownTest {

    @Test
    fun emptyInputRemainsEmpty() {
        assertEquals("", stabilizeStreamingMarkdown("", isStreaming = true))
        assertEquals("", stabilizeStreamingMarkdown("", isStreaming = false))
    }

    @Test
    fun completeMarkdownRemainsUnchanged() {
        val complete = """
            # Heading
            Paragraph with **bold**, *italic*, `code`, and [link](https://example.com).

            ```kotlin
            fun greet() = println("hi")
            ```

            Done.
        """.trimIndent()

        assertEquals(complete, stabilizeStreamingMarkdown(complete, isStreaming = true))
        assertEquals(complete, stabilizeStreamingMarkdown(complete, isStreaming = false))
    }

    @Test
    fun unclosedTripleBacktickFenceIsClosedWhileStreaming() {
        val partial = "Here is output:\n```\nline 1\nline 2"
        val expected = "Here is output:\n```\nline 1\nline 2\n```"

        assertEquals(expected, stabilizeStreamingMarkdown(partial, isStreaming = true))
    }

    @Test
    fun unclosedLanguageTaggedFenceIsClosedWhileStreaming() {
        val partial = "```kotlin\nval greeting = \"hello\""
        val expected = "```kotlin\nval greeting = \"hello\"\n```"

        assertEquals(expected, stabilizeStreamingMarkdown(partial, isStreaming = true))
    }

    @Test
    fun trailingNewlineBeforeClosingFenceAvoidsExtraBlankLine() {
        val partial = "```kotlin\nval x = 1\n"
        val expected = "```kotlin\nval x = 1\n```"

        assertEquals(expected, stabilizeStreamingMarkdown(partial, isStreaming = true))
    }

    @Test
    fun multipleFencesEvenCountStaysUnchangedOddCountCloses() {
        val even = """
            ```kotlin
            val a = 1
            ```
            Middle text
            ```python
            b = 2
            ```
        """.trimIndent()
        assertEquals(even, stabilizeStreamingMarkdown(even, isStreaming = true))

        val odd = """
            ```kotlin
            val a = 1
            ```
            Middle text
            ```python
            b = 2
        """.trimIndent()
        assertEquals("$odd\n```", stabilizeStreamingMarkdown(odd, isStreaming = true))
    }

    @Test
    fun nestedBacktickFenceWithLongerOuterDelimiterClosesWithMatchingLength() {
        val nested = "````markdown\n```kotlin\nval x = 1\n```"
        val expected = "````markdown\n```kotlin\nval x = 1\n```\n````"

        assertEquals(expected, stabilizeStreamingMarkdown(nested, isStreaming = true))
    }

    @Test
    fun tildeFencesHandledForOpenAndClosedCases() {
        val unclosedTilde = "~~~bash\necho hi"
        assertEquals("~~~bash\necho hi\n~~~", stabilizeStreamingMarkdown(unclosedTilde, isStreaming = true))

        val closedTilde = "~~~bash\necho hi\n~~~"
        assertEquals(closedTilde, stabilizeStreamingMarkdown(closedTilde, isStreaming = true))

        val tildeInsideBacktick = "```text\n~~~"
        assertEquals("```text\n~~~\n```", stabilizeStreamingMarkdown(tildeInsideBacktick, isStreaming = true))
    }

    @Test
    fun isStreamingFalseLeavesIncompleteInputUntouched() {
        val unclosedFence = "```kotlin\nfun unfinished("
        assertEquals(unclosedFence, stabilizeStreamingMarkdown(unclosedFence, isStreaming = false))

        val unclosedTilde = "~~~text\nstill typing"
        assertEquals(unclosedTilde, stabilizeStreamingMarkdown(unclosedTilde, isStreaming = false))

        val unclosedInline = "Use `println("
        assertEquals(unclosedInline, stabilizeStreamingMarkdown(unclosedInline, isStreaming = false))
    }

    @Test
    fun unclosedInlineBacktickIsClosedWithoutStrippingContent() {
        assertEquals("Use `println(", stabilizeStreamingMarkdown("Use `println(", isStreaming = false))
        assertEquals("Use `println(`", stabilizeStreamingMarkdown("Use `println(", isStreaming = true))
        assertEquals("Use `println()` now", stabilizeStreamingMarkdown("Use `println()` now", isStreaming = true))
        assertEquals("Trailing `", stabilizeStreamingMarkdown("Trailing `", isStreaming = true))
    }

    @Test
    fun burmeseUnicodeCharactersArePreservedUntouched() {
        val burmeseText = "မင်္ဂလာပါ Darling — ကုဒ်နဲ့စနစ်ပိုင်း အဆင်သင့်ဖြစ်ပါပြီ။"
        assertEquals(burmeseText, stabilizeStreamingMarkdown(burmeseText, isStreaming = true))

        val burmeseWithUnclosedFence = "$burmeseText\n```kotlin\nval msg = \"မြန်မာဘာသာ\""
        val stabilized = stabilizeStreamingMarkdown(burmeseWithUnclosedFence, isStreaming = true)
        assertEquals("$burmeseWithUnclosedFence\n```", stabilized)
        assertTrue(stabilized.contains(burmeseText))
        assertTrue(stabilized.contains("မြန်မာဘာသာ"))
    }
}
