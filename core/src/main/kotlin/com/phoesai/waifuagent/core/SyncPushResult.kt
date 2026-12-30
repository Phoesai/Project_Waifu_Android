package com.phoesai.waifuagent.core

/**
 * Outcome of a cloud sync push attempt (pure Kotlin, zero Android dependencies).
 */
sealed class SyncPushResult {
    /** Sync completed against the remote store. */
    data class Synced(val summary: String = "") : SyncPushResult()

    /** Sync was skipped because credentials are missing or the client is unconfigured offline. */
    data object SkippedOffline : SyncPushResult()

    /** Sync failed due to a real Keystore, network, HTTP, SQL, or unexpected error. */
    data class Failed(val error: Throwable) : SyncPushResult()
}
