package com.phoesai.waifuagent.data.channel

/**
 * Honest connection state for a remote channel (e.g., Telegram Bot bridge),
 * ported from `Phoesai/My_AI_Waifu`'s `ChannelConnectionState.kt`.
 */
sealed interface ChannelConnectionState {
    /** Disabled by user. */
    data object Off : ChannelConnectionState

    /** Missing bot token, revoked token, or owner chat ID not yet bound. */
    data object NeedsBinding : ChannelConnectionState

    /** Actively establishing long-polling / verifying credentials. */
    data object Connecting : ChannelConnectionState

    /** Live connection confirmed by the remote API. */
    data object Connected : ChannelConnectionState

    /** Last connection attempt failed with an honest error message. */
    data class Failed(val message: String) : ChannelConnectionState
}

/** Minimal peer identity for a single remote conversation. */
data class ChannelPeer(
    val channelId: String,
    val chatId: String,
    val senderId: String,
) {
    val threadId: String get() = "$channelId:$chatId:$senderId"
}

/**
 * Inbound message record from a remote channel before dispatch.
 * Mirrors the safety invariants of `My_AI_Waifu`'s `ChannelInbox`:
 * - Only messages from the bound owner are accepted; everyone else is ignored.
 * - Remote channels never auto-approve `P4+` actions (`alwaysAsk = true`).
 */
data class PendingChannelMessage(
    val messageId: String,
    val peer: ChannelPeer,
    val text: String,
    val replyToAskId: String? = null,
    val noticeOnly: Boolean = false,
)

/** Result of checking an inbound remote message against owner & stop rules. */
sealed interface ChannelDispatchDecision {
    data class ForwardToTask(
        val message: PendingChannelMessage,
        val requiresUserConfirmation: Boolean = true,
    ) : ChannelDispatchDecision

    data class StopThread(val peer: ChannelPeer) : ChannelDispatchDecision
    data class ReplyNotice(val peer: ChannelPeer, val text: String) : ChannelDispatchDecision
    data object Ignored : ChannelDispatchDecision
}

/**
 * Pure Kotlin routing & safety guard for the Telegram Bot channel bridge.
 * Zero Android dependencies — ready to move into `:core` after Task 3.1 merges.
 */
object TelegramChannelGuard {
    const val CHANNEL_ID = "telegram"

    private val STOP_COMMANDS = setOf("/stop", "stop", "cancel")

    fun evaluate(
        boundOwnerId: String?,
        senderId: String?,
        chatId: String?,
        messageId: String,
        text: String?,
        activeAskId: String? = null,
        hasUnsupportedAttachment: Boolean = false,
    ): ChannelDispatchDecision {
        if (boundOwnerId.isNullOrBlank() || senderId.isNullOrBlank() || chatId.isNullOrBlank()) {
            return ChannelDispatchDecision.Ignored
        }
        // Owner-only lock: ignore messages from anyone other than the bound owner.
        if (senderId != boundOwnerId) {
            return ChannelDispatchDecision.Ignored
        }

        val peer = ChannelPeer(CHANNEL_ID, chatId, senderId)
        val trimmed = text?.trim().orEmpty()

        if (hasUnsupportedAttachment && trimmed.isEmpty()) {
            return ChannelDispatchDecision.ReplyNotice(
                peer = peer,
                text = "Unsupported attachment type. Send plain text commands for now.",
            )
        }
        if (trimmed.isEmpty()) {
            return ChannelDispatchDecision.Ignored
        }

        if (trimmed.lowercase() in STOP_COMMANDS) {
            return ChannelDispatchDecision.StopThread(peer)
        }

        return ChannelDispatchDecision.ForwardToTask(
            message = PendingChannelMessage(
                messageId = messageId,
                peer = peer,
                text = trimmed,
                replyToAskId = activeAskId,
            ),
            // Remote channels never bypass P4+ approval gates.
            requiresUserConfirmation = true,
        )
    }
}
