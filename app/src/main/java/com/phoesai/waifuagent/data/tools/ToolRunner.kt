package com.phoesai.waifuagent.data.tools

import android.content.Context
import android.widget.Toast
import com.phoesai.waifuagent.accessibility.AccessibilityState
import com.phoesai.waifuagent.accessibility.ScreenReadResult
import com.phoesai.waifuagent.accessibility.WaifuAccessibilityService
import com.phoesai.waifuagent.data.db.ActionProposalEntity
import com.phoesai.waifuagent.data.memory.DbResult
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.proposals.ToolCheck
import com.phoesai.waifuagent.data.proposals.ToolStep
import com.phoesai.waifuagent.data.proposals.WaifuTool
import com.phoesai.waifuagent.data.safety.BlockDecision
import com.phoesai.waifuagent.data.safety.SafetyPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import org.json.JSONObject

/** The data each tool needs, as stored in `action_proposals.payload`. */
object ToolPayload {
    fun openApp(packageName: String, label: String): String =
        JSONObject().put("package", packageName).put("app", label).toString()

    fun call(number: String): String = JSONObject().put("number", number).toString()

    fun sms(number: String, message: String): String =
        JSONObject().put("number", number).put("message", message).toString()

    /** Readable name and value pairs. A payload that is not valid JSON is shown as it is. */
    fun describe(payload: String): List<Pair<String, String>> =
        try {
            val json = JSONObject(payload)
            json.keys().asSequence().map { it to json.optString(it) }.toList()
        } catch (e: JSONException) {
            listOf("data" to payload)
        }
}

/**
 * Does the work for ProposalExecutor, which must be the only caller. A payload may come from cloud sync,
 * so it is checked again here, and an app that was blocked in the meantime stays closed.
 */
