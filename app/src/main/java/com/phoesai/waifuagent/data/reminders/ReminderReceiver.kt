package com.phoesai.waifuagent.data.reminders

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.phoesai.waifuagent.MainActivity
import com.phoesai.waifuagent.R
import com.phoesai.waifuagent.data.db.WaifuDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Shows the notification when a reminder alarm fires. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_FIRE) return
        val reminderId = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_ID) ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                fire(appContext, reminderId, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Reminder delivery failed (${e.javaClass.simpleName})")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun fire(context: Context, reminderId: String, intent: Intent) {
        var title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE).orEmpty()
        var description = intent.getStringExtra(ReminderScheduler.EXTRA_DESCRIPTION)
        try {
            // Cloud sync may have completed, deleted, moved or renamed it since it was scheduled.
            val saved = WaifuDatabase.getInstance(context).reminderDao().getById(reminderId)
            if (saved == null || saved.completed || saved.deletedAt != null) return
            val due = ReminderTimes.parseIso(saved.reminderTime)?.toEpochMilli()
            if (due != null && due > System.currentTimeMillis() + EARLY_TOLERANCE_MS) {
                ReminderScheduler(context).schedule(saved)
                return
            }
            title = saved.title
            description = saved.description
        } catch (e: Exception) {
            Log.e(TAG, "Could not read the reminder, using the scheduled copy (${e.javaClass.simpleName})")
        }
        post(context, reminderId, title.ifBlank { "Reminder" }, description)
    }

    @SuppressLint("MissingPermission") // canNotify() checks it, and SecurityException is handled
    private fun post(context: Context, reminderId: String, title: String, description: String?) {
        ReminderScheduler.ensureChannel(context)
        if (!ReminderScheduler.canNotify(context)) {
            Log.w(TAG, "Reminder is due but notifications are not allowed")
            return
        }
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = description?.takeIf { it.isNotBlank() }
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body ?: title))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ReminderScheduler.requestCode(reminderId), notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission was withdrawn while posting")
        }
    }

    private companion object {
        const val TAG = "ReminderReceiver"
        const val EARLY_TOLERANCE_MS = 60_000L
    }
}
