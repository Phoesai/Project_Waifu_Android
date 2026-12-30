package com.phoesai.waifuagent.core.tasks

/**
 * Canonical task status and priority constants matching `TaskEntity` / `TaskDao` in `:app`.
 */
object TaskCommandConstants {
    const val STATUS_INBOX = "INBOX"
    const val STATUS_PLANNED = "PLANNED"
    const val STATUS_IN_PROGRESS = "IN_PROGRESS"
    const val STATUS_BLOCKED = "BLOCKED"
    const val STATUS_DONE = "DONE"

    const val PRIORITY_HIGH = "HIGH"
    const val PRIORITY_MEDIUM = "MEDIUM"
    const val PRIORITY_LOW = "LOW"
}

/**
 * Parsed local task command for the EN/MY fast-path interceptor.
 *
 * Destructive deletes always carry [Delete.requiresApproval] = `true` so callers
 * route them through confirmation/action-proposal approval before mutating storage.
 */
sealed interface TaskCommand {
    val target: String

    data class Complete(override val target: String) : TaskCommand

    data class Delete(
        override val target: String,
        val requiresApproval: Boolean = true,
    ) : TaskCommand {
        init {
            require(requiresApproval) { "TaskCommand.Delete must always require approval." }
        }
    }

    data class SetPriority(
        override val target: String,
        val priority: String,
    ) : TaskCommand

    data class Reschedule(
        override val target: String,
        val whenText: String,
    ) : TaskCommand
}

private val WHITESPACE_REGEX = Regex("\\s+")
private val TRAILING_PUNCT_REGEX = Regex("[.!။]+$")
private val LEADING_TASK_PREFIX_REGEX = Regex(
    "^(?:the\\s+|my\\s+)?task\\s+",
    RegexOption.IGNORE_CASE,
)
private val QUESTION_PREFIX_REGEX = Regex(
    "^(?:how|what|why|when|where|who|which|should\\s+i|do\\s+i|did\\s+i|can\\s+you\\s+explain|could\\s+you\\s+explain|is|are|was|were)\\s+",
    RegexOption.IGNORE_CASE,
)
private val BURMESE_QUESTION_SUFFIX_REGEX = Regex("(?:လား|လဲ|သလဲ|မလဲ)$")

// --- English patterns ---
private val EN_RESCHEDULE_REGEX = Regex(
    "^(?:reschedule|move|postpone|defer|push)\\s+(.+?)\\s+(?:to|for|until)\\s+(.+)$",
    RegexOption.IGNORE_CASE,
)
private val EN_SET_PRIORITY_FOR_REGEX = Regex(
    "^set\\s+priority\\s+(?:to\\s+)?(high|urgent|critical|medium|med|normal|low|minor)\\s+(?:for|on)\\s+(.+)$",
    RegexOption.IGNORE_CASE,
)
private val EN_SET_TARGET_PRIORITY_REGEX = Regex(
    "^set\\s+(.+?)\\s+(?:priority\\s+(?:to\\s+)?|to\\s+)(high|urgent|critical|medium|med|normal|low|minor)(?:\\s+priority)?$",
    RegexOption.IGNORE_CASE,
)
private val EN_TARGET_PRIORITY_REGEX = Regex(
    "^(.+?)\\s+priority\\s+(high|urgent|critical|medium|med|normal|low|minor)$",
    RegexOption.IGNORE_CASE,
)
private val EN_MARK_PRIORITY_REGEX = Regex(
    "^mark\\s+(.+?)\\s+as\\s+(high|urgent|critical|medium|med|normal|low|minor)(?:\\s+priority)?$",
    RegexOption.IGNORE_CASE,
)
private val EN_DELETE_REGEX = Regex(
    "^(?:delete|remove)\\s+(.+)$",
    RegexOption.IGNORE_CASE,
)
private val EN_MARK_DONE_REGEX = Regex(
    "^mark\\s+(.+?)\\s+as\\s+(?:done|complete|completed|finished)$",
    RegexOption.IGNORE_CASE,
)
private val EN_COMPLETE_REGEX = Regex(
    "^(?:complete|finish|done|check\\s+off)\\s+(.+)$",
    RegexOption.IGNORE_CASE,
)

// --- Burmese (Unicode) patterns ---
private val MY_RESCHEDULE_REGEX = Regex(
    "^(.+?)\\s*ကို\\s+(.+?)\\s+(?:သို့\\s+|အထိ\\s+)?(?:ရွှေ့ဆိုင်း|ရွှေ့|ရွေ့|ပြောင်း)(?:ပေးပါ|ပေး|ပါ)?$",
)
private val MY_SET_PRIORITY_PREFIXED_REGEX = Regex(
    "^(.+?)\\s*ကို\\s+(?:ဦးစားပေး\\s+)?(အရေးမကြီး|အရေးကြီး|ဦးစားပေး|အလယ်အလတ်|ပုံမှန်|မြင့်|နိမ့်)(?:ထား|သတ်မှတ်|ပြောင်း)(?:ပေးပါ|ပေး|ပါ)?$",
)
private val MY_SET_PRIORITY_BARE_REGEX = Regex(
    "^(.+?)\\s+(အရေးမကြီး|အရေးကြီး|အလယ်အလတ်|ပုံမှန်|မြင့်|နိမ့်)(?:ထား|သတ်မှတ်|ပြောင်း)(?:ပေးပါ|ပေး|ပါ)?$",
)
private val MY_DELETE_KO_REGEX = Regex(
    "^(.+?)\\s*ကို\\s+(?:ပယ်ဖျက်|ဖျက်)(?:ပေးပါ|ပေး|ပါ)?$",
)
private val MY_DELETE_BARE_REGEX = Regex(
    "^(.+?)\\s+(?:ပယ်ဖျက်|ဖျက်)(?:ပေးပါ|ပေး|ပါ)$",
)
private val MY_COMPLETE_MARK_REGEX = Regex(
    "^(.+?)\\s*ကို\\s+(?:ပြီးကြောင်းမှတ်|ပြီးပြီလို့မှတ်|ပြီးပြီ)(?:ပေးပါ|ပေး|ပါ)?$",
)
private val MY_COMPLETE_BARE_REGEX = Regex(
    "^(.+?)\\s+(?:ပြီးပြီလို့မှတ်|ပြီးကြောင်းမှတ်|ပြီးသွားပြီ|ပြီးစီးပြီ|ပြီးပြီ)(?:ပေးပါ|ပေး|ပါ)?$",
)

