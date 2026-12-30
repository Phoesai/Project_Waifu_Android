package com.phoesai.waifuagent.ui

import com.phoesai.waifuagent.data.ai.AiProvider
import com.phoesai.waifuagent.data.ai.ChatMessage
import com.phoesai.waifuagent.data.ai.MessageRole
import com.phoesai.waifuagent.data.security.SecretId
import com.phoesai.waifuagent.data.security.SecretStatus
import com.phoesai.waifuagent.data.sync.SyncPhase
import com.phoesai.waifuagent.data.sync.SyncUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsSnapshotTest {

    @Test
    fun deriveAiDiagnosticsReportsNoRequestWhenEmpty() {
        val state = deriveAiDiagnostics(messages = emptyList(), missingAllKeys = false)

        assertEquals(AiDiagnosticsStatus.NO_REQUEST, state.status)
        assertEquals("NO RECENT REQUEST", formatAiBadge(state).label)
        assertEquals(DiagnosticsTone.NEUTRAL, formatAiBadge(state).tone)
    }

    @Test
    fun deriveAiDiagnosticsReportsMissingKeysHonestly() {
        val state = deriveAiDiagnostics(messages = emptyList(), missingAllKeys = true)

        assertEquals(AiDiagnosticsStatus.MISSING_KEYS, state.status)
        assertEquals("KEYS MISSING", formatAiBadge(state).label)
        assertEquals(DiagnosticsTone.WARNING, formatAiBadge(state).tone)
    }

    @Test
    fun deriveAiDiagnosticsReportsSuccessAndFallbackNotes() {
        val okMsg = ChatMessage(
            role = MessageRole.ASSISTANT,
            personaId = "alice",
            text = "Hello",
            providerUsed = AiProvider.GROQ,
            modelUsed = "llama-3.3-70b-versatile",
            fallbackNotes = listOf("Gemini: HTTP 429 quota exceeded"),
        )
        val state = deriveAiDiagnostics(messages = listOf(okMsg))

        assertEquals(AiDiagnosticsStatus.OK, state.status)
        assertEquals("Groq", state.providerName)
        assertEquals("llama-3.3-70b-versatile", state.model)
        assertEquals(1, state.fallbackNotes.size)
        assertEquals("FALLBACK USED", formatAiBadge(state).label)
        assertEquals(DiagnosticsTone.WARNING, formatAiBadge(state).tone)
    }

    @Test
    fun deriveAiDiagnosticsIgnoresLocalNoticesAndCapturesRealError() {
        val errMsg = ChatMessage(
            role = MessageRole.SYSTEM,
            personaId = "alice",
            text = "All configured AI providers failed. Bearer secret_token_12345678",
            isLocalNotice = false,
        )
        val localNotice = ChatMessage(
            role = MessageRole.SYSTEM,
            personaId = "alice",
            text = "Reminder removed: Drink water",
            isLocalNotice = true,
        )

        val state = deriveAiDiagnostics(messages = listOf(errMsg, localNotice))

        assertEquals(AiDiagnosticsStatus.ERROR, state.status)
        assertEquals("LAST ERROR", formatAiBadge(state).label)
        assertTrue(state.lastError.orEmpty().contains("[redacted]"))
        assertFalse(state.lastError.orEmpty().contains("secret_token_12345678"))
    }

    @Test
    fun formatTursoBadgeNeverFakesSynced() {
        assertEquals(
            "OFFLINE",
            formatTursoBadge(TursoDiagnosticsState(phase = SyncPhase.OK, isConfigured = false, lastSyncAt = "2026-12-30T00:00:00Z")).label,
        )
        assertEquals(
            "READY",
            formatTursoBadge(TursoDiagnosticsState(phase = SyncPhase.OK, isConfigured = true, lastSyncAt = null)).label,
        )
        assertEquals(
            "PENDING",
            formatTursoBadge(TursoDiagnosticsState(phase = SyncPhase.OK, isConfigured = true, pendingChanges = 3, lastSyncAt = "2026-12-30T00:00:00Z")).label,
        )
        assertEquals(
            "ERROR",
            formatTursoBadge(TursoDiagnosticsState(phase = SyncPhase.ERROR, isConfigured = true, lastError = "HTTP 401")).label,
        )
        assertEquals(
            "SYNCING",
            formatTursoBadge(TursoDiagnosticsState(phase = SyncPhase.SYNCING, isConfigured = true)).label,
        )
        assertEquals(
            "TESTING",
            formatTursoBadge(TursoDiagnosticsState(phase = SyncPhase.TESTING, isConfigured = true)).label,
        )
        assertEquals(
            "SYNCED",
            formatTursoBadge(TursoDiagnosticsState(phase = SyncPhase.OK, isConfigured = true, pendingChanges = 0, lastSyncAt = "2026-12-30T00:00:00Z")).label,
        )
    }

    @Test
    fun sanitizeDiagnosticDetailRedactsKeysAndTruncates() {
        val raw = "Failed with AIzaSyDUMMYKEY123456789 and gsk_abcdef12345678 and sk-or-v1-1234567890"
        val clean = sanitizeDiagnosticDetail(raw)

        assertFalse(clean.contains("AIzaSyDUMMYKEY123456789"))
        assertFalse(clean.contains("gsk_abcdef12345678"))
        assertFalse(clean.contains("sk-or-v1-1234567890"))
        assertTrue(clean.contains("[redacted]"))

        val longText = "x".repeat(300)
        assertEquals(220, sanitizeDiagnosticDetail(longText, maxLength = 220).length)
    }

    @Test
    fun keystoreSummaryCountsFlagsWithoutSecrets() {
        val keys = listOf(
            KeystoreKeyState(SecretId.GEMINI_API_KEY, "Gemini", SecretStatus.Saved),
            KeystoreKeyState(SecretId.GROQ_API_KEY, "Groq", SecretStatus.NotSet),
            KeystoreKeyState(SecretId.OPENROUTER_API_KEY, "OpenRouter", SecretStatus.Error("Keystore error")),
            KeystoreKeyState(SecretId.TURSO_DB_URL, "Turso URL", null),
        )

        val summary = formatKeystoreSummary(keys)
        assertEquals("1 saved · 1 not set · 1 error · 1 checking", summary)
        assertEquals("SAVED", formatKeystoreBadge(SecretStatus.Saved).label)
        assertEquals("NOT SET", formatKeystoreBadge(SecretStatus.NotSet).label)
        assertEquals("ERROR", formatKeystoreBadge(SecretStatus.Error("boom")).label)
        assertEquals("CHECKING", formatKeystoreBadge(null).label)
    }

    @Test
    fun snapshotHeadlineReportsActiveIssuesAndPermissionStates() {
        val snapshot = buildDiagnosticsSnapshot(
            ai = AiDiagnosticsState(status = AiDiagnosticsStatus.ERROR, lastError = "timeout"),
            syncUiState = SyncUiState(phase = SyncPhase.ERROR, lastError = "HTTP 500"),
            secretStatuses = mapOf(
                SecretId.TURSO_DB_URL to SecretStatus.Saved,
                SecretId.TURSO_AUTH_TOKEN to SecretStatus.Error("Unreadable"),
            ),
            permissions = listOf(
                PermissionCheckItem("overlay", "Overlay", "detail", PermissionCheckState.MISSING),
                PermissionCheckItem("autostart", "Autostart", "detail", PermissionCheckState.MANUAL),
            ),
        )

        val headline = formatDiagnosticsHeadline(snapshot)
        assertTrue(headline.contains("AI"))
        assertTrue(headline.contains("Turso"))
        assertTrue(headline.contains("Keystore (1)"))
        assertTrue(headline.contains("1 permission(s) off"))
        assertEquals("OFF", formatPermissionBadge(PermissionCheckState.MISSING).label)
        assertEquals("MANUAL", formatPermissionBadge(PermissionCheckState.MANUAL).label)
    }
}
