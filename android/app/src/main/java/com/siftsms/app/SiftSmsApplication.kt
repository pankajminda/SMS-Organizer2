package com.siftsms.app

import android.app.Application
import com.siftsms.app.data.BatterySaverPolicy
import com.siftsms.app.data.CleanupPreferences
import com.siftsms.app.data.SiftDatabase
import com.siftsms.app.data.SmsRepository
import com.siftsms.app.engine.SmsMlClassifier
import com.siftsms.app.telephony.SmsNotificationManager
import com.siftsms.app.workers.AutoBackupWorker
import com.siftsms.app.workers.ProactiveReminderWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SiftSmsApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: SiftDatabase
        private set

    lateinit var mlClassifier: SmsMlClassifier
        private set

    lateinit var repository: SmsRepository
        private set

    lateinit var cleanupPreferences: CleanupPreferences
        private set

    override fun onCreate() {
        super.onCreate()
        database = SiftDatabase.getInstance(this)
        mlClassifier = SmsMlClassifier(this)
        repository = SmsRepository(this, database, mlClassifier)
        cleanupPreferences = CleanupPreferences(this)

        SmsNotificationManager.createNotificationChannels(this)

        // Defer disk I/O (ML weights) and WorkManager SQLite scheduling off the main thread
        // so cold app launch reaches first frame immediately.
        appScope.launch {
            mlClassifier.ensureLoaded()
            val config = cleanupPreferences.getConfig()
            BatterySaverPolicy.syncBackgroundSchedules(this@SiftSmsApplication, config.batterySaverMode)
            ProactiveReminderWorker.schedule(this@SiftSmsApplication, config.proactiveReminderAlerts)
            AutoBackupWorker.schedule(this@SiftSmsApplication, config.autoBackupFrequency)
        }
    }
}
