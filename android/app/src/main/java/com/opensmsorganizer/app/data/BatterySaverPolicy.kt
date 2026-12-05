package com.opensmsorganizer.app.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.opensmsorganizer.app.workers.AutoCleanupWorker
import com.opensmsorganizer.app.workers.MlClassificationWorker

data class BatteryStatus(
    val levelPercent: Int = 100,
    val isCharging: Boolean = false
) {
    val isLowBattery: Boolean
        get() = levelPercent in 0 until BatterySaverPolicy.LOW_BATTERY_THRESHOLD_PERCENT && !isCharging
}

/**
 * Battery-saving synchronization policy.
 * When enabled and the device battery drops below 20% (while not charging),
 * reduces background synchronization & maintenance frequency for non-urgent SMS
 * categories (Promotions & Spam) while keeping Personal, Transactions, and OTPs real-time.
 */
object BatterySaverPolicy {
    const val LOW_BATTERY_THRESHOLD_PERCENT = 20

    const val NORMAL_PERIODIC_SYNC_HOURS = 6L
    const val LOW_BATTERY_PERIODIC_SYNC_HOURS = 24L

    const val NORMAL_STALE_SYNC_MS = 120_000L          // 2 minutes
    const val LOW_BATTERY_STALE_SYNC_MS = 900_000L     // 15 minutes

    const val NORMAL_OBSERVER_DEBOUNCE_MS = 350L
    const val LOW_BATTERY_OBSERVER_DEBOUNCE_MS = 4_000L

    fun isNonUrgentCategory(category: SmsCategory): Boolean {
        return category == SmsCategory.PROMOTIONS || category == SmsCategory.SPAM
    }

    fun readBatteryStatus(context: Context): BatteryStatus {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return BatteryStatus()
        return parseBatteryIntent(intent)
    }

    fun computeBatteryStatus(level: Int, scale: Int, isCharging: Boolean): BatteryStatus {
        val pct = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        } else {
            100
        }
        return BatteryStatus(levelPercent = pct, isCharging = isCharging)
    }

    fun parseBatteryIntent(intent: Intent): BatteryStatus {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return computeBatteryStatus(level = level, scale = scale, isCharging = charging)
    }

    fun shouldThrottleNonUrgent(batterySaverEnabled: Boolean, status: BatteryStatus): Boolean {
        return batterySaverEnabled && status.isLowBattery
    }

    fun shouldThrottleNonUrgent(context: Context, batterySaverEnabled: Boolean): Boolean {
        if (!batterySaverEnabled) return false
        return shouldThrottleNonUrgent(batterySaverEnabled, readBatteryStatus(context))
    }

    fun selectPeriodicIntervalHours(lowPowerMode: Boolean): Long {
        return if (lowPowerMode) LOW_BATTERY_PERIODIC_SYNC_HOURS else NORMAL_PERIODIC_SYNC_HOURS
    }

    fun selectStaleSyncMs(throttling: Boolean): Long {
        return if (throttling) LOW_BATTERY_STALE_SYNC_MS else NORMAL_STALE_SYNC_MS
    }

    fun selectObserverDebounceMs(throttling: Boolean): Long {
        return if (throttling) LOW_BATTERY_OBSERVER_DEBOUNCE_MS else NORMAL_OBSERVER_DEBOUNCE_MS
    }

    /**
     * Re-aligns periodic WorkManager jobs whenever battery-saving mode is toggled
     * or when device battery crosses the 20% threshold.
     */
    fun syncBackgroundSchedules(context: Context, batterySaverEnabled: Boolean) {
        val throttle = shouldThrottleNonUrgent(context, batterySaverEnabled)
        MlClassificationWorker.schedulePeriodic(context, lowPowerMode = throttle)
        AutoCleanupWorker.scheduleDaily(context, lowPowerMode = throttle)
    }
}
