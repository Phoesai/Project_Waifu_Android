package com.phoesai.waifuagent.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.phoesai.waifuagent.core.safety.BlockDecision
import com.phoesai.waifuagent.core.safety.SafetyPolicy
import java.lang.ref.WeakReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the visible text of the app in front, once per explicit request ([readCurrentScreenOnce]).
 * Between requests it only knows which app is in front. It never taps, types, records or logs text.
 */
class WaifuAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = WeakReference(this)
        AccessibilityState.onConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        event.packageName?.let { AccessibilityState.onAppChanged(it.toString()) }
    }

    override fun onInterrupt() = Unit // there is no spoken or other feedback to interrupt

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        if (instance?.get() === this) {
            instance = null
            AccessibilityState.onDisconnected()
        }
    }

    private fun read(policy: SafetyPolicy): ScreenReadResult {
        val root = rootInActiveWindow
            ?: return ScreenReadResult.Failed("Android gave no readable window. Some apps and screens do not allow it.")
        val node = AndroidScreenNode(root)
        val packageName = node.packageName
        val label = packageName?.let(::labelOf)
        val decision = policy.isPackageBlocked(packageName, label)
        if (packageName == null || decision is BlockDecision.Blocked) {
            node.release()
            return ScreenReadResult.Blocked((decision as? BlockDecision.Blocked)?.reason ?: "The app could not be identified.")
        }
        val collected = ScreenTextCollector().collect(node)
        if (collected.text.isEmpty()) return ScreenReadResult.Failed("No readable text was found in ${label ?: packageName}.")
        return ScreenReadResult.Success(
            packageName = packageName,
            appLabel = label ?: packageName,
            rawText = collected.text,
            hiddenPasswordFields = collected.hiddenPasswordFields,
            isTruncated = collected.isTruncated,
        )
    }

    private fun labelOf(packageName: String): String? =
        try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            Log.d(TAG, "App label not visible to this app")
            null
        }

    companion object {
        private const val TAG = "WaifuAccessibility"

        @Volatile
        private var instance: WeakReference<WaifuAccessibilityService>? = null

        /** One read of the app in front right now. Call it only for an explicit user request. */
        suspend fun readCurrentScreenOnce(safetyPolicy: SafetyPolicy): ScreenReadResult {
            val service = instance?.get()
            val result = if (service == null) {
                ScreenReadResult.Failed("The accessibility service is not connected.")
            } else {
                withContext(Dispatchers.Default) {
                    try {
                        service.read(safetyPolicy)
                    } catch (e: RuntimeException) { // e.g. the window closed while it was being read
                        Log.w(TAG, "Screen read failed (${e.javaClass.simpleName})")
                        ScreenReadResult.Failed("Reading the screen failed (${e.javaClass.simpleName}).")
                    }
                }
            }
            AccessibilityState.onReadFinished(result)
            return result
        }

        /** Whether the user switched the service on. It can still take a moment to connect. */
        fun isServiceEnabledInSettings(context: Context): Boolean {
            val ours = ComponentName(context, WaifuAccessibilityService::class.java)
            return try {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                    .orEmpty()
                    .split(':')
                    .any { ComponentName.unflattenFromString(it) == ours }
            } catch (e: RuntimeException) {
                Log.w(TAG, "Accessibility setting is not readable (${e.javaClass.simpleName})")
                AccessibilityState.onError("This phone did not say whether the accessibility service is on.")
                false
            }
        }
    }
}
