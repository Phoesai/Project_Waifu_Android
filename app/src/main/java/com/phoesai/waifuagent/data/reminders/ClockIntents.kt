package com.phoesai.waifuagent.data.reminders

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.util.Log

sealed interface ClockIntentResult {
    /** The Clock app's screen opened. Whether the user saves it there is unknown to this app. */
    data object Opened : ClockIntentResult
    data class Failed(val message: String) : ClockIntentResult
}

/** Hands alarms and timers to the phone's Clock app, always with its own UI visible. */
object ClockIntents {
    private const val TAG = "ClockIntents"
    private const val MAX_TIMER_SECONDS = 24 * 3600

    fun openSetAlarm(context: Context, hour24: Int, minute: Int, message: String?): ClockIntentResult {
        if (hour24 !in 0..23 || minute !in 0..59) return ClockIntentResult.Failed("That is not a valid alarm time.")
        return open(
            context,
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour24)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute),
            message,
        )
    }

    fun openSetTimer(context: Context, seconds: Int, message: String?): ClockIntentResult {
        if (seconds !in 1..MAX_TIMER_SECONDS) {
            return ClockIntentResult.Failed("Timers must be between 1 second and 24 hours.")
        }
        return open(context, Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds), message)
    }

    private fun open(context: Context, intent: Intent, message: String?): ClockIntentResult {
        intent.putExtra(AlarmClock.EXTRA_SKIP_UI, false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!message.isNullOrBlank()) intent.putExtra(AlarmClock.EXTRA_MESSAGE, message)
        if (intent.resolveActivity(context.packageManager) == null) {
            return ClockIntentResult.Failed("No Clock app on this phone accepts this request.")
        }
        return try {
            context.startActivity(intent)
            ClockIntentResult.Opened
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Clock app disappeared before it could open")
            ClockIntentResult.Failed("The Clock app could not be opened.")
        } catch (e: SecurityException) {
            Log.w(TAG, "Clock app refused the intent")
            ClockIntentResult.Failed("The Clock app did not allow this request.")
        }
    }
}
