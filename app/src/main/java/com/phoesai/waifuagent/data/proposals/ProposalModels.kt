package com.phoesai.waifuagent.data.proposals

import com.phoesai.waifuagent.data.db.ActionProposalEntity
import com.phoesai.waifuagent.data.safety.RiskLevel
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException

enum class ProposalStatus { PENDING, APPROVED, EXECUTING, VERIFYING, SUCCESS, FAILED, REJECTED }

/**
 * Everything the approval gate can run. The risk always comes from here, never from a stored row, so a
 * row edited in the cloud cannot lower the risk of what it asks for.
 */
enum class WaifuTool(val id: String, val risk: RiskLevel) {
    READ_SCREEN("read_screen", RiskLevel.P0_READ),
    OPEN_APP("open_app", RiskLevel.P2_USER_SESSION),
    DRAFT_CALL("draft_call", RiskLevel.P4_EXTERNAL_ACTION),
    DRAFT_SMS("draft_sms", RiskLevel.P4_EXTERNAL_ACTION),
    CLEAR_CHAT("clear_chat_history", RiskLevel.P6_SOVEREIGN),
    WIPE_MEMORIES("wipe_non_l0_memories", RiskLevel.P6_SOVEREIGN);

    companion object {
        fun fromId(id: String): WaifuTool? = entries.firstOrNull { it.id == id }
    }
}

/** The risk to show for a row. An unknown tool can never run, so it is shown as the highest level. */
val ActionProposalEntity.effectiveRisk: RiskLevel
    get() = WaifuTool.fromId(toolId)?.risk ?: RiskLevel.P6_SOVEREIGN

/** Zero once expired, and also when the time cannot be read. */
fun ActionProposalEntity.timeLeft(now: Instant = Instant.now()): Duration =
    try {
        Duration.between(now, Instant.parse(expiresAt)).coerceAtLeast(Duration.ZERO)
    } catch (e: DateTimeParseException) {
        Duration.ZERO
    }

/** What a tool did. [Done] only means it ran; [Done.verify] then checks what really happened. */
sealed interface ToolStep {
    class Done(val verify: suspend () -> ToolCheck) : ToolStep
    class Failed(val reason: String) : ToolStep
}

sealed interface ToolCheck {
    class Confirmed(val message: String) : ToolCheck
    class NotConfirmed(val reason: String) : ToolCheck
}

sealed interface RequestResult {
    data class NeedsApproval(val proposalId: String) : RequestResult
    data class Finished(val proposal: ActionProposalEntity) : RequestResult

    /** Nothing ran and the request was not changed. */
    data class NotHandled(val message: String) : RequestResult
}
