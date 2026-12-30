package com.phoesai.waifuagent.core

/**
 * Pure-Kotlin sync state for offline-first memory records.
 *
 * Records default to [OFFLINE] until queued or confirmed with a remote backend.
 */
enum class SyncStatus {
    OFFLINE,
    PENDING,
    SYNCED,
    ERROR;

    fun needsSync(): Boolean = this == OFFLINE || this == PENDING

    fun isError(): Boolean = this == ERROR

    companion object {
        val DEFAULT: SyncStatus = OFFLINE

        fun fromRaw(raw: String?): SyncStatus {
            val normalized = raw?.trim()?.uppercase() ?: return DEFAULT
            return entries.firstOrNull { it.name == normalized } ?: DEFAULT
        }
    }
}
