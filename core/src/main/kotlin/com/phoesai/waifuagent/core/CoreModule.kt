package com.phoesai.waifuagent.core

/**
 * Pure Kotlin JVM module anchor (zero Android dependencies), inspired by `My_AI_Waifu`'s `:core`.
 *
 * Next steps after CI verifies this module split:
 * - Move pure Kotlin domain logic (`SafetyPolicy`, `ActionPass`, `LocalCommandParser`,
 *   `PersonaDelegation`, `MemoryExtractor`, `StreamingMarkdown`) here for fast JVM unit tests.
 */
object CoreModule {
    const val NAME = "waifu-core"
}
