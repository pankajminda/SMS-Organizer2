package com.opensmsorganizer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatterySaverPolicyTest {

    @Test
    fun batteryStatus_isLowBatteryStrictlyBelowTwentyPercentWhenNotCharging() {
        assertTrue(BatteryStatus(levelPercent = 0, isCharging = false).isLowBattery)
        assertTrue(BatteryStatus(levelPercent = 12, isCharging = false).isLowBattery)
        assertTrue(BatteryStatus(levelPercent = 19, isCharging = false).isLowBattery)

        // Exactly 20% and above are NOT low battery
        assertFalse(BatteryStatus(levelPercent = 20, isCharging = false).isLowBattery)
        assertFalse(BatteryStatus(levelPercent = 85, isCharging = false).isLowBattery)
        assertFalse(BatteryStatus(levelPercent = 100, isCharging = false).isLowBattery)

        // Charging disables low-battery throttling even below 20%
        assertFalse(BatteryStatus(levelPercent = 5, isCharging = true).isLowBattery)
        assertFalse(BatteryStatus(levelPercent = 19, isCharging = true).isLowBattery)
    }

    @Test
    fun computeBatteryStatus_normalizesScaleAndHandlesInvalidValues() {
        val halfOf200 = BatterySaverPolicy.computeBatteryStatus(level = 38, scale = 200, isCharging = false)
        assertEquals(19, halfOf200.levelPercent)
        assertTrue(halfOf200.isLowBattery)

        val exactTwenty = BatterySaverPolicy.computeBatteryStatus(level = 40, scale = 200, isCharging = false)
        assertEquals(20, exactTwenty.levelPercent)
        assertFalse(exactTwenty.isLowBattery)

        val chargingLow = BatterySaverPolicy.computeBatteryStatus(level = 10, scale = 100, isCharging = true)
        assertEquals(10, chargingLow.levelPercent)
        assertTrue(chargingLow.isCharging)
        assertFalse(chargingLow.isLowBattery)

        // Missing/invalid battery extras gracefully default to 100%
        val unknownScale = BatterySaverPolicy.computeBatteryStatus(level = -1, scale = 0, isCharging = false)
        assertEquals(100, unknownScale.levelPercent)
        assertFalse(unknownScale.isLowBattery)

        // Clamped within 0..100
        val overHundred = BatterySaverPolicy.computeBatteryStatus(level = 150, scale = 100, isCharging = false)
        assertEquals(100, overHundred.levelPercent)
    }

    @Test
    fun isNonUrgentCategory_matchesOnlyPromotionsAndSpam() {
        assertTrue(BatterySaverPolicy.isNonUrgentCategory(SmsCategory.PROMOTIONS))
        assertTrue(BatterySaverPolicy.isNonUrgentCategory(SmsCategory.SPAM))

        assertFalse(BatterySaverPolicy.isNonUrgentCategory(SmsCategory.PERSONAL))
        assertFalse(BatterySaverPolicy.isNonUrgentCategory(SmsCategory.TRANSACTIONS))
    }

    @Test
    fun shouldThrottleNonUrgent_requiresBothSettingEnabledAndLowBattery() {
        val lowUnplugged = BatteryStatus(levelPercent = 15, isCharging = false)
        val lowCharging = BatteryStatus(levelPercent = 15, isCharging = true)
        val healthyUnplugged = BatteryStatus(levelPercent = 50, isCharging = false)

        assertTrue(BatterySaverPolicy.shouldThrottleNonUrgent(batterySaverEnabled = true, status = lowUnplugged))
        assertFalse(BatterySaverPolicy.shouldThrottleNonUrgent(batterySaverEnabled = false, status = lowUnplugged))
        assertFalse(BatterySaverPolicy.shouldThrottleNonUrgent(batterySaverEnabled = true, status = lowCharging))
        assertFalse(BatterySaverPolicy.shouldThrottleNonUrgent(batterySaverEnabled = true, status = healthyUnplugged))
    }

    @Test
    fun intervalAndDebounceSelectors_scaleDownFrequencyInLowPowerMode() {
        assertEquals(
            BatterySaverPolicy.NORMAL_PERIODIC_SYNC_HOURS,
            BatterySaverPolicy.selectPeriodicIntervalHours(lowPowerMode = false)
        )
        assertEquals(
            BatterySaverPolicy.LOW_BATTERY_PERIODIC_SYNC_HOURS,
            BatterySaverPolicy.selectPeriodicIntervalHours(lowPowerMode = true)
        )
        assertTrue(BatterySaverPolicy.LOW_BATTERY_PERIODIC_SYNC_HOURS > BatterySaverPolicy.NORMAL_PERIODIC_SYNC_HOURS)

        assertEquals(
            BatterySaverPolicy.NORMAL_STALE_SYNC_MS,
            BatterySaverPolicy.selectStaleSyncMs(throttling = false)
        )
        assertEquals(
            BatterySaverPolicy.LOW_BATTERY_STALE_SYNC_MS,
            BatterySaverPolicy.selectStaleSyncMs(throttling = true)
        )

        assertEquals(
            BatterySaverPolicy.NORMAL_OBSERVER_DEBOUNCE_MS,
            BatterySaverPolicy.selectObserverDebounceMs(throttling = false)
        )
        assertEquals(
            BatterySaverPolicy.LOW_BATTERY_OBSERVER_DEBOUNCE_MS,
            BatterySaverPolicy.selectObserverDebounceMs(throttling = true)
        )
    }

    @Test
    fun cleanupConfig_defaultsEnableBatterySaverAndDisable24hOtpAutoDelete() {
        val defaults = CleanupConfig()
        assertTrue(defaults.batterySaverMode)
        assertFalse(defaults.autoDeleteOtpAfter24h)
        assertEquals(3, defaults.otpRetentionDays)
        assertEquals(15, defaults.promoRetentionDays)
        assertEquals(7, defaults.spamRetentionDays)
    }
}
