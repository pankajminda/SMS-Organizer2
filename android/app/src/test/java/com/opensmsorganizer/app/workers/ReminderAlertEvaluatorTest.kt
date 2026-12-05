package com.opensmsorganizer.app.workers

import com.opensmsorganizer.app.data.ParsedSmsMetaEntity
import com.opensmsorganizer.app.data.ReminderType
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

class ReminderAlertEvaluatorTest {

    private fun dateMillis(year: Int, month: Int, day: Int, hour: Int = 10): Long {
        return Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, 0, 0)
        }.timeInMillis
    }

    private fun reminderSms(
        id: Long,
        type: ReminderType,
        dueDate: String?,
        timestamp: Long,
        completed: Boolean = false
    ): SmsRecord {
        return SmsRecord(
            id = id,
            threadId = id,
            address = "AD-REMIND-S",
            normalizedAddress = "REMIND",
            senderName = "Reminder Sender",
            body = "Reminder message #$id",
            timestamp = timestamp,
            isOutgoing = false,
            read = true,
            subscriptionId = 1,
            meta = ParsedSmsMetaEntity(
                smsId = id,
                normalizedAddress = "REMIND",
                detectedCategory = SmsCategory.TRANSACTIONS,
                reminderType = type,
                reminderTitle = "Reminder $id",
                reminderDueDate = dueDate,
                reminderCompleted = completed
            )
        )
    }

    @Test
    fun parseReminderDueDayStartMillis_parsesTodayTomorrowAndFormattedDates() {
        val now = dateMillis(2026, Calendar.DECEMBER, 10, 14)
        val expectedTodayStart = dateMillis(2026, Calendar.DECEMBER, 10, 0)
        val expectedTomorrowStart = dateMillis(2026, Calendar.DECEMBER, 11, 0)
        val expectedDec15Start = dateMillis(2026, Calendar.DECEMBER, 15, 0)

        assertEquals(
            expectedTodayStart,
            requireNotNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis("Today", now, now))
        )
        assertEquals(
            expectedTomorrowStart,
            requireNotNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis("Tomorrow", now, now))
        )
        assertEquals(
            expectedDec15Start,
            requireNotNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis("15 Dec", now, now))
        )
        assertEquals(
            expectedDec15Start,
            requireNotNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis("15-Dec-2026", now, now))
        )
        assertEquals(
            expectedDec15Start,
            requireNotNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis("15/12/2026", now, now))
        )
        assertEquals(
            expectedDec15Start,
            requireNotNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis("15-12-2026", now, now))
        )
    }

    @Test
    fun parseReminderDueDayStartMillis_rollsYearForwardForDecemberSmsWithJanuaryDueDate() {
        val dec28 = dateMillis(2026, Calendar.DECEMBER, 28, 9)
        val parsed = ReminderAlertEvaluator.parseReminderDueDayStartMillis("05 Jan", dec28, dec28)
        assertNotNull(parsed)
        assertEquals(dateMillis(2027, Calendar.JANUARY, 5, 0), requireNotNull(parsed))
    }

    @Test
    fun parseReminderDueDayStartMillis_rejectsInvalidOrUnparseableDates() {
        val now = dateMillis(2026, Calendar.DECEMBER, 10, 14)
        assertNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis("31 Feb", now, now))
        assertNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis("Due soon", now, now))
        assertNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis("   ", now, now))
        assertNull(ReminderAlertEvaluator.parseReminderDueDayStartMillis(null, now, now))
    }

    @Test
    fun selectUpcomingRemindersToAlert_selectsOnlyEligibleUpcomingUnalertedItems() {
        val now = dateMillis(2026, Calendar.DECEMBER, 10, 11)
        val twoDaysAgo = now - TimeUnit.DAYS.toMillis(2)

        val messages = listOf(
            // Eligible: bill due today
            reminderSms(1L, ReminderType.BILL, "10 Dec", twoDaysAgo),
            // Eligible: flight due tomorrow
            reminderSms(2L, ReminderType.FLIGHT, "11 Dec", twoDaysAgo + 1000L),
            // Excluded: bill due in 3 days
            reminderSms(3L, ReminderType.BILL, "13 Dec", twoDaysAgo),
            // Excluded: already completed bill due today
            reminderSms(4L, ReminderType.BILL, "10 Dec", twoDaysAgo, completed = true),
            // Excluded: already alerted ID
            reminderSms(5L, ReminderType.TRAIN, "10 Dec", twoDaysAgo),
            // Eligible: delivery due today
            reminderSms(6L, ReminderType.DELIVERY, "Today", now),
            // Excluded: delivery due tomorrow (deliveries alert only on delivery day)
            reminderSms(7L, ReminderType.DELIVERY, "Tomorrow", now)
        )

        val selected = ReminderAlertEvaluator.selectUpcomingRemindersToAlert(
            messages = messages,
            alreadyAlertedIds = setOf(5L),
            nowMillis = now
        )

        assertEquals(listOf(1L, 2L, 6L), selected.map { it.id })
    }
}
