package com.phoesai.waifuagent.core.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyPolicyTest {

    private val ownPkg = "com.phoesai.waifuagent"

    private fun defaultPolicy(userBlocked: Set<String> = emptySet()) =
        SafetyPolicy(ownPackage = ownPkg, userBlockedPackages = userBlocked)

    // --- RiskLevel P0-P6 ladder ---

    @Test
    fun riskLadderEnforcesAlwaysAsksForP4AndUp() {
        val autoEligible = listOf(
            RiskLevel.P0_READ,
            RiskLevel.P1_SAFE_WRITE,
            RiskLevel.P2_USER_SESSION,
            RiskLevel.P3_DATA_MUTATION,
        )
        val alwaysAsk = listOf(
            RiskLevel.P4_EXTERNAL_ACTION,
            RiskLevel.P5_SYSTEM_OPS,
            RiskLevel.P6_SOVEREIGN,
        )

        autoEligible.forEach { risk ->
            assertFalse("${risk.name} should not force ask", risk.alwaysAsks)
            assertFalse("${risk.name} should not need two steps", risk.needsTwoSteps)
            assertEquals(PermissionMode.ALLOW, risk.defaultMode)
            assertEquals(PermissionMode.entries, risk.allowedModes)
        }

        alwaysAsk.forEach { risk ->
            assertTrue("${risk.name} must always ask", risk.alwaysAsks)
            assertEquals(PermissionMode.ASK, risk.defaultMode)
            assertEquals(listOf(PermissionMode.ASK, PermissionMode.DISABLED), risk.allowedModes)
        }
    }

    @Test
    fun onlyP6SovereignRequiresTwoSteps() {
        RiskLevel.entries.forEach { risk ->
            assertEquals(risk == RiskLevel.P6_SOVEREIGN, risk.needsTwoSteps)
        }
    }

    @Test
    fun riskLevelFromNameMatchesExactEntryOrNull() {
        assertEquals(RiskLevel.P0_READ, RiskLevel.fromName("P0_READ"))
        assertEquals(RiskLevel.P6_SOVEREIGN, RiskLevel.fromName("P6_SOVEREIGN"))
        assertNull(RiskLevel.fromName("P9_UNKNOWN"))
        assertNull(RiskLevel.fromName(null))
    }

    // --- SafetyPolicy mode coercion ---

    @Test
    fun p4AndUpCannotBeForcedToAllowViaConstructorOrWithMode() {
        val p4Plus = listOf(
            RiskLevel.P4_EXTERNAL_ACTION,
            RiskLevel.P5_SYSTEM_OPS,
            RiskLevel.P6_SOVEREIGN,
        )
        val forged = SafetyPolicy(
            ownPackage = ownPkg,
            modes = p4Plus.associateWith { PermissionMode.ALLOW },
        )

        p4Plus.forEach { risk ->
            assertEquals(PermissionMode.ASK, forged.modeFor(risk))
            assertEquals(PermissionMode.ASK, defaultPolicy().withMode(risk, PermissionMode.ALLOW).modeFor(risk))
        }
    }

    @Test
    fun p4AndUpCanStillBeDisabled() {
        val policy = defaultPolicy()
            .withMode(RiskLevel.P4_EXTERNAL_ACTION, PermissionMode.DISABLED)
            .withMode(RiskLevel.P6_SOVEREIGN, PermissionMode.DISABLED)

        assertEquals(PermissionMode.DISABLED, policy.modeFor(RiskLevel.P4_EXTERNAL_ACTION))
        assertEquals(PermissionMode.DISABLED, policy.modeFor(RiskLevel.P6_SOVEREIGN))
    }

    // --- Blocklist & fail-closed checks ---

    @Test
    fun emptyOrUnknownPackageFailsClosed() {
        val policy = defaultPolicy()
        assertTrue(policy.isPackageBlocked(null) is BlockDecision.Blocked)
        assertTrue(policy.isPackageBlocked("") is BlockDecision.Blocked)
        assertTrue(policy.isPackageBlocked("   ") is BlockDecision.Blocked)
    }

    @Test
    fun ownPackageIsBlockedCaseInsensitively() {
        val policy = defaultPolicy()
        assertTrue(policy.isPackageBlocked(ownPkg) is BlockDecision.Blocked)
        assertTrue(policy.isPackageBlocked(ownPkg.uppercase()) is BlockDecision.Blocked)
    }

    @Test
    fun builtInSystemAndHyperOsPackagesAreBlocked() {
        val policy = defaultPolicy()
        val systemPackages = listOf(
            "com.android.systemui",
            "com.android.settings",
            "com.miui.securitycenter",
            "com.lbe.security.miui",
        )
        systemPackages.forEach { pkg ->
            assertTrue("$pkg must be blocked", policy.isPackageBlocked(pkg) is BlockDecision.Blocked)
        }
    }

    @Test
    fun builtInBankingPaymentMyanmarWalletsAndPasswordManagersAreBlocked() {
        val policy = defaultPolicy()
        val blocked = listOf(
            "com.kbzbank.kpaycustomer" to "KBZ Pay",
            "mm.com.wavemoney.wavepay" to "WavePay",
            "com.ayabank.mobile" to "AYA Mobile",
            "com.example.utility" to "AYA Pay",
            "com.cbpay.customer" to "CB Pay",
            "com.example.onepay" to null,
            "com.example.uabpay" to null,
            "com.okdollar.app" to null,
            "com.digitalkyat.wallet" to null,
            "com.paypal.android.p2pmobile" to "PayPal",
            "com.binance.dev" to "Binance",
            "com.x8bit.bitwarden" to "Bitwarden",
            "com.onepassword.android" to "1Password",
        )
        blocked.forEach { (pkg, label) ->
            assertTrue(
                "$pkg ($label) must be blocked",
                policy.isPackageBlocked(pkg, label) is BlockDecision.Blocked,
            )
        }
    }

    @Test
    fun userBlockedPackagesAreBlockedCaseInsensitively() {
        val policy = defaultPolicy(userBlocked = setOf("com.example.PrivateNotes"))
        assertTrue(policy.isPackageBlocked("com.example.privatenotes") is BlockDecision.Blocked)
    }

    @Test
    fun benignAppIsAllowed() {
        val policy = defaultPolicy()
        assertEquals(BlockDecision.Allowed, policy.isPackageBlocked("com.android.chrome", "Chrome"))
    }

    // --- ActionGate enforcement ---

    @Test
    fun actionGateDeniesBlockedPackageEvenWhenUserApproved() {
        val policy = defaultPolicy()
        val targets = listOf(
            "" to null,
            "com.miui.securitycenter" to "Security",
            "com.kbzbank.kpaycustomer" to "KBZ Pay",
            ownPkg to "Waifu",
        )
        targets.forEach { (pkg, label) ->
            val result = ActionGate.checkAndIssue(
                policy = policy,
                risk = RiskLevel.P0_READ,
                targetPackage = pkg,
                appLabel = label,
                userApproved = true,
                nowEpochMs = 1000L,
            )
            assertTrue("Expected Denied for $pkg, got $result", result is ActionPassResult.Denied)
        }
    }

    @Test
    fun actionGateDeniesDisabledRiskEvenWhenUserApproved() {
        val policy = defaultPolicy().withMode(RiskLevel.P2_USER_SESSION, PermissionMode.DISABLED)
        val result = ActionGate.checkAndIssue(
            policy = policy,
            risk = RiskLevel.P2_USER_SESSION,
            targetPackage = "com.android.chrome",
            userApproved = true,
        )
        assertTrue(result is ActionPassResult.Denied)
    }

    @Test
    fun actionGateRequiresApprovalForP4PlusAndMentionsTwoStepsForP6() {
        val policy = defaultPolicy()

        val p4 = ActionGate.checkAndIssue(policy, RiskLevel.P4_EXTERNAL_ACTION, userApproved = false)
        assertTrue(p4 is ActionPassResult.NeedsApproval)
        assertEquals(RiskLevel.P4_EXTERNAL_ACTION, (p4 as ActionPassResult.NeedsApproval).riskLevel)

        val p5 = ActionGate.checkAndIssue(policy, RiskLevel.P5_SYSTEM_OPS, userApproved = false)
        assertTrue(p5 is ActionPassResult.NeedsApproval)

        val p6 = ActionGate.checkAndIssue(policy, RiskLevel.P6_SOVEREIGN, userApproved = false)
        assertTrue(p6 is ActionPassResult.NeedsApproval)
        assertTrue((p6 as ActionPassResult.NeedsApproval).reason.contains("two-step", ignoreCase = true))
    }

    @Test
    fun actionGateRequiresApprovalWhenLowRiskSetToAsk() {
        val policy = defaultPolicy().withMode(RiskLevel.P1_SAFE_WRITE, PermissionMode.ASK)
        val result = ActionGate.checkAndIssue(policy, RiskLevel.P1_SAFE_WRITE, userApproved = false)
        assertTrue(result is ActionPassResult.NeedsApproval)
    }

    @Test
    fun actionGateIssuesActionPassForAllowedCalls() {
        val policy = defaultPolicy()

        val lowRisk = ActionGate.checkAndIssue(
            policy = policy,
            risk = RiskLevel.P0_READ,
            targetPackage = "com.android.chrome",
            userApproved = false,
            nowEpochMs = 42_000L,
        )
        assertTrue(lowRisk is ActionPassResult.Granted)
        val lowPass = (lowRisk as ActionPassResult.Granted).pass
        assertEquals(RiskLevel.P0_READ, lowPass.riskLevel)
        assertEquals("com.android.chrome", lowPass.targetPackage)
        assertFalse(lowPass.approvedByUser)
        assertEquals(42_000L, lowPass.grantedAtEpochMs)

        val approvedP6 = ActionGate.checkAndIssue(
            policy = policy,
            risk = RiskLevel.P6_SOVEREIGN,
            targetPackage = null,
            userApproved = true,
            nowEpochMs = 99_000L,
        )
        assertTrue(approvedP6 is ActionPassResult.Granted)
        val p6Pass = (approvedP6 as ActionPassResult.Granted).pass
        assertEquals(RiskLevel.P6_SOVEREIGN, p6Pass.riskLevel)
        assertNull(p6Pass.targetPackage)
        assertTrue(p6Pass.approvedByUser)
        assertEquals(99_000L, p6Pass.grantedAtEpochMs)
    }
}
