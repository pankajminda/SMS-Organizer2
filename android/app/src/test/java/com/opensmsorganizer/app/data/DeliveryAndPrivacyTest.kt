package com.opensmsorganizer.app.data

import android.provider.Telephony
import com.opensmsorganizer.app.telephony.SmsNotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryAndPrivacyTest {

    // --- Delivery Status Mapping ---

    @Test
    fun resolveSmsDeliveryStatus_mapsAllOutgoingAndIncomingStatesCorrectly() {
        assertEquals(
            SmsDeliveryStatus.FAILED,
            resolveSmsDeliveryStatus(Telephony.Sms.MESSAGE_TYPE_FAILED, Telephony.Sms.STATUS_NONE)
        )
        assertEquals(
            SmsDeliveryStatus.SENDING,
            resolveSmsDeliveryStatus(Telephony.Sms.MESSAGE_TYPE_OUTBOX, Telephony.Sms.STATUS_NONE)
        )
        assertEquals(
            SmsDeliveryStatus.SENDING,
            resolveSmsDeliveryStatus(Telephony.Sms.MESSAGE_TYPE_QUEUED, Telephony.Sms.STATUS_NONE)
        )
        assertEquals(
            SmsDeliveryStatus.SENT,
            resolveSmsDeliveryStatus(Telephony.Sms.MESSAGE_TYPE_SENT, Telephony.Sms.STATUS_NONE)
        )
        assertEquals(
            SmsDeliveryStatus.DELIVERED,
            resolveSmsDeliveryStatus(Telephony.Sms.MESSAGE_TYPE_SENT, Telephony.Sms.STATUS_COMPLETE)
        )
        assertEquals(
            SmsDeliveryStatus.NONE,
            resolveSmsDeliveryStatus(Telephony.Sms.MESSAGE_TYPE_INBOX, Telephony.Sms.STATUS_NONE)
        )
    }

    // --- Lock-Screen Privacy Redaction Policy ---

    @Test
    fun shouldApplyLockScreenPrivacy_disabledSettingNeverRedacts() {
        assertFalse(
            SmsNotificationManager.shouldApplyLockScreenPrivacy(
                hideSensitiveOnLockScreen = false,
                category = SmsCategory.TRANSACTIONS,
                hasOtp = true,
                hasFinancialData = true
            )
        )
    }

    @Test
    fun shouldApplyLockScreenPrivacy_enabledRedactsOtpFinancialAndTransactionsOnly() {
        assertTrue(
            SmsNotificationManager.shouldApplyLockScreenPrivacy(
                hideSensitiveOnLockScreen = true,
                category = SmsCategory.PERSONAL,
                hasOtp = true,
                hasFinancialData = false
            )
        )
        assertTrue(
            SmsNotificationManager.shouldApplyLockScreenPrivacy(
                hideSensitiveOnLockScreen = true,
                category = SmsCategory.PERSONAL,
                hasOtp = false,
                hasFinancialData = true
            )
        )
        assertTrue(
            SmsNotificationManager.shouldApplyLockScreenPrivacy(
                hideSensitiveOnLockScreen = true,
                category = SmsCategory.TRANSACTIONS,
                hasOtp = false,
                hasFinancialData = false
            )
        )
        assertFalse(
            SmsNotificationManager.shouldApplyLockScreenPrivacy(
                hideSensitiveOnLockScreen = true,
                category = SmsCategory.PERSONAL,
                hasOtp = false,
                hasFinancialData = false
            )
        )
        assertFalse(
            SmsNotificationManager.shouldApplyLockScreenPrivacy(
                hideSensitiveOnLockScreen = true,
                category = SmsCategory.PROMOTIONS,
                hasOtp = false,
                hasFinancialData = false
            )
        )
    }

    // --- CleanupConfig Defaults ---

    @Test
    fun cleanupConfig_hasExpectedPrivacyAndProactiveReminderDefaults() {
        val defaults = CleanupConfig()
        assertFalse(defaults.hideSensitiveOnLockScreen)
        assertTrue(defaults.proactiveReminderAlerts)
        assertEquals("Weekly", defaults.autoBackupFrequency)
    }

    // --- ThreadMeta Draft & SIM Defaults ---

    @Test
    fun threadMetaEntity_defaultsDraftEmptyAndPreferredSimUnset() {
        val meta = ThreadMetaEntity(
            normalizedAddress = "+919800000001",
            rawAddress = "+919800000001",
            displayName = "Test Contact"
        )
        assertEquals("", meta.draftText)
        assertEquals(-1, meta.preferredSimId)
    }
}
