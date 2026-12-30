package com.phoesai.waifuagent.ui

import com.phoesai.waifuagent.data.proposals.WaifuTool
import java.util.Locale

/**
 * Human-readable English and Burmese (Unicode) labels for [WaifuTool] IDs.
 */
data class ToolLabel(
    val toolId: String,
    val english: String,
    val burmese: String,
) {
    /** Returns [burmese] when [preferBurmese] is true and non-blank, otherwise [english]. */
    fun localized(preferBurmese: Boolean = false): String =
        if (preferBurmese && burmese.isNotBlank()) burmese else english
}

/**
 * Maps every registered [WaifuTool] ID to English and Burmese (Unicode) display labels,
 * with a safe humanized fallback for unknown tool IDs.
 *
 * Kept free of Compose runtime dependencies so it can be used from both UI code and
 * pure JVM unit tests. When rendering Burmese labels in Compose, apply
 * `BurmeseTypography.containsBurmese` / `TextStyle.withBurmeseLineHeight` from `ui.theme`.
 */
object ToolLabels {

    private val knownLabels: Map<WaifuTool, ToolLabel> = mapOf(
        WaifuTool.READ_SCREEN to ToolLabel(
            toolId = WaifuTool.READ_SCREEN.id,
            english = "Read Screen",
            burmese = "မျက်နှာပြင် ဖတ်ရန်",
        ),
        WaifuTool.OPEN_APP to ToolLabel(
            toolId = WaifuTool.OPEN_APP.id,
            english = "Open App",
            burmese = "အက်ပ် ဖွင့်ရန်",
        ),
        WaifuTool.DRAFT_CALL to ToolLabel(
            toolId = WaifuTool.DRAFT_CALL.id,
            english = "Draft Call",
            burmese = "ဖုန်းခေါ်မှု မူကြမ်း",
        ),
        WaifuTool.DRAFT_SMS to ToolLabel(
            toolId = WaifuTool.DRAFT_SMS.id,
            english = "Draft SMS",
            burmese = "မက်ဆေ့ဂျ် မူကြမ်း",
        ),
        WaifuTool.CLEAR_CHAT to ToolLabel(
            toolId = WaifuTool.CLEAR_CHAT.id,
            english = "Clear Chat History",
            burmese = "စကားပြောမှတ်တမ်း ရှင်းလင်းရန်",
        ),
        WaifuTool.WIPE_MEMORIES to ToolLabel(
            toolId = WaifuTool.WIPE_MEMORIES.id,
            english = "Wipe L1–L7 Memories",
            burmese = "L1–L7 မှတ်ဉာဏ်များ ဖျက်ရန်",
        ),
    )

    private val labelsById: Map<String, ToolLabel> =
        knownLabels.values.associateBy { it.toolId }

    /** All registered [ToolLabel] entries corresponding to [WaifuTool.entries]. */
    fun all(): List<ToolLabel> = WaifuTool.entries.mapNotNull { knownLabels[it] }

    /** Looks up the label for a known [WaifuTool]. */
    fun forTool(tool: WaifuTool): ToolLabel =
        knownLabels.getValue(tool)

    /** Looks up the label for a raw [toolId], falling back to a humanized label for unknown IDs. */
    fun forId(toolId: String): ToolLabel {
        val trimmed = toolId.trim()
        labelsById[trimmed]?.let { return it }
        val fallback = humanize(trimmed)
        return ToolLabel(
            toolId = trimmed,
            english = fallback,
            burmese = fallback,
        )
    }

    /** Convenience helper returning the display label for [toolId]. */
    fun labelFor(toolId: String, preferBurmese: Boolean = false): String =
        forId(toolId).localized(preferBurmese)

    /** Convenience helper returning the display label for a known [WaifuTool]. */
    fun labelFor(tool: WaifuTool, preferBurmese: Boolean = false): String =
        forTool(tool).localized(preferBurmese)

    /**
     * Converts a snake_case, kebab-case, or dot-separated tool ID into Title Case.
     * Blank input safely returns `"Unknown Tool"`.
     */
    fun humanize(rawToolId: String): String {
        val words = rawToolId
            .trim()
            .split('_', '-', '.', ' ')
            .filter { it.isNotBlank() }
        if (words.isEmpty()) return "Unknown Tool"
        return words.joinToString(" ") { word ->
            word.lowercase(Locale.ROOT).replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
            }
        }
    }
}
