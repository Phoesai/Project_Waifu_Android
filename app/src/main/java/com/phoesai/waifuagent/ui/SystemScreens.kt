package com.phoesai.waifuagent.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.app.ActivityCompat

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** After a denial: false means Android will not show the permission dialog again. */
fun Context.canAskAgain(permission: String): Boolean =
    findActivity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission) } ?: false

/** Opens a system screen. Returns an error message, or null if it opened. */
fun Context.openScreen(intent: Intent): String? =
    try {
        startActivity(intent)
        null
    } catch (e: ActivityNotFoundException) {
        Log.w("SystemScreens", "No screen handles ${intent.action}")
        "This phone has no settings screen for that. Open Android Settings > Apps > Project Waifu."
    }

fun Context.appDetailsIntent(): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

fun Context.notificationSettingsIntent(): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
