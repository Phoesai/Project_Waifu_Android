package com.phoesai.waifuagent.data.safety

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Re-exported from `:core` to keep existing `:app` imports intact.
typealias PermissionMode = com.phoesai.waifuagent.core.safety.PermissionMode
typealias RiskLevel = com.phoesai.waifuagent.core.safety.RiskLevel
typealias BlockDecision = com.phoesai.waifuagent.core.safety.BlockDecision
typealias SafetyPolicy = com.phoesai.waifuagent.core.safety.SafetyPolicy

/** Stores the permission modes and the blocked apps. Nothing in here is secret. */
class SafetyPolicyRepository(context: Context) {
    private val ownPackage = context.packageName
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("waifu_safety_policy", Context.MODE_PRIVATE)

    private val _policy = MutableStateFlow(load())
    val policy: StateFlow<SafetyPolicy> = _policy.asStateFlow()

    /** Returns false and changes nothing for a mode the level does not allow, e.g. ALLOW for P4 and up. */
    fun setMode(risk: RiskLevel, mode: PermissionMode): Boolean {
        if (mode !in risk.allowedModes) return false
        _policy.value = _policy.value.withMode(risk, mode)
        prefs.edit().putString(modeKey(risk), mode.name).apply()
        return true
    }

    /** Returns what is wrong with [packageName], or null if it was added. */
    fun addBlockedPackage(packageName: String): String? {
        val name = packageName.trim()
        if (!PACKAGE_NAME.matches(name)) return "Type a full package name, like com.example.bank."
        saveBlocked(_policy.value.userBlockedPackages + name)
        return null
    }

    fun removeBlockedPackage(packageName: String) = saveBlocked(_policy.value.userBlockedPackages - packageName)

    /** Clears only what the user added. The built-in protection cannot be removed. */
    fun resetBlockedPackages() = saveBlocked(emptySet())

    private fun saveBlocked(packages: Set<String>) {
        _policy.value = _policy.value.copy(userBlockedPackages = packages)
        prefs.edit().putStringSet(BLOCKED_PACKAGES, packages).apply()
    }

    private fun load(): SafetyPolicy {
        val modes = RiskLevel.entries.mapNotNull { risk ->
            val stored = prefs.getString(modeKey(risk), null)
            PermissionMode.entries.firstOrNull { it.name == stored }?.let { risk to it }
        }.toMap()
        return SafetyPolicy(
            ownPackage = ownPackage,
            userBlockedPackages = prefs.getStringSet(BLOCKED_PACKAGES, null)?.toSet().orEmpty(),
            modes = modes,
        )
    }

    private fun modeKey(risk: RiskLevel) = "mode_${risk.name}"

    private companion object {
        const val BLOCKED_PACKAGES = "blocked_packages"
        val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    }
}
