package com.phoesai.waifuagent.assist

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.phoesai.waifuagent.ui.openScreen

enum class DefaultAssistantStatus { Default, NotDefault, Unknown }

object AssistantRoleHelper {
    private const val TAG = "AssistantRoleHelper"

    /** Not a public constant, and not readable on every phone. */
    private const val SECURE_ASSISTANT = "assistant"

    fun status(context: Context): DefaultAssistantStatus =
        roleStatus(context) ?: secureSettingStatus(context)

    /** Null when this Android version, or this phone, cannot answer. */
    private fun roleStatus(context: Context): DefaultAssistantStatus? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return try {
            val roles = context.getSystemService(RoleManager::class.java)
            when {
                roles == null || !roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT) -> null
                roles.isRoleHeld(RoleManager.ROLE_ASSISTANT) -> DefaultAssistantStatus.Default
                else -> DefaultAssistantStatus.NotDefault
            }
        } catch (e: RuntimeException) { // includes SecurityException
            Log.w(TAG, "Assistant role check failed (${e.javaClass.simpleName})")
            null
        }
    }

    private fun secureSettingStatus(context: Context): DefaultAssistantStatus {
        val value = try {
            Settings.Secure.getString(context.contentResolver, SECURE_ASSISTANT)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Assistant setting is not readable (${e.javaClass.simpleName})")
            null
        }
        return when {
            value == null -> DefaultAssistantStatus.Unknown
            ComponentName.unflattenFromString(value)?.packageName == context.packageName -> DefaultAssistantStatus.Default
            else -> DefaultAssistantStatus.NotDefault
        }
    }

    fun buildVoiceAssistSettingsIntent(): Intent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)

    /** Opens the assistant picker, or the default apps list. Returns an error message, or null if one opened. */
    fun openAssistantSettings(context: Context): String? {
        if (context.openScreen(buildVoiceAssistSettingsIntent()) == null) return null
        return context.openScreen(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    }
}
