package com.phoesai.waifuagent.data.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.phoesai.waifuagent.data.db.ReminderEntity

sealed interface ScheduleResult {
    data object Exact : ScheduleResult

    /** Scheduled, but Android may deliver it late because exact alarms are not allowed. */
    data object InexactFallback : ScheduleResult
    data object SkippedPast : ScheduleResult
    data class Failed(val message: String) : ScheduleResult
}

/** What really happened, in words for the user. */
fun ScheduleResult.describe(): String = when (this) {
    ScheduleResult.Exact -> "Exact alarm scheduled."
    ScheduleResult.InexactFallback ->
        "Exact alarms are not allowed, so Android may deliver it late. Allow them in ASSISTANT > Reminders."
    ScheduleResult.SkippedPast -> "The time has already passed, so no alarm was scheduled."
    is ScheduleResult.Failed -> "No alarm was scheduled: $message"
}

/** Schedules reminder notifications with AlarmManager. Scheduling the same reminder again replaces it. */
class ReminderScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)

    init {
        ensureChannel(appContext)
    }

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun schedule(reminder: ReminderEntity): ScheduleResult {
        if (reminder.completed || reminder.deletedAt != null) {
            return ScheduleResult.Failed("This reminder is already completed or deleted.")
        }
        val triggerMillis = ReminderTimes.parseIso(reminder.reminderTime)?.toEpochMilli()
            ?: return ScheduleResult.Failed("The saved reminder time is not valid.")
        if (triggerMillis <= System.currentTimeMillis()) return ScheduleResult.SkippedPast

        return try {
            val pending = PendingIntent.getBroadcast(
                appContext,
                requestCode(reminder.id),
                reminderIntent(reminder.id)
                    .putExtra(EXTRA_TITLE, reminder.title)
                    .putExtra(EXTRA_DESCRIPTION, reminder.description),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (canScheduleExact() && trySetExact(triggerMillis, pending)) {
                ScheduleResult.Exact
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
                ScheduleResult.InexactFallback
            }
        } catch (e: RuntimeException) { // e.g. SecurityException, or the 500 alarms per app limit
            Log.e(TAG, "Scheduling failed (${e.javaClass.simpleName})")
            ScheduleResult.Failed("Android did not accept the alarm: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** False when the permission was withdrawn between the check and the call. */
    private fun trySetExact(triggerMillis: Long, pending: PendingIntent): Boolean =
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm not allowed, using an inexact one")
            false
        }

    /** Cancels the alarm and removes the notification if it is already showing. */
    fun cancel(reminderId: String) {
        val pending = PendingIntent.getBroadcast(
            appContext,
            requestCode(reminderId),
            reminderIntent(reminderId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
        NotificationManagerCompat.from(appContext).cancel(requestCode(reminderId))
    }

    /** Screen where the user can allow exact alarms, or null where no such setting exists. */
    fun buildExactAlarmSettingsIntent(): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${appContext.packageName}"))
        } else {
            null
        }

    private fun reminderIntent(reminderId: String) =
        Intent(appContext, ReminderReceiver::class.java)
            .setAction(ACTION_FIRE)
            // Part of the intent's identity, so two ids with the same hashCode never share an alarm.
            .setData(Uri.fromParts("waifu-reminder", reminderId, null))
            .putExtra(EXTRA_REMINDER_ID, reminderId)

    companion object {
        private const val TAG = "ReminderScheduler"
        const val CHANNEL_ID = "waifu_reminders"
        const val ACTION_FIRE = "com.phoesai.waifuagent.action.REMINDER_FIRE"
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_TITLE = "reminder_title"
        const val EXTRA_DESCRIPTION = "reminder_description"

        /** Used both as the PendingIntent request code and as the notification id. */
        fun requestCode(reminderId: String): Int = reminderId.hashCode()

        fun ensureChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders you created in Project Waifu"
                enableVibration(true)
                setSound(
                    Settings.System.DEFAULT_NOTIFICATION_URI,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        /** True only if a reminder notification would really be shown right now. */
        fun canNotify(context: Context): Boolean {
            val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL_ID)
            return permitted &&
                NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                channel?.importance != NotificationManager.IMPORTANCE_NONE
        }
    }
}
