package com.siftsms.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.siftDataStore by preferencesDataStore(name = "sift_settings")

data class CleanupConfig(
    val otpRetentionDays: Int = 3,
    val promoRetentionDays: Int = 15,
    val spamRetentionDays: Int = 7
)

class CleanupPreferences(private val context: Context) {

    private val keyOtpDays = intPreferencesKey("otp_retention_days")
    private val keyPromoDays = intPreferencesKey("promo_retention_days")
    private val keySpamDays = intPreferencesKey("spam_retention_days")

    val configFlow: Flow<CleanupConfig> = context.siftDataStore.data.map { prefs ->
        CleanupConfig(
            otpRetentionDays = prefs[keyOtpDays] ?: 3,
            promoRetentionDays = prefs[keyPromoDays] ?: 15,
            spamRetentionDays = prefs[keySpamDays] ?: 7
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
}
