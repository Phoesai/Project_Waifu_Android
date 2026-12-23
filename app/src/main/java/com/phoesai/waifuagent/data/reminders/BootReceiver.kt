package com.phoesai.waifuagent.data.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.phoesai.waifuagent.data.db.WaifuDatabase
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** AlarmManager forgets every alarm on reboot, so future reminders are scheduled again here. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reminders = WaifuDatabase.getInstance(appContext).reminderDao()
                    .getActiveFutureReminders(ReminderTimes.toUtcIso(Instant.now()))
                val scheduler = ReminderScheduler(appContext)
                val failed = reminders.count { scheduler.schedule(it) is ScheduleResult.Failed }
                Log.i(TAG, "Rescheduled ${reminders.size - failed} of ${reminders.size} reminders after boot")
            } catch (e: Exception) {
                Log.e(TAG, "Rescheduling after boot failed (${e.javaClass.simpleName})")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
