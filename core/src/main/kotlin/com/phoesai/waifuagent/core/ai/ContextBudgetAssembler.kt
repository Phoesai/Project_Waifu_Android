package com.phoesai.waifuagent.core.ai

import com.phoesai.waifuagent.core.tool.clipHeadTail

/**
 * Pure-Kotlin prompt context budget assembler aligned with `WAIFU_SPEC.md` (B4).
 *
 * Designed for buffered JSON LLM calls (no SSE streaming) with zero Android or Maven dependencies.
 *
 * Priority & safety invariants:
 * 1. `L0` memory invariants (`level == 0`) are placed FIRST and are NEVER dropped or truncated.
 * 2. Next: base persona/system instructions (surrogate-safely clipped if exceeding remaining cap).
 * 3. Next: non-`L0` memories ordered by level priority (`L4`, `L3`, `L1`, `L2`, then remaining
 *    levels ascending), newest `updatedAt` first within each level, capped at
 *    [ContextBudgetConfig.maxEntriesPerLevel] per level.
 * 4. Next: pending tasks/reminders summary (surrogate-safely clipped if exceeding remaining cap).
 * 5. Finally: most recent conversation messages up to [ContextBudgetConfig.maxHistoryMessages],
 *    prioritizing [ContextMessage.isSharedMaster] (`agent_id = 'master'`) entries within the
 *    remaining [ContextBudgetConfig.promptBudgetChars] budget.
 */
object ContextBudgetAssembler {
    const val DEFAULT_SYSTEM_BUDGET_CHARS: Int = 8_000
    const val DEFAULT_PROMPT_BUDGET_CHARS: Int = 15_000
    const val DEFAULT_MAX_HISTORY_MESSAGES: Int = 8
    const val DEFAULT_MAX_ENTRIES_PER_LEVEL: Int = 5

    private val NON_L0_LEVEL_PRIORITY: List<Int> = listOf(4, 3, 1, 2)

    private const val L0_OPEN = "<l0_invariants>\n"
    private const val L0_CLOSE = "\n</l0_invariants>"
    private const val MEMORY_OPEN = "<local_memory_context>\n"
    private const val MEMORY_CLOSE = "\n</local_memory_context>"
    private const val TASKS_OPEN = "<local_pending_tasks>\n"
    private const val TASKS_CLOSE = "\n</local_pending_tasks>"
    private const val BLOCK_SEPARATOR = "\n\n"

