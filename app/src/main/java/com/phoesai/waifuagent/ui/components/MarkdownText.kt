package com.phoesai.waifuagent.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuType

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class BulletItem(val text: String) : MdBlock
    data class NumberedItem(val index: String, val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
}

/**
 * Lightweight, crash-safe Compose Markdown renderer.
 * - Supports headings, bullets, numbered lists, fenced code blocks with Copy, inline bold/italic/code,
 *   and `http://`/`https://` links only (all other schemes render as plain text).
 * - Automatically widens line-height when Myanmar Unicode (\u1000-\u109F) is present so Burmese
 *   stacked marks never clip.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    baseColor: Color = WaifuPalette.TextPrimary,
) {
    val blocks = remember(markdown) { parseBlocks(markdown) }
    val linkColor = LocalWaifuColors.current.primary

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val size = when (block.level) {
                        1 -> 18.sp
                        2 -> 16.sp
                        else -> 15.sp
                    }
                    InlineMarkdownText(
                        raw = block.text,
                        style = styleForText(
                            block.text,
                            TextStyle(fontSize = size, lineHeight = (size.value + 7).sp, fontWeight = FontWeight.Bold, color = baseColor),
                        ),
                        linkColor = linkColor,
                    )
                }
                is MdBlock.Paragraph -> {
                    InlineMarkdownText(
                        raw = block.text,
                        style = styleForText(block.text, WaifuType.Body.copy(color = baseColor)),
                        linkColor = linkColor,
                    )
                }
                is MdBlock.BulletItem -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("•", style = WaifuType.Body.copy(color = linkColor, fontWeight = FontWeight.Bold))
                        InlineMarkdownText(
                            raw = block.text,
                            style = styleForText(block.text, WaifuType.Body.copy(color = baseColor)),
                            linkColor = linkColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MdBlock.NumberedItem -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${block.index}.", style = WaifuType.Body.copy(color = linkColor, fontWeight = FontWeight.SemiBold))
                        InlineMarkdownText(
                            raw = block.text,
                            style = styleForText(block.text, WaifuType.Body.copy(color = baseColor)),
                            linkColor = linkColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MdBlock.CodeBlock -> CodeBlockCard(block.language, block.code)
            }
        }
    }
}

@Composable
private fun CodeBlockCard(language: String, code: String) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF060B12), shape)
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .background(Color.White.copy(alpha = 0.04f))
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = language.ifBlank { "code" }.uppercase(),
                style = WaifuType.HudLabel,
                color = WaifuPalette.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(code))
                    Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.size(MinTouchTarget),
            ) {
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = "Copy code",
                    tint = WaifuPalette.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = code,
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = Color(0xFFDCE7F3),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
        )
    }
}

@Suppress("DEPRECATION")
@Composable
private fun InlineMarkdownText(
    raw: String,
    style: TextStyle,
    linkColor: Color,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val annotated = remember(raw, linkColor) { buildInlineAnnotatedString(raw, linkColor) }
    val hasLinks = remember(annotated) { annotated.getStringAnnotations(TAG_URL, 0, annotated.length).isNotEmpty() }

    if (hasLinks) {
        ClickableText(
            text = annotated,
            style = style,
            modifier = modifier,
            onClick = { offset ->
                annotated.getStringAnnotations(TAG_URL, offset, offset).firstOrNull()?.let { ann ->
                    if (isSafeWebUrl(ann.item)) {
                        runCatching { uriHandler.openUri(ann.item) }
                    }
                }
            },
        )
    } else {
        Text(text = annotated, style = style, modifier = modifier)
    }
}

private fun containsMyanmar(text: String): Boolean = text.any { it in '\u1000'..'\u109F' }

private fun styleForText(text: String, base: TextStyle): TextStyle =
    if (containsMyanmar(text)) {
        base.copy(
            lineHeight = maxOf(base.lineHeight.value, 30f).sp,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    } else {
        base
    }

private fun isSafeWebUrl(url: String): Boolean =
    url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

private fun parseBlocks(markdown: String): List<MdBlock> {
    val lines = markdown.replace("\r\n", "\n").split('\n')
    val blocks = mutableListOf<MdBlock>()
    val paragraph = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks += MdBlock.Paragraph(paragraph.joinToString("\n"))
            paragraph.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trimStart()

        if (trimmed.startsWith("```")) {
            flushParagraph()
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            blocks += MdBlock.CodeBlock(lang, codeLines.joinToString("\n"))
            i++ // skip closing fence if present
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks += MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2])
            i++
            continue
        }

        val bulletMatch = BULLET_REGEX.matchEntire(trimmed)
        if (bulletMatch != null) {
            flushParagraph()
            blocks += MdBlock.BulletItem(bulletMatch.groupValues[1])
            i++
            continue
        }

        val numberMatch = NUMBER_REGEX.matchEntire(trimmed)
        if (numberMatch != null) {
            flushParagraph()
            blocks += MdBlock.NumberedItem(numberMatch.groupValues[1], numberMatch.groupValues[2])
            i++
            continue
        }

        paragraph += line
        i++
    }
    flushParagraph()
    return blocks
}

private fun buildInlineAnnotatedString(raw: String, linkColor: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < raw.length) {
        // Inline code: `...`
        if (raw[i] == '`') {
            val end = raw.indexOf('`', i + 1)
            if (end != -1) {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        background = Color.White.copy(alpha = 0.08f),
                        color = Color(0xFFDCE7F3),
                    ),
                )
                append(raw.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }

        // Bold: **...**
        if (raw.startsWith("**", i)) {
            val end = raw.indexOf("**", i + 2)
            if (end != -1) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(raw.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }

        // Italic: *...*
        if (raw[i] == '*' && !raw.startsWith("**", i)) {
            val end = raw.indexOf('*', i + 1)
            if (end != -1) {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(raw.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }

        // Markdown link: [label](url) — allow http/https only
        if (raw[i] == '[') {
            val closeBracket = raw.indexOf(']', i + 1)
            if (closeBracket != -1 && closeBracket + 1 < raw.length && raw[closeBracket + 1] == '(') {
                val closeParen = raw.indexOf(')', closeBracket + 2)
                if (closeParen != -1) {
                    val label = raw.substring(i + 1, closeBracket)
                    val url = raw.substring(closeBracket + 2, closeParen).trim()
                    if (isSafeWebUrl(url)) {
                        pushStringAnnotation(tag = TAG_URL, annotation = url)
                        pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                        append(label)
                        pop()
                        pop()
                    } else {
                        append(label)
                    }
                    i = closeParen + 1
                    continue
                }
            }
        }

        append(raw[i])
        i++
    }
}

private const val TAG_URL = "url"
private val HEADING_REGEX = Regex("^(#{1,3})\\s+(.*)$")
private val BULLET_REGEX = Regex("^[-*]\\s+(.*)$")
private val NUMBER_REGEX = Regex("^(\\d+)\\.\\s+(.*)$")