class ToolRunner(
    private val context: Context,
    private val repository: WaifuRepository,
    private val policy: () -> SafetyPolicy,
    private val isAppInFront: () -> Boolean,
    private val beforeChatClear: () -> Unit,
    private val afterDataDeleted: () -> Unit,
) {
    suspend fun run(tool: WaifuTool, proposal: ActionProposalEntity): ToolStep {
        val payload = try {
            JSONObject(proposal.payload)
        } catch (e: JSONException) {
            return ToolStep.Failed("The request data could not be read.")
        }
        return when (tool) {
            WaifuTool.READ_SCREEN -> readScreen()
            WaifuTool.OPEN_APP -> openApp(payload.optString("package"))
            WaifuTool.DRAFT_CALL -> draftCall(payload.optString("number"))
            WaifuTool.DRAFT_SMS -> draftSms(payload.optString("number"), payload.optString("message"))
            WaifuTool.CLEAR_CHAT -> clearChat()
            WaifuTool.WIPE_MEMORIES -> wipeMemories()
        }
    }

    /** Tapped inside this app, so Master first gets a few seconds to switch to the app to read. */
    private suspend fun readScreen(): ToolStep {
        if (!AccessibilityState.state.value.isConnected) {
            return ToolStep.Failed("The accessibility service is not connected. Turn it on in TOOLS.")
        }
        if (!AccessibilityState.tryStartRead()) return ToolStep.Failed("A screen read is already waiting.")
        val result = try {
            Toast.makeText(context, "Switch to the app to read. Reading once in 5 seconds.", Toast.LENGTH_LONG).show()
            delay(SCREEN_READ_DELAY_MS)
            if (isAppInFront()) {
                ScreenReadResult.Failed("Project Waifu was still in front. Switch to the other app before the 5 seconds end.")
                    .also(AccessibilityState::onReadFinished)
            } else {
                WaifuAccessibilityService.readCurrentScreenOnce(policy())
            }
        } finally {
            AccessibilityState.endRead()
        }
        // The text itself stays in memory: the audit, which syncs to the cloud, only gets its size.
        return when (result) {
            is ScreenReadResult.Blocked -> ToolStep.Failed("Blocked: ${result.reason}")
            is ScreenReadResult.Failed -> ToolStep.Failed(result.message)
            is ScreenReadResult.Success ->
                confirmed("Read ${result.rawText.length} characters from ${result.appLabel}. The text is not stored.")
        }
    }

    private suspend fun openApp(packageName: String): ToolStep {
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(packageName)
            ?: return ToolStep.Failed("That app is not installed or cannot be opened.")
        val label = intent.resolveActivityInfo(pm, 0)?.loadLabel(pm)?.toString() ?: packageName
        val decision = policy().isPackageBlocked(packageName, label)
        if (decision is BlockDecision.Blocked) return ToolStep.Failed("Blocked: ${decision.reason}")
        context.startOutside(intent, "$label could not be opened.")?.let { return ToolStep.Failed(it) }
        return ToolStep.Done { checkLeft(label, "Opened $label (cannot verify post-launch UI state)") }
    }

    private fun draftCall(rawNumber: String): ToolStep {
        val number = sanitizePhoneNumber(rawNumber) ?: return ToolStep.Failed("The phone number is not valid.")
        context.startOutside(dialIntent(number), "No phone app could open the number.")?.let { return ToolStep.Failed(it) }
        return ToolStep.Done {
            checkLeft("The phone app", "Opened the phone app with the number. No call is placed until Master taps Call.")
        }
    }

    private fun draftSms(rawNumber: String, message: String): ToolStep {
        val number = sanitizePhoneNumber(rawNumber) ?: return ToolStep.Failed("The phone number is not valid.")
        if (message.isBlank() || message.length > MAX_SMS_CHARS) return ToolStep.Failed("The message is empty or too long.")
        context.startOutside(smsIntent(number, message), "No SMS app could open the draft.")
            ?.let { return ToolStep.Failed(it) }
        return ToolStep.Done {
            checkLeft("The SMS app", "Opened an SMS draft. Nothing is sent until Master taps Send.")
        }
    }

    private suspend fun clearChat(): ToolStep {
        val conversationId = when (val conversation = repository.getOrCreateDefaultConversation()) {
            is DbResult.Failure -> return ToolStep.Failed(conversation.message)
            is DbResult.Success -> conversation.value.id
        }
        beforeChatClear()
        val deleted = repository.softDeleteConversationMessages(conversationId)
        afterDataDeleted()
        if (deleted is DbResult.Failure) return ToolStep.Failed(deleted.message)
        return ToolStep.Done {
            checkEmpty(repository.countActiveMessages(conversationId), "messages", "Chat cleared: 0 messages left.")
        }
    }

    private suspend fun wipeMemories(): ToolStep {
        val deleted = when (val result = repository.softDeleteNonL0Memories()) {
            is DbResult.Failure -> return ToolStep.Failed(result.message)
            is DbResult.Success -> result.value
        }
        afterDataDeleted()
        return ToolStep.Done {
            checkEmpty(repository.countActiveNonL0Memories(), "L1–L7 memories", "Deleted $deleted memories (L1–L7). L0 was not changed.")
        }
    }

    private fun checkEmpty(left: DbResult<Int>, what: String, success: String): ToolCheck = when (left) {
        is DbResult.Failure -> ToolCheck.NotConfirmed("Could not check the result: ${left.message}")
        is DbResult.Success ->
            if (left.value == 0) ToolCheck.Confirmed(success) else ToolCheck.NotConfirmed("${left.value} $what are still there.")
    }

    /** Android can drop a start without an error, so check that this app really went to the background. */
    private suspend fun checkLeft(what: String, success: String): ToolCheck {
        val left = withTimeoutOrNull(OPEN_TIMEOUT_MS) { while (isAppInFront()) delay(100) }
        return if (left != null) {
            ToolCheck.Confirmed(success)
        } else {
            ToolCheck.NotConfirmed("$what did not come to the front, so it may not have opened.")
        }
    }

    private fun confirmed(message: String) = ToolStep.Done { ToolCheck.Confirmed(message) }

    private companion object {
        const val SCREEN_READ_DELAY_MS = 5_000L
        const val OPEN_TIMEOUT_MS = 4_000L
    }
}
