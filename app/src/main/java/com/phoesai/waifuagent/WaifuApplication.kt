package com.phoesai.waifuagent

import android.app.Application
import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.phoesai.waifuagent.data.db.WaifuDatabase
import com.phoesai.waifuagent.data.diag.CrashGuard
import com.phoesai.waifuagent.data.diag.RingLog
import com.phoesai.waifuagent.data.diag.StartupReport
import com.phoesai.waifuagent.data.diag.StartupTimer
import com.phoesai.waifuagent.data.memory.ImageStore
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.reminders.ReminderScheduler
import com.phoesai.waifuagent.data.safety.SafetyPolicyRepository
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettingsRepository
import com.phoesai.waifuagent.data.sync.TursoSyncRepository
import com.phoesai.waifuagent.ui.theme.BurmeseTypography

/** App-scoped singleton hub for shared repositories, storage, and background helpers. */
class WaifuApplication : Application() {

    @Volatile
    var lastStartupReport: StartupReport? = null
        private set

    override fun onCreate() {
        val timer = StartupTimer()
        super.onCreate()
        timer.measure("ring_log_init") {
            RingLog.init(applicationContext)
        }
        timer.measure("crash_guard_install") {
            CrashGuard.install(applicationContext)
        }
        timer.measure("burmese_font") {
            BurmeseTypography.preferredMyanmarFontFamily = FontFamily(Font(R.font.pyidaungsu))
        }
        val report = timer.finish()
        lastStartupReport = report
        RingLog.info("StartupTimer", report.formatSummary())
    }

    val settingsRepository: AppSettingsRepository by lazy {
        AppSettingsRepository(applicationContext)
    }

    val secretStore: SecretStore by lazy {
        SecretStore(applicationContext)
    }

    val database: WaifuDatabase by lazy {
        WaifuDatabase.getInstance(applicationContext)
    }

    val imageStore: ImageStore by lazy {
        ImageStore(applicationContext)
    }

    val repository: WaifuRepository by lazy {
        WaifuRepository(database, imageStore)
    }

    val tursoSync: TursoSyncRepository by lazy {
        TursoSyncRepository(applicationContext, database, secretStore)
    }

    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(applicationContext)
    }

    val safetyPolicy: SafetyPolicyRepository by lazy {
        SafetyPolicyRepository(applicationContext)
    }

    companion object {
        fun from(context: Context): WaifuApplication =
            context.applicationContext as WaifuApplication
    }
}
