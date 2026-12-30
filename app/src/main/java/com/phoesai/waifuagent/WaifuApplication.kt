package com.phoesai.waifuagent

import android.app.Application
import android.content.Context
import com.phoesai.waifuagent.data.db.WaifuDatabase
import com.phoesai.waifuagent.data.memory.ImageStore
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.reminders.ReminderScheduler
import com.phoesai.waifuagent.data.safety.SafetyPolicyRepository
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettingsRepository
import com.phoesai.waifuagent.data.sync.TursoSyncRepository

/** App-scoped singleton hub for shared repositories, storage, and background helpers. */
class WaifuApplication : Application() {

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
