package com.phoesai.waifuagent.data.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import com.phoesai.waifuagent.core.safety.BlockDecision
import com.phoesai.waifuagent.core.safety.SafetyPolicy
import com.phoesai.waifuagent.domain.burmeseDigitsToAscii
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LaunchableApp(val packageName: String, val label: String, val isBlocked: Boolean)

const val MAX_SMS_CHARS = 1_000

/** Apps with a launcher icon, except this one. Android shows them because of <queries> in the manifest. */
suspend fun loadLaunchableApps(context: Context, policy: SafetyPolicy): List<LaunchableApp> =
    withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val found = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            pm.queryIntentActivities(intent, 0)
        }
        val byName = Collator.getInstance()
        found.distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
            .map {
                val packageName = it.activityInfo.packageName
                val label = it.loadLabel(pm).toString().ifBlank { packageName }
                LaunchableApp(packageName, label, policy.isPackageBlocked(packageName, label) is BlockDecision.Blocked)
            }
            .sortedWith { a, b -> byName.compare(a.label, b.label) }
    }

/**
 * Returns digits with an optional leading +, or null if [raw] is not a plain phone number. * and # are
 * refused on purpose: a dialer can run codes like *#06# without waiting for the Call button.
 */
fun sanitizePhoneNumber(raw: String): String? {
    val number = burmeseDigitsToAscii(raw).filterNot {
        it.isWhitespace() || it in "-().\u2010\u2011\u2012\u2013" || it.category == CharCategory.FORMAT
    }
    return number.takeIf { PHONE_NUMBER.matches(it) }
}

private val PHONE_NUMBER = Regex("\\+?[0-9]{3,15}")

/** Opens the dialer with the number filled in. Only ACTION_CALL could place a call, and it is not used. */
fun dialIntent(number: String): Intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))

/** Opens the SMS app with a draft. Master still has to tap Send there. */
fun smsIntent(number: String, message: String): Intent =
    Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", message)

/** Starts [intent] outside this app. Returns what went wrong, or null if Android accepted it. */
internal fun Context.startOutside(intent: Intent, notFoundMessage: String): String? =
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    } catch (e: ActivityNotFoundException) {
        Log.w("DeviceShortcuts", "No app handles ${intent.action}")
        notFoundMessage
    } catch (e: SecurityException) {
        Log.w("DeviceShortcuts", "Not allowed to start ${intent.action}")
        "Android did not allow Project Waifu to open it."
    }
