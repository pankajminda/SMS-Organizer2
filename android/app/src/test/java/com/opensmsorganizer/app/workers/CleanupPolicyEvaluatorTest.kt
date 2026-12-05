package com.opensmsorganizer.app.workers

import com.opensmsorganizer.app.data.CleanupConfig
import com.opensmsorganizer.app.data.ParsedSmsMetaEntity
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class CleanupPolicyEvaluatorTest {

    private val now = 1_733_500_000_000L
    private val hourMs = TimeUnit.HOURS.toMillis(1)
    private val dayMs = TimeUnit.DAYS.toMillis(1)

    private fun makeSms(
        id: Long,
        category: SmsCategory,
        ageMillis: Long,
        otpCode: String? = null,
        starred: Boolean = false
    ): SmsRecord {
        val meta = ParsedSmsMetaEntity(
            smsId = id,
            normalizedAddress = "SENDER_$id",
            detectedCategory = category,
            starred = starred,
            otpCode = otpCode
        )
        return SmsRecord(
            id = id,
            threadId = id,
            address = "SENDER_$id",
            normalizedAddress = "SENDER_$id",
            senderName = "Sender $id",
            body = "Test SMS $id",
            timestamp = now - ageMillis,
            isOutgoing = false,
            read = true,
            subscriptionId = 1,
            meta = meta
        )
    }

    @Test
    fun selectIdsToDelete_deletesOnlyUnstarredOtpsOlderThan24hWhenEnabled() {
        val config = CleanupConfig(
            autoDeleteOtpAfter24h = true,
            promoRetentionDays = 0,
            spamRetentionDays = 0
        )
        val messages = listOf(
            makeSms(id = 1L, category = SmsCategory.TRANSACTIONS, ageMillis = 23 * hourMs, otpCode = "111111"),
            makeSms(id = 2L, category = SmsCategory.TRANSACTIONS, ageMillis = 24 * hourMs, otpCode = "222222"),
            makeSms(id = 3L, category = SmsCategory.TRANSACTIONS, ageMillis = 36 * hourMs, otpCode = "333333", starred = true),
            makeSms(id = 4L, category = SmsCategory.TRANSACTIONS, ageMillis = 48 * hourMs, otpCode = null)
        )

        val ids = CleanupPolicyEvaluator.selectIdsToDelete(messages, config, nowMillis = now)
        assertEquals(listOf(2L), ids)
    }

    @Test
    fun selectIdsToDelete_keepsAllOtpsWhen24hAutoDeleteIsDisabled() {
        val config = CleanupConfig(
            autoDeleteOtpAfter24h = false,
            promoRetentionDays = 0,
            spamRetentionDays = 0
        )
        val messages = listOf(
            makeSms(id = 1L, category = SmsCategory.TRANSACTIONS, ageMillis = 72 * hourMs, otpCode = "482916")
        )

        val ids = CleanupPolicyEvaluator.selectIdsToDelete(messages, config, nowMillis = now)
        assertTrue(ids.isEmpty())
    }

    @Test
    fun selectIdsToDelete_enforcesPromoAndSpamRetentionAndProtectsStarredAndPersonal() {
        val config = CleanupConfig(
            autoDeleteOtpAfter24h = false,
            promoRetentionDays = 15,
            spamRetentionDays = 7
        )
        val messages = listOf(
            makeSms(id = 10L, category = SmsCategory.PROMOTIONS, ageMillis = 15 * dayMs),
            makeSms(id = 11L, category = SmsCategory.PROMOTIONS, ageMillis = 16 * dayMs),
            makeSms(id = 12L, category = SmsCategory.PROMOTIONS, ageMillis = 20 * dayMs, starred = true),
            makeSms(id = 13L, category = SmsCategory.SPAM, ageMillis = 7 * dayMs),
            makeSms(id = 14L, category = SmsCategory.SPAM, ageMillis = 8 * dayMs),
            makeSms(id = 15L, category = SmsCategory.SPAM, ageMillis = 12 * dayMs, starred = true),
            makeSms(id = 16L, category = SmsCategory.PERSONAL, ageMillis = 365 * dayMs)
        )

        val ids = CleanupPolicyEvaluator.selectIdsToDelete(messages, config, nowMillis = now)
        assertEquals(listOf(11L, 14L), ids)
    }

    @Test
    fun selectIdsToDelete_defersPromoAndSpamWhenLowBatteryThrottledWhileKeeping24hOtpCleanupActive() {
        val config = CleanupConfig(
            autoDeleteOtpAfter24h = true,
            promoRetentionDays = 7,
            spamRetentionDays = 3
        )
        val messages = listOf(
            makeSms(id = 1L, category = SmsCategory.TRANSACTIONS, ageMillis = 25 * hourMs, otpCode = "904812"),
            makeSms(id = 2L, category = SmsCategory.PROMOTIONS, ageMillis = 30 * dayMs),
            makeSms(id = 3L, category = SmsCategory.SPAM, ageMillis = 10 * dayMs)
        )

        val ids = CleanupPolicyEvaluator.selectIdsToDelete(
            messages = messages,
            config = config,
            nowMillis = now,
            allowNonUrgentSweep = false
        )
        assertEquals(listOf(1L), ids)
    }

    @Test
    fun shouldAllowNonUrgentSweep_respects24hCooldownWhenThrottled() {
        assertTrue(
            CleanupPolicyEvaluator.shouldAllowNonUrgentSweep(
                throttleNonUrgent = false,
                lastNonUrgentSyncTimestamp = now - hourMs,
                nowMillis = now
            )
        )
        assertFalse(
            CleanupPolicyEvaluator.shouldAllowNonUrgentSweep(
                throttleNonUrgent = true,
                lastNonUrgentSyncTimestamp = now - 23 * hourMs,
                nowMillis = now
            )
        )
        assertTrue(
            CleanupPolicyEvaluator.shouldAllowNonUrgentSweep(
                throttleNonUrgent = true,
                lastNonUrgentSyncTimestamp = now - 24 * hourMs,
                nowMillis = now
            )
        )
        assertTrue(
            CleanupPolicyEvaluator.shouldAllowNonUrgentSweep(
                throttleNonUrgent = true,
                lastNonUrgentSyncTimestamp = 0L,
                nowMillis = now
            )
        )
    }

    @Test
    fun shouldSkipCleanupForLowBattery_skipsOnlyWhenThrottledAndOtpAutoDeleteOff() {
        assertTrue(
            CleanupPolicyEvaluator.shouldSkipCleanupForLowBattery(
                allowNonUrgentSweep = false,
                config = CleanupConfig(autoDeleteOtpAfter24h = false)
            )
        )
        assertFalse(
            CleanupPolicyEvaluator.shouldSkipCleanupForLowBattery(
                allowNonUrgentSweep = false,
                config = CleanupConfig(autoDeleteOtpAfter24h = true)
            )
        )
        assertFalse(
            CleanupPolicyEvaluator.shouldSkipCleanupForLowBattery(
                allowNonUrgentSweep = true,
                config = CleanupConfig(autoDeleteOtpAfter24h = false)
            )
        )
    }
}
