package com.phoesai.waifuagent.accessibility

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.phoesai.waifuagent.data.ai.wrapUntrustedExternalData

sealed interface ScreenReadResult {
    data class Success(
        val packageName: String,
        val appLabel: String,
        val rawText: String,
        val hiddenPasswordFields: Int,
        /** A limit was reached, so part of the screen is missing. */
        val isTruncated: Boolean,
    ) : ScreenReadResult {
        /** The only form in which screen text may be given to an AI. */
        fun forAi(): String = wrapUntrustedExternalData("accessibility_screen", rawText)
    }

    data class Blocked(val reason: String) : ScreenReadResult
    data class Failed(val message: String) : ScreenReadResult
}

/** The few node properties the reader needs, so its limits and password rule can be tested without a phone. */
interface ScreenNode {
    val packageName: String?
    val isPassword: Boolean
    val isVisible: Boolean
    val text: String?
    val childCount: Int
    fun child(index: Int): ScreenNode?
    fun release()
}

/**
 * Collects the visible text of one window, once, within strict limits.
 *
 * Password fields are skipped with everything inside them. Android does not tell an accessibility
 * service whether a window uses FLAG_SECURE, so that is NOT detected here. The protection is this
 * password rule, the app blocklist, and refusing apps that cannot be identified.
 */
internal class ScreenTextCollector(
    private val maxNodes: Int = 250,
    private val maxDepth: Int = 16,
    private val maxChars: Int = 4_000,
) {
    class Result(val text: String, val hiddenPasswordFields: Int, val isTruncated: Boolean)

    private val lines = StringBuilder()
    private var lastLine = ""
    private var visited = 0
    private var hiddenPasswords = 0
    private var truncated = false

    /** Releases [root] and every node it visits. */
    fun collect(root: ScreenNode): Result {
        visit(root, root.packageName, depth = 0)
        return Result(lines.toString().trim(), hiddenPasswords, truncated)
    }

    private fun visit(node: ScreenNode, windowPackage: String?, depth: Int) {
        try {
            visited++
            if (node.packageName != windowPackage) return // embedded content from another app, not checked
            if (node.isPassword) {
                hiddenPasswords++
                addLine("[password field hidden]")
                return
            }
            if (node.isVisible) node.text?.let(::addLine)
            val children = node.childCount
            if (children > 0 && depth >= maxDepth) {
                truncated = true
                return
            }
            for (index in 0 until children) {
                if (visited >= maxNodes || lines.length >= maxChars) {
                    truncated = true
                    return
                }
                node.child(index)?.let { visit(it, windowPackage, depth + 1) }
            }
        } finally {
            node.release()
        }
    }

    private fun addLine(raw: String) {
        val line = raw.trim()
        if (line.isEmpty() || line == lastLine) return // a button and its label often repeat each other
        lastLine = line
        val room = maxChars - lines.length
        if (line.length >= room) truncated = true
        if (room > 0) lines.append(line.take(room)).append('\n')
    }
}

internal class AndroidScreenNode(private val node: AccessibilityNodeInfo) : ScreenNode {
    override val packageName: String? get() = node.packageName?.toString()
    override val isPassword: Boolean get() = node.isPassword
    override val isVisible: Boolean get() = node.isVisibleToUser
    override val text: String?
        get() = node.text?.toString()?.takeIf { it.isNotBlank() } ?: node.contentDescription?.toString()
    override val childCount: Int get() = node.childCount
    override fun child(index: Int): ScreenNode? = node.getChild(index)?.let(::AndroidScreenNode)

    /** Android 13+ manages these objects itself; older versions want them back exactly once. */
    override fun release() {
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) node.recycle()
    }
}
