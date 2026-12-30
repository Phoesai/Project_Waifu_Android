package com.phoesai.waifuagent.data.voice

import com.phoesai.waifuagent.data.settings.VoiceLanguage

sealed interface SttState {
    data object Idle : SttState
    data class Listening(val partialText: String = "") : SttState
    data class Transcribing(val language: VoiceLanguage) : SttState
    data class Error(val message: String) : SttState
    data class Unavailable(val message: String) : SttState
}

/** What the installed TTS engine really reported for one language. */
sealed interface TtsAvailability {
    data object Initializing : TtsAvailability
    data class Ready(val localeTag: String) : TtsAvailability
    data class MissingVoiceData(val localeTag: String) : TtsAvailability
    data class Unavailable(val message: String) : TtsAvailability
}

sealed interface TtsState {
    data object Idle : TtsState
    data class Speaking(val messageId: String) : TtsState
    data class Error(val message: String) : TtsState
}

/** Spoken Burmese is sometimes mis-transcribed as Chinese characters (spec §3). */
fun containsCjkScript(text: String): Boolean =
    text.any { it in '\u4E00'..'\u9FFF' || it in '\u3400'..'\u4DBF' }

fun containsMyanmarScript(text: String): Boolean = text.any { it in '\u1000'..'\u109F' }

/**
 * Picks the recognizer's best hypothesis. In Burmese mode a lower-ranked hypothesis that really is
 * Myanmar script beats a top hypothesis written in Chinese characters. Never invents text.
 */
fun pickTranscript(candidates: List<String>, language: VoiceLanguage): String? {
    val usable = candidates.map { it.trim() }.filter { it.isNotEmpty() }
    val top = usable.firstOrNull() ?: return null
    if (language != VoiceLanguage.BURMESE || !containsCjkScript(top)) return top
    return usable.firstOrNull { containsMyanmarScript(it) && !containsCjkScript(it) } ?: top
}

/**
 * The voice has to match the script of the text: an English voice silently skips Myanmar letters,
 * which would look like speaking without saying anything.
 */
fun speechLanguageFor(text: String, preferred: VoiceLanguage): VoiceLanguage = when {
    containsMyanmarScript(text) -> VoiceLanguage.BURMESE
    text.any { it in 'a'..'z' || it in 'A'..'Z' } -> VoiceLanguage.ENGLISH
    else -> preferred
}

private val FencedCode = Regex("```[\\s\\S]*?(?:```|$)")
private val MarkdownLink = Regex("!?\\[([^\\]]*)]\\([^)]*\\)")
private val HeadingMarker = Regex("(?m)^\\s{0,3}#{1,6}\\s+")
private val BulletMarker = Regex("(?m)^\\s*[*+-]\\s+")
private val Emphasis = Regex("(\\*{1,3})(\\S(?:[^\\n]*?\\S)?)\\1")
private val BlankRuns = Regex("[ \\t]{2,}")

/** Strips Markdown syntax so TTS reads the words and not the markers. */
fun cleanTextForTts(markdown: String): String =
    markdown
        .replace(FencedCode, " code block omitted ")
        .replace(MarkdownLink, "$1")
        .replace("`", "")
        .replace(HeadingMarker, "")
        .replace(BulletMarker, "")
        .replace(Emphasis, "$2")
        .replace("**", "")
        .replace(BlankRuns, " ")
        .trim()

/** Splits [text] below the engine's input limit, preferring sentence ends, then spaces. */
fun splitForTts(text: String, maxLength: Int): List<String> {
    require(maxLength > 0) { "maxLength must be positive" }
    val chunks = mutableListOf<String>()
    var rest = text.trim()
    while (rest.length > maxLength) {
        val window = rest.substring(0, maxLength)
        val sentenceEnd = window.indexOfLast { it in ".!?။\n" }
        val space = window.lastIndexOf(' ')
        val cut = when {
            sentenceEnd >= maxLength / 2 -> sentenceEnd + 1
            space >= maxLength / 2 -> space + 1
            else -> maxLength
        }
        rest.substring(0, cut).trim().takeIf { it.isNotEmpty() }?.let { chunks += it }
        rest = rest.substring(cut).trim()
    }
    if (rest.isNotEmpty()) chunks += rest
    return chunks
}