/**
 * Deterministically parses clear English or Burmese (Unicode) task commands.
 *
 * Returns `null` for empty strings, questions, or ambiguous conversational prompts
 * so they pass through to `AiRouter` without false-positive interception.
 */
fun parseTaskCommand(input: String): TaskCommand? {
    val trimmed = input.trim().replace(WHITESPACE_REGEX, " ")
    if (trimmed.isEmpty()) return null
    if (trimmed.endsWith('?') || trimmed.endsWith('？')) return null
    if (QUESTION_PREFIX_REGEX.containsMatchIn(trimmed)) return null

    val normalized = trimmed.replace(TRAILING_PUNCT_REGEX, "").trim()
    if (normalized.isEmpty()) return null
    if (BURMESE_QUESTION_SUFFIX_REGEX.containsMatchIn(normalized)) return null

    parseReschedule(normalized)?.let { return it }
    parseSetPriority(normalized)?.let { return it }
    parseDelete(normalized)?.let { return it }
    parseComplete(normalized)?.let { return it }

    return null
}

private fun parseReschedule(text: String): TaskCommand.Reschedule? {
    EN_RESCHEDULE_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        val whenText = cleanValue(match.groupValues[2]) ?: return null
        return TaskCommand.Reschedule(target = target, whenText = whenText)
    }
    MY_RESCHEDULE_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        val whenText = cleanValue(match.groupValues[2]) ?: return null
        return TaskCommand.Reschedule(target = target, whenText = whenText)
    }
    return null
}

private fun parseSetPriority(text: String): TaskCommand.SetPriority? {
    EN_SET_PRIORITY_FOR_REGEX.matchEntire(text)?.let { match ->
        val priority = normalizePriority(match.groupValues[1]) ?: return null
        val target = cleanTarget(match.groupValues[2]) ?: return null
        return TaskCommand.SetPriority(target = target, priority = priority)
    }
    EN_SET_TARGET_PRIORITY_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        val priority = normalizePriority(match.groupValues[2]) ?: return null
        return TaskCommand.SetPriority(target = target, priority = priority)
    }
    EN_TARGET_PRIORITY_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        val priority = normalizePriority(match.groupValues[2]) ?: return null
        return TaskCommand.SetPriority(target = target, priority = priority)
    }
    EN_MARK_PRIORITY_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        val priority = normalizePriority(match.groupValues[2]) ?: return null
        return TaskCommand.SetPriority(target = target, priority = priority)
    }
    MY_SET_PRIORITY_PREFIXED_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        val priority = normalizePriority(match.groupValues[2]) ?: return null
        return TaskCommand.SetPriority(target = target, priority = priority)
    }
    MY_SET_PRIORITY_BARE_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        val priority = normalizePriority(match.groupValues[2]) ?: return null
        return TaskCommand.SetPriority(target = target, priority = priority)
    }
    return null
}

private fun parseDelete(text: String): TaskCommand.Delete? {
    EN_DELETE_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        return TaskCommand.Delete(target = target, requiresApproval = true)
    }
    MY_DELETE_KO_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        return TaskCommand.Delete(target = target, requiresApproval = true)
    }
    MY_DELETE_BARE_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        return TaskCommand.Delete(target = target, requiresApproval = true)
    }
    return null
}

private fun parseComplete(text: String): TaskCommand.Complete? {
    EN_MARK_DONE_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        return TaskCommand.Complete(target = target)
    }
    EN_COMPLETE_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        return TaskCommand.Complete(target = target)
    }
    MY_COMPLETE_MARK_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        return TaskCommand.Complete(target = target)
    }
    MY_COMPLETE_BARE_REGEX.matchEntire(text)?.let { match ->
        val target = cleanTarget(match.groupValues[1]) ?: return null
        return TaskCommand.Complete(target = target)
    }
    return null
}

private fun normalizePriority(raw: String): String? = when (raw.trim().lowercase()) {
    "high", "urgent", "critical", "အရေးကြီး", "ဦးစားပေး", "မြင့်" -> TaskCommandConstants.PRIORITY_HIGH
    "medium", "med", "normal", "ပုံမှန်", "အလယ်အလတ်" -> TaskCommandConstants.PRIORITY_MEDIUM
    "low", "minor", "အရေးမကြီး", "နိမ့်" -> TaskCommandConstants.PRIORITY_LOW
    else -> null
}

private fun cleanTarget(raw: String): String? {
    var value = raw.trim()
    value = value.replace(LEADING_TASK_PREFIX_REGEX, "").trim()
    value = stripMatchingQuotes(value)
    value = value.replace(LEADING_TASK_PREFIX_REGEX, "").trim()
    return value.takeIf { it.isNotEmpty() }
}

private fun cleanValue(raw: String): String? =
    stripMatchingQuotes(raw.trim()).takeIf { it.isNotEmpty() }

private fun stripMatchingQuotes(value: String): String {
    if (value.length >= 2) {
        val first = value.first()
        val last = value.last()
        if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
            return value.substring(1, value.length - 1).trim()
        }
    }
    return value
}
