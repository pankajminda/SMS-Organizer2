package com.siftsms.app

import android.app.Application
import com.siftsms.app.data.CleanupPreferences
import com.siftsms.app.data.SiftDatabase
import com.siftsms.app.data.SmsRepository
import com.siftsms.app.telephony.SmsNotificationManager
import com.siftsms.app.workers.AutoCleanupWorker

class SiftSmsApplication : Application() {

    lateinit var database: SiftDatabase
        private set

    lateinit var repository: SmsRepository
        private set

    lateinit var cleanupPreferences: CleanupPreferences
        private set

    override fun onCreate() {
        super.onCreate()
        database = SiftDatabase.getInstance(this)
        repository = SmsRepository(this, database)
        cleanupPreferences = CleanupPreferences(this)

        SmsNotificationManager.createNotificationChannels(this)
        AutoCleanupWorker.scheduleDaily(this)
    }
}
