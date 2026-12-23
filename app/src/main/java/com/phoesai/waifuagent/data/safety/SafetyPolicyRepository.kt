package com.phoesai.waifuagent.data.safety

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PermissionMode { ASK, ALLOW, DISABLED }

/** The permission ladder from docs/UNIFIED_WAIFU_SPEC.md section 4. */
enum class RiskLevel {
    P0_READ,
    P1_SAFE_WRITE,
    P2_USER_SESSION,
    P3_DATA_MUTATION,
    P4_EXTERNAL_ACTION,
    P5_SYSTEM_OPS,
    P6_SOVEREIGN;

    /** P4 and up can never run without Master confirming that one action. */
    val alwaysAsks: Boolean get() = this >= P4_EXTERNAL_ACTION
    val needsTwoSteps: Boolean get() = this == P6_SOVEREIGN

    val allowedModes: List<PermissionMode>
        get() = if (alwaysAsks) listOf(PermissionMode.ASK, PermissionMode.DISABLED) else PermissionMode.entries
    val defaultMode: PermissionMode get() = if (alwaysAsks) PermissionMode.ASK else PermissionMode.ALLOW

    companion object {
        fun fromName(name: String?): RiskLevel? = entries.firstOrNull { it.name == name }
    }
}

sealed interface BlockDecision {
    data object Allowed : BlockDecision
    data class Blocked(val reason: String) : BlockDecision
}

/** An immutable snapshot of the safety settings. Its rules hold whatever was stored. */
data class SafetyPolicy(
    val ownPackage: String,
    val userBlockedPackages: Set<String> = emptySet(),
    private val modes: Map<RiskLevel, PermissionMode> = emptyMap(),
) {
    fun modeFor(risk: RiskLevel): PermissionMode =
        (modes[risk] ?: risk.defaultMode).let { if (it in risk.allowedModes) it else PermissionMode.ASK }

    internal fun withMode(risk: RiskLevel, mode: PermissionMode) = copy(modes = modes + (risk to mode))

    /** Fails closed: an app that cannot be identified is blocked. */
    fun isPackageBlocked(packageName: String?, appLabel: String? = null): BlockDecision {
        val pkg = packageName?.trim()?.lowercase().orEmpty()
        val name = appLabel?.takeIf { it.isNotBlank() } ?: pkg
        return when {
            pkg.isEmpty() -> BlockDecision.Blocked("The app in front could not be identified.")
            pkg == ownPackage.lowercase() -> BlockDecision.Blocked("Project Waifu does not read or control itself.")
            pkg in SYSTEM_PACKAGES -> BlockDecision.Blocked(
                "$name is protected: it can show notifications, passwords, App Lock or the lock screen.",
            )
            userBlockedPackages.any { it.equals(pkg, ignoreCase = true) } ->
                BlockDecision.Blocked("$name is on your blocked apps list.")
            PROTECTED_PATTERNS.any { it in pkg || it in compact(appLabel) } ->
                BlockDecision.Blocked("$name looks like a banking, payment, wallet or password app.")
            else -> BlockDecision.Allowed
        }
    }

    /** "AYA Pay" -> "ayapay", so a label matches the same patterns as a package name. */
    private fun compact(label: String?): String = label.orEmpty().lowercase().filter { it.isLetterOrDigit() }

    companion object {
        /** Heuristic: found anywhere in the package name or app name. Not a complete list of finance apps. */
        val PROTECTED_PATTERNS = listOf(
            "bank", "wallet", "kpay", "kbzpay", "wavepay", "wavemoney", "ayapay", "cbpay", "onepay", "uabpay",
            "okdollar", "digitalkyat", "alipay", "paypal", "venmo", "stripe", "binance", "coinbase", "crypto",
            "metamask", "authenticator", "authy", "bitwarden", "1password", "onepassword", "keepass", "lastpass",
            "dashlane",
        )

        /** Notifications, lock screen, password/biometric settings, and HyperOS Security / App Lock / permissions. */
        val SYSTEM_PACKAGES = setOf(
            "com.android.systemui",
            "com.android.settings",
            "com.miui.securitycenter",
            "com.lbe.security.miui",
        )
    }
}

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
