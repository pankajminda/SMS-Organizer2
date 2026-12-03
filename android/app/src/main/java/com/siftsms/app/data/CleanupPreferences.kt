package com.siftsms.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.siftDataStore by preferencesDataStore(name = "sift_settings")

data class CleanupConfig(
    val otpRetentionDays: Int = 3,
    val promoRetentionDays: Int = 15,
    val spamRetentionDays: Int = 7,
    val lastBackupTimestamp: Long = 0L,
    val lastBackupSizeKb: Long = 0L,
    val lastBackupCount: Int = 0,
    val autoBackupFrequency: String = "Weekly"
)

class CleanupPreferences(private val context: Context) {

    private val keyOtpDays = intPreferencesKey("otp_retention_days")
    private val keyPromoDays = intPreferencesKey("promo_retention_days")
    private val keySpamDays = intPreferencesKey("spam_retention_days")
    private val keyLastBackupTs = longPreferencesKey("last_backup_timestamp")
    private val keyLastBackupSizeKb = longPreferencesKey("last_backup_size_kb")
    private val keyLastBackupCount = intPreferencesKey("last_backup_count")
    private val keyAutoBackupFreq = stringPreferencesKey("auto_backup_frequency")

    val configFlow: Flow<CleanupConfig> = context.siftDataStore.data.map { prefs ->
        CleanupConfig(
            otpRetentionDays = prefs[keyOtpDays] ?: 3,
            promoRetentionDays = prefs[keyPromoDays] ?: 15,
            spamRetentionDays = prefs[keySpamDays] ?: 7,
            lastBackupTimestamp = prefs[keyLastBackupTs] ?: 0L,
            lastBackupSizeKb = prefs[keyLastBackupSizeKb] ?: 0L,
            lastBackupCount = prefs[keyLastBackupCount] ?: 0,
            autoBackupFrequency = prefs[keyAutoBackupFreq] ?: "Weekly"
        )
    }

    suspend fun getConfig(): CleanupConfig = configFlow.first()

    suspend fun updateConfig(otpDays: Int, promoDays: Int, spamDays: Int) {
        context.siftDataStore.edit { prefs ->
            prefs[keyOtpDays] = otpDays
            prefs[keyPromoDays] = promoDays
            prefs[keySpamDays] = spamDays
        }
    }

    suspend fun recordBackupMetadata(timestamp: Long, sizeKb: Long, count: Int) {
        context.siftDataStore.edit { prefs ->
            prefs[keyLastBackupTs] = timestamp
            prefs[keyLastBackupSizeKb] = sizeKb
            prefs[keyLastBackupCount] = count
        }
    }

    suspend fun updateAutoBackupFrequency(frequency: String) {
        context.siftDataStore.edit { prefs ->
            prefs[keyAutoBackupFreq] = frequency
        }
    }
}
