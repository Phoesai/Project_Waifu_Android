package com.phoesai.waifuagent.data.diag

import java.util.Locale

/**
 * Duration of a single recorded startup step.
 */
data class StartupStep(
    val name: String,
    val durationMs: Double,
)

/**
 * Immutable snapshot produced by [StartupTimer.finish].
 */
data class StartupReport(
    val steps: List<StartupStep>,
    val totalMs: Double,
) {
    fun formatSummary(): String {
        val totalStr = formatMs(totalMs)
        if (steps.isEmpty()) return "Startup: $totalStr (no steps)"
        val breakdown = steps.joinToString(", ") { step -> "${step.name}=${formatMs(step.durationMs)}" }
        return "Startup: $totalStr ($breakdown)"
    }

    private fun formatMs(ms: Double): String =
        String.format(Locale.US, "%.1fms", ms.coerceAtLeast(0.0))
}

/**
 * Lightweight monotonic step timer for measuring `Application.onCreate` phases.
 * Accepts an injectable nanosecond clock so unit tests are completely deterministic.
 */
class StartupTimer(
    private val clockNanos: () -> Long = { System.nanoTime() },
) {
    private val lock = Any()
    private val startNanos: Long = clockNanos()
    private val steps = mutableListOf<StartupStep>()

    /**
     * Measures [block], records the elapsed duration under [name] even if it throws, and returns its result.
     */
    fun <T> measure(name: String, block: () -> T): T {
        val t0 = clockNanos()
        try {
            return block()
        } finally {
            val elapsedMs = ((clockNanos() - t0).coerceAtLeast(0L)) / NANOS_PER_MS
            synchronized(lock) {
                steps.add(StartupStep(name = name, durationMs = elapsedMs))
            }
        }
    }

    /**
     * Records an explicit duration in milliseconds under [name].
     */
    fun record(name: String, durationMs: Double) {
        synchronized(lock) {
            steps.add(StartupStep(name = name, durationMs = durationMs.coerceAtLeast(0.0)))
        }
    }

    /**
     * Returns an immutable [StartupReport] with all recorded steps and total elapsed time.
     */
    fun finish(): StartupReport {
        val totalMs = ((clockNanos() - startNanos).coerceAtLeast(0L)) / NANOS_PER_MS
        val snapshot = synchronized(lock) { steps.toList() }
        return StartupReport(steps = snapshot, totalMs = totalMs)
    }

    companion object {
        private const val NANOS_PER_MS = 1_000_000.0
    }
}