    fun assemble(
        baseSystemPrompt: String,
        memories: List<ContextMemoryEntry> = emptyList(),
        pendingTasksSummary: String = "",
        history: List<ContextMessage> = emptyList(),
        config: ContextBudgetConfig = ContextBudgetConfig(),
    ): AssembledContext {
        val systemBudget = config.systemBudgetChars.coerceAtLeast(0)
        val promptBudget = config.promptBudgetChars.coerceAtLeast(0)
        val maxEntriesPerLevel = config.maxEntriesPerLevel.coerceAtLeast(0)
        val maxHistoryMessages = config.maxHistoryMessages.coerceAtLeast(0)

        // 1. L0 invariants FIRST — NEVER dropped, NEVER truncated.
        val l0Entries = memories
            .filter { it.level == 0 }
            .sortedByDescending { it.updatedAt }
        val blocks = mutableListOf<String>()
        if (l0Entries.isNotEmpty()) {
            val l0Body = l0Entries.joinToString("\n") { formatMemoryEntry(it) }
            blocks += "$L0_OPEN$l0Body$L0_CLOSE"
        }

        var usedSystemChars = blocks.sumOf { it.length }

        fun remainingSystemBudgetForNextBlock(): Int {
            val separatorCost = if (blocks.isEmpty()) 0 else BLOCK_SEPARATOR.length
            return (systemBudget - usedSystemChars - separatorCost).coerceAtLeast(0)
        }

        // 2. Persona / base system instructions.
        val trimmedBase = baseSystemPrompt.trim()
        if (trimmedBase.isNotEmpty()) {
            val available = remainingSystemBudgetForNextBlock()
            if (available > 0) {
                val fitted = if (trimmedBase.length <= available) {
                    trimmedBase
                } else {
                    clipHeadTail(trimmedBase, available)
                }
                if (fitted.isNotEmpty()) {
                    val separatorCost = if (blocks.isEmpty()) 0 else BLOCK_SEPARATOR.length
                    blocks += fitted
                    usedSystemChars += separatorCost + fitted.length
                }
            }
        }

        // 3. Non-L0 memories ordered by L4, L3, L1, L2, then remaining levels ascending.
        val nonL0Memories = memories.filter { it.level != 0 }
        val groupedByLevel = nonL0Memories.groupBy { it.level }
        val orderedLevels = groupedByLevel.keys.sortedWith(
            compareBy<Int>(
                { level ->
                    val idx = NON_L0_LEVEL_PRIORITY.indexOf(level)
                    if (idx >= 0) idx else NON_L0_LEVEL_PRIORITY.size
                },
                { it },
            ),
        )

        var droppedMemories = 0
        val candidateMemories = mutableListOf<ContextMemoryEntry>()
        for (level in orderedLevels) {
            val sorted = groupedByLevel[level].orEmpty().sortedByDescending { it.updatedAt }
            if (sorted.size > maxEntriesPerLevel) {
                candidateMemories.addAll(sorted.take(maxEntriesPerLevel))
                droppedMemories += sorted.size - maxEntriesPerLevel
            } else {
                candidateMemories.addAll(sorted)
            }
        }

        if (candidateMemories.isNotEmpty()) {
            val availableForBlock = remainingSystemBudgetForNextBlock()
            val wrapperOverhead = MEMORY_OPEN.length + MEMORY_CLOSE.length
            val includedLines = mutableListOf<String>()
            var bodyChars = 0

            for (entry in candidateMemories) {
                val line = formatMemoryEntry(entry)
                val lineSeparatorCost = if (includedLines.isEmpty()) 0 else 1
                val projectedBlockLen = wrapperOverhead + bodyChars + lineSeparatorCost + line.length
                if (projectedBlockLen <= availableForBlock) {
                    includedLines += line
                    bodyChars += lineSeparatorCost + line.length
                } else {
                    droppedMemories++
                }
            }

            if (includedLines.isNotEmpty()) {
                val block = "$MEMORY_OPEN${includedLines.joinToString("\n")}$MEMORY_CLOSE"
                val separatorCost = if (blocks.isEmpty()) 0 else BLOCK_SEPARATOR.length
                blocks += block
                usedSystemChars += separatorCost + block.length
            }
        }

        // 4. Pending tasks / reminders summary.
        val trimmedTasks = pendingTasksSummary.trim()
        if (trimmedTasks.isNotEmpty()) {
            val availableForBlock = remainingSystemBudgetForNextBlock()
            val wrapperOverhead = TASKS_OPEN.length + TASKS_CLOSE.length
            val availableForBody = availableForBlock - wrapperOverhead
            if (availableForBody > 0) {
                val fittedBody = if (trimmedTasks.length <= availableForBody) {
                    trimmedTasks
                } else {
                    clipHeadTail(trimmedTasks, availableForBody)
                }
                if (fittedBody.isNotEmpty()) {
                    val block = "$TASKS_OPEN$fittedBody$TASKS_CLOSE"
                    val separatorCost = if (blocks.isEmpty()) 0 else BLOCK_SEPARATOR.length
                    blocks += block
                    usedSystemChars += separatorCost + block.length
                }
            }
        }

        val systemPrompt = blocks.joinToString(BLOCK_SEPARATOR)

        // 5. Recent conversation history within remaining prompt budget, preserving shared master entries.
        val remainingHistoryBudget = (promptBudget - systemPrompt.length).coerceAtLeast(0)
        val indexedHistory = history.mapIndexed { index, msg -> IndexedMessage(index, msg) }
        val keptByIndex = linkedMapOf<Int, ContextMessage>()
        var usedHistoryChars = 0

        if (maxHistoryMessages > 0 && indexedHistory.isNotEmpty()) {
            // Shared master messages get priority slots (newest first if they exceed caps).
            val sharedMasterNewestFirst = indexedHistory
                .filter { it.message.isSharedMaster }
                .asReversed()
            for (item in sharedMasterNewestFirst) {
                if (keptByIndex.size >= maxHistoryMessages) break
                val available = (remainingHistoryBudget - usedHistoryChars).coerceAtLeast(0)
                if (item.message.content.length <= available) {
                    keptByIndex[item.index] = item.message
                    usedHistoryChars += item.message.content.length
                } else if (available > 0) {
                    val clipped = clipHeadTail(item.message.content, available)
                    if (clipped.isNotEmpty()) {
                        keptByIndex[item.index] = item.message.copy(content = clipped)
                        usedHistoryChars += clipped.length
                    }
                }
            }

            // Fill remaining slots with the newest non-master messages that fit.
            val regularNewestFirst = indexedHistory
                .filter { !it.message.isSharedMaster }
                .asReversed()
            for (item in regularNewestFirst) {
                if (keptByIndex.size >= maxHistoryMessages) break
                val available = (remainingHistoryBudget - usedHistoryChars).coerceAtLeast(0)
                if (item.message.content.length <= available) {
                    keptByIndex[item.index] = item.message
                    usedHistoryChars += item.message.content.length
                }
            }
        }

        val orderedHistory = keptByIndex.entries
            .sortedBy { it.key }
            .map { it.value }
        val droppedMessages = history.size - orderedHistory.size
        val totalChars = systemPrompt.length + usedHistoryChars

        return AssembledContext(
            systemPrompt = systemPrompt,
            history = orderedHistory,
            totalChars = totalChars,
            droppedMemories = droppedMemories,
            droppedMessages = droppedMessages,
            l0PreservedCount = l0Entries.size,
        )
    }

    private fun formatMemoryEntry(entry: ContextMemoryEntry): String {
        val title = entry.title.trim()
        val content = entry.content.trim()
        return if (title.isEmpty()) {
            "- [L${entry.level}] $content"
        } else {
            "- [L${entry.level}] $title: $content"
        }
    }

    private data class IndexedMessage(
        val index: Int,
        val message: ContextMessage,
    )
}

data class ContextMemoryEntry(
    val level: Int,
    val title: String,
    val content: String,
    val updatedAt: Long = 0L,
)

data class ContextMessage(
    val role: String,
    val content: String,
    val isSharedMaster: Boolean = false,
)

data class ContextBudgetConfig(
    val systemBudgetChars: Int = ContextBudgetAssembler.DEFAULT_SYSTEM_BUDGET_CHARS,
    val promptBudgetChars: Int = ContextBudgetAssembler.DEFAULT_PROMPT_BUDGET_CHARS,
    val maxHistoryMessages: Int = ContextBudgetAssembler.DEFAULT_MAX_HISTORY_MESSAGES,
    val maxEntriesPerLevel: Int = ContextBudgetAssembler.DEFAULT_MAX_ENTRIES_PER_LEVEL,
)

data class AssembledContext(
    val systemPrompt: String,
    val history: List<ContextMessage>,
    val totalChars: Int,
    val droppedMemories: Int,
    val droppedMessages: Int,
    val l0PreservedCount: Int,
)
