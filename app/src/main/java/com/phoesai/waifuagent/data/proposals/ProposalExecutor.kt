package com.phoesai.waifuagent.data.proposals

import android.util.Log
import com.phoesai.waifuagent.data.db.ActionProposalEntity
import com.phoesai.waifuagent.data.db.nowIsoUtc
import com.phoesai.waifuagent.data.memory.DbResult
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.safety.PermissionMode
import com.phoesai.waifuagent.data.safety.SafetyPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * The only way to run a [WaifuTool]. Every request is saved first, so the Action Audit shows it whatever
 * happens. P4 and up run only after [approve], and P6 only with its second confirmation.
 *
 * Each step is saved only if the row is still in the step before, so nothing can run twice.
 */
class ProposalExecutor(
    private val repository: WaifuRepository,
    private val policy: () -> SafetyPolicy,
    private val run: suspend (WaifuTool, ActionProposalEntity) -> ToolStep,
) {
    /** Not tied to a screen: leaving the app must not cut off an action halfway. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Records the request, then runs it, asks for approval or refuses it, as set in CONTROL. */
    suspend fun request(
        tool: WaifuTool,
        personaId: String,
        title: String,
        description: String,
        payload: String = "{}",
    ): RequestResult = detached {
        val created = repository.createActionProposal(personaId, tool.id, title, description, tool.risk, payload)
        val proposal = when (created) {
            is DbResult.Failure -> return@detached RequestResult.NotHandled(created.message)
            is DbResult.Success -> created.value
        }
        when (policy().modeFor(tool.risk)) {
            PermissionMode.ASK -> RequestResult.NeedsApproval(proposal.id)
            PermissionMode.ALLOW -> execute(tool, proposal, approvedAt = null)
            PermissionMode.DISABLED -> fail(proposal, disabledMessage(tool))
        }
    }

    /** Call only when Master tapped Approve for this proposal. */
    suspend fun approve(proposalId: String, confirmedStepTwo: Boolean = false): RequestResult = detached {
        val proposal = when (val loaded = repository.getActionProposal(proposalId)) {
            is DbResult.Failure -> return@detached RequestResult.NotHandled(loaded.message)
            is DbResult.Success -> loaded.value
        }
        val tool = WaifuTool.fromId(proposal.toolId)
        when {
            proposal.status != ProposalStatus.PENDING.name ->
                RequestResult.NotHandled("This request was already handled.")
            tool == null -> fail(proposal, "This version of the app has no tool called \"${proposal.toolId}\".")
            proposal.timeLeft().isZero -> fail(proposal, "Expired (15 min TTL)")
            policy().modeFor(tool.risk) == PermissionMode.DISABLED -> fail(proposal, disabledMessage(tool))
            tool.risk.needsTwoSteps && !confirmedStepTwo ->
                RequestResult.NotHandled("This action needs the second confirmation.")
            else -> execute(tool, proposal, approvedAt = nowIsoUtc())
        }
    }

    suspend fun cancel(proposalId: String): RequestResult = detached {
        when (val loaded = repository.getActionProposal(proposalId)) {
            is DbResult.Failure -> RequestResult.NotHandled(loaded.message)
            is DbResult.Success ->
                if (loaded.value.status != ProposalStatus.PENDING.name) {
                    RequestResult.NotHandled("This request was already handled.")
                } else {
                    finish(loaded.value, ProposalStatus.REJECTED, "Cancelled by Master")
                }
        }
    }

    private suspend fun execute(tool: WaifuTool, proposal: ActionProposalEntity, approvedAt: String?): RequestResult {
        check(approvedAt != null || !tool.risk.alwaysAsks) { "${tool.id} needs approval" }
        var current = proposal
        suspend fun moveTo(next: ActionProposalEntity): String? =
            when (val saved = repository.updateActionProposalState(current, next)) {
                is DbResult.Failure -> saved.message
                is DbResult.Success -> {
                    current = saved.value
                    null
                }
            }

        moveTo(current.copy(status = ProposalStatus.APPROVED.name, approvedAt = approvedAt))
            ?.let { return RequestResult.NotHandled(it) }
        moveTo(current.copy(status = ProposalStatus.EXECUTING.name))?.let { return RequestResult.NotHandled(it) }

        return try {
            when (val step = run(tool, current)) {
                is ToolStep.Failed -> fail(current, step.reason)
                is ToolStep.Done -> {
                    moveTo(current.copy(status = ProposalStatus.VERIFYING.name, executedAt = nowIsoUtc()))
                        ?.let { return RequestResult.NotHandled("The action ran, but its result was not saved: $it") }
                    when (val check = step.verify()) {
                        is ToolCheck.Confirmed ->
                            finish(current.copy(verifiedAt = nowIsoUtc()), ProposalStatus.SUCCESS, check.message)
                        is ToolCheck.NotConfirmed -> fail(current, check.reason)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "${tool.id} failed (${e.javaClass.simpleName})")
            fail(current, "Failed with an unexpected error (${e.javaClass.simpleName}).")
        }
    }

    private suspend fun fail(proposal: ActionProposalEntity, reason: String): RequestResult =
        finish(proposal, ProposalStatus.FAILED, reason)

    private suspend fun finish(proposal: ActionProposalEntity, status: ProposalStatus, message: String): RequestResult {
        val next = proposal.copy(status = status.name, resultMessage = message)
        return when (val saved = repository.updateActionProposalState(proposal, next)) {
            is DbResult.Failure -> RequestResult.NotHandled("$message (Not saved in the audit: ${saved.message})")
            is DbResult.Success -> RequestResult.Finished(saved.value)
        }
    }

    private fun disabledMessage(tool: WaifuTool) =
        "${tool.risk.name.replace('_', ' ')} is DISABLED in CONTROL > Permissions & Safety."

    private suspend fun <T> detached(block: suspend () -> T): T = scope.async { block() }.await()

    private companion object {
        const val TAG = "ProposalExecutor"
    }
}
