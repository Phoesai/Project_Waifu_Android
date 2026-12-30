package com.phoesai.waifuagent.data.safety

/**
 * Re-exported from `:core` so existing `:app` callers continue to compile cleanly.
 * Because [ActionPass]'s constructor is `internal` to `:core`, `:app` code cannot forge an
 * instance and must obtain one through [ActionGate.checkAndIssue].
 */
typealias ActionPass = com.phoesai.waifuagent.core.safety.ActionPass
typealias ActionPassResult = com.phoesai.waifuagent.core.safety.ActionPassResult
typealias ActionGate = com.phoesai.waifuagent.core.safety.ActionGate
