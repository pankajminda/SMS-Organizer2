package com.opensmsorganizer.app.workers

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.opensmsorganizer.app.SiftSmsApplication
import com.opensmsorganizer.app.backup.SmsBackupManager
import com.opensmsorganizer.app.data.BatterySaverPolicy
import com.opensmsorganizer.app.data.CleanupConfig
import com.opensmsorganizer.app.data.ReminderType
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import com.opensmsorganizer.app.telephony.DefaultSmsRoleHelper
import com.opensmsorganizer.app.telephony.SmsNotificationManager
import com.opensmsorganizer.app.telephony.SmsSenderManager
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Pure-Kotlin evaluation rules for background cleanup & battery-saving throttling,
 * shared by [MlClassificationWorker] and [AutoCleanupWorker] and directly unit-testable on JVM.
 */
internal object CleanupPolicyEvaluator {

    fun shouldAllowNonUrgentSweep(
        throttleNonUrgent: Boolean,
        lastNonUrgentSyncTimestamp: Long,
        nowMillis: Long
    ): Boolean {
        if (!throttleNonUrgent) return true
        val lowPowerCooldownMs = TimeUnit.HOURS.toMillis(BatterySaverPolicy.LOW_BATTERY_PERIODIC_SYNC_HOURS)
        return (nowMillis - lastNonUrgentSyncTimestamp) >= lowPowerCooldownMs
    }

    fun shouldSkipCleanupForLowBattery(
        allowNonUrgentSweep: Boolean,
        config: CleanupConfig
    ): Boolean {
        return !allowNonUrgentSweep && !config.autoDeleteOtpAfter24h
    }

    fun selectIdsToDelete(
        messages: List<SmsRecord>,
        config: CleanupConfig,
        nowMillis: Long,
        allowNonUrgentSweep: Boolean = true
    ): List<Long> {
        val dayMs = TimeUnit.DAYS.toMillis(1)
        val otp24hMs = TimeUnit.HOURS.toMillis(24)

        return messages.filter { msg ->
            if (msg.meta.starred) return@filter false
            val age = nowMillis - msg.timestamp
            when {
                config.autoDeleteOtpAfter24h && msg.meta.otpCode != null && age >= otp24hMs -> true
                allowNonUrgentSweep && config.promoRetentionDays > 0 &&
                    msg.meta.detectedCategory == SmsCategory.PROMOTIONS &&
                    age > config.promoRetentionDays * dayMs -> true
                allowNonUrgentSweep && config.spamRetentionDays > 0 &&
                    msg.meta.detectedCategory == SmsCategory.SPAM &&
                    age > config.spamRetentionDays * dayMs -> true
                else -> false
            }
        }.map { it.id }
    }
}

/**
 * Background Machine Learning Classification Service.
 * Periodically (and on user feedback/reclassification) builds historical per-sender interaction
 * profiles (replies, read ratios, stars, pins, blocks, overrides), retrains the on-device
 * Naive Bayes model, and re-scores SMS metadata in Room without blocking the UI.
 *
 * When Battery-Saving Mode is active and device battery is below 20% (not charging),
 * periodic sync interval stretches from 6h to 24h and non-urgent Promotions & Spam
 * re-scoring is deferred while urgent Personal/Transactions/OTP classification continues.
 */
class MlClassificationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as SiftSmsApplication
        if (!app.repository.hasReadSmsPermission()) {
            return Result.success()
        }

        val isManualTrigger = inputData.getBoolean(KEY_MANUAL_TRIGGER, false)
        val config = app.cleanupPreferences.getConfig()
        val throttleNonUrgent = !isManualTrigger &&
            BatterySaverPolicy.shouldThrottleNonUrgent(applicationContext, config.batterySaverMode)
        val now = System.currentTimeMillis()
        val skipNonUrgent = !CleanupPolicyEvaluator.shouldAllowNonUrgentSweep(
            throttleNonUrgent = throttleNonUrgent,
            lastNonUrgentSyncTimestamp = config.lastNonUrgentSyncTimestamp,
            nowMillis = now
        )

        return try {
            val reclassifiedCount = app.repository.runBackgroundMlTrainingAndClassification(
                skipNonUrgent = skipNonUrgent
            )
            if (!skipNonUrgent) {
                app.cleanupPreferences.recordNonUrgentSyncTimestamp(now)
            }
            Result.success(workDataOf("reclassified_count" to reclassifiedCount))
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "sift_periodic_ml_classifier"
        private const val IMMEDIATE_WORK_NAME = "sift_immediate_ml_classifier"
        private const val KEY_MANUAL_TRIGGER = "manual_trigger"

        fun schedulePeriodic(context: Context, lowPowerMode: Boolean = false) {
            val intervalHours = if (lowPowerMode) {
                BatterySaverPolicy.LOW_BATTERY_PERIODIC_SYNC_HOURS
            } else {
                BatterySaverPolicy.NORMAL_PERIODIC_SYNC_HOURS
            }
            val builder = PeriodicWorkRequestBuilder<MlClassificationWorker>(intervalHours, TimeUnit.HOURS)
            if (lowPowerMode) {
                builder.setConstraints(
                    Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
            }
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                builder.build()
            )
        }

        fun enqueueNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<MlClassificationWorker>()
                .setInputData(workDataOf(KEY_MANUAL_TRIGGER to true))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}

/**
 * Periodic worker that deletes expired OTPs, old promotions, and spam directly from
 * Android's Telephony.Sms ContentProvider while protecting starred messages.
 *
 * When Battery-Saving Mode is active and battery is below 20%, non-urgent Promotions & Spam
 * sweeps are throttled to a 24h cadence while urgent 24h OTP cleanup continues uninterrupted.
 */
class AutoCleanupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!DefaultSmsRoleHelper.isDefaultSmsApp(applicationContext)) {
            return Result.success()
        }

        val app = applicationContext as SiftSmsApplication
        val config = app.cleanupPreferences.getConfig()
        val now = System.currentTimeMillis()
        val throttleNonUrgent = BatterySaverPolicy.shouldThrottleNonUrgent(
            applicationContext,
            config.batterySaverMode
        )
        val allowNonUrgentSweep = CleanupPolicyEvaluator.shouldAllowNonUrgentSweep(
            throttleNonUrgent = throttleNonUrgent,
            lastNonUrgentSyncTimestamp = config.lastNonUrgentSyncTimestamp,
            nowMillis = now
        )

        // If non-urgent sweeps are throttled and 24h OTP auto-delete is off, skip waking Telephony provider.
        if (CleanupPolicyEvaluator.shouldSkipCleanupForLowBattery(allowNonUrgentSweep, config)) {
            return Result.success(workDataOf("deleted_count" to 0, "deferred_low_battery" to true))
        }

        val allSms = app.repository.syncAndLoadAllSms()
        val idsToDelete = CleanupPolicyEvaluator.selectIdsToDelete(
            messages = allSms,
            config = config,
            nowMillis = now,
            allowNonUrgentSweep = allowNonUrgentSweep
        )

        if (idsToDelete.isNotEmpty()) {
            app.repository.deleteSmsByIds(idsToDelete)
        }
        if (allowNonUrgentSweep) {
            app.cleanupPreferences.recordNonUrgentSyncTimestamp(now)
        }

        return Result.success(workDataOf("deleted_count" to idsToDelete.size))
    }

    companion object {
        private const val WORK_NAME = "sift_daily_auto_cleanup"

        fun scheduleDaily(context: Context, lowPowerMode: Boolean = false) {
            val intervalHours = if (lowPowerMode) {
                BatterySaverPolicy.LOW_BATTERY_PERIODIC_SYNC_HOURS
            } else {
                BatterySaverPolicy.NORMAL_PERIODIC_SYNC_HOURS
            }
            val request = PeriodicWorkRequestBuilder<AutoCleanupWorker>(intervalHours, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}

/**
 * Sends a user-scheduled SMS at the exact requested future time using the chosen SIM slot.
 */
class ScheduledSmsWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val scheduledId = inputData.getLong(KEY_SCHEDULED_ID, -1L)
        if (scheduledId <= 0L) return Result.failure()

        val app = applicationContext as SiftSmsApplication
        val item = app.repository.getScheduledSms(scheduledId) ?: return Result.success()

        SmsSenderManager.sendSms(
            context = applicationContext,
            address = item.address,
            body = item.body,
            subscriptionId = item.subscriptionId
        )
        app.repository.deleteScheduledSms(scheduledId)
        return Result.success()
    }

    companion object {
        const val KEY_SCHEDULED_ID = "scheduled_sms_id"

        fun enqueue(context: Context, scheduledId: Long, delayMillis: Long): String {
            val request = OneTimeWorkRequestBuilder<ScheduledSmsWorker>()
                .setInitialDelay(delayMillis.coerceAtLeast(1000L), TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_SCHEDULED_ID to scheduledId))
                .build()
            WorkManager.getInstance(context).enqueue(request)
            return request.id.toString()
        }
    }
}

/**
 * Pure-Kotlin evaluator for proactive bill, flight, train, and delivery reminder alerts.
 * Directly unit-testable on JVM.
 */
internal object ReminderAlertEvaluator {

    private val MONTH_MAP = mapOf(
        "jan" to Calendar.JANUARY,
        "feb" to Calendar.FEBRUARY,
        "mar" to Calendar.MARCH,
        "apr" to Calendar.APRIL,
        "may" to Calendar.MAY,
        "jun" to Calendar.JUNE,
        "jul" to Calendar.JULY,
        "aug" to Calendar.AUGUST,
        "sep" to Calendar.SEPTEMBER,
        "oct" to Calendar.OCTOBER,
        "nov" to Calendar.NOVEMBER,
        "dec" to Calendar.DECEMBER
    )

    private val DAY_MONTH_YEAR_REGEX = Regex(
        "^(\\d{1,2})[-\\s]([A-Za-z]{3})(?:[-\\s](\\d{2,4}))?$"
    )
    private val NUMERIC_DMY_REGEX = Regex(
        "^(\\d{1,2})[-/](\\d{1,2})[-/](\\d{2,4})$"
    )

    fun parseReminderDueDayStartMillis(
        dueDateText: String?,
        referenceTimestamp: Long,
        nowMillis: Long
    ): Long? {
        val raw = dueDateText?.trim().orEmpty()
        if (raw.isBlank()) return null
        val lower = raw.lowercase(Locale.ROOT)
        if (lower == "today") {
            return startOfDayMillis(referenceTimestamp)
        }
        if (lower == "tomorrow") {
            return startOfDayMillis(referenceTimestamp, addDays = 1)
        }

        val day: Int
        val month: Int
        val resolvedYear: Int

        val numericMatch = NUMERIC_DMY_REGEX.matchEntire(raw)
        if (numericMatch != null) {
            day = numericMatch.groupValues[1].toIntOrNull() ?: return null
            val monthNum = numericMatch.groupValues[2].toIntOrNull() ?: return null
            if (monthNum !in 1..12) return null
            month = monthNum - 1
            val yearText = numericMatch.groupValues[3]
            val parsedYear = yearText.toIntOrNull() ?: return null
            resolvedYear = if (yearText.length == 2) 2000 + parsedYear else parsedYear
        } else {
            val match = DAY_MONTH_YEAR_REGEX.matchEntire(raw) ?: return null
            day = match.groupValues[1].toIntOrNull() ?: return null
            val monthKey = match.groupValues[2].lowercase(Locale.ROOT)
            month = MONTH_MAP[monthKey] ?: return null
            val yearGroup = match.groupValues.getOrNull(3).orEmpty()

            val refCal = Calendar.getInstance().apply { timeInMillis = referenceTimestamp }
            resolvedYear = when {
                yearGroup.length == 4 -> yearGroup.toIntOrNull() ?: refCal.get(Calendar.YEAR)
                yearGroup.length == 2 -> 2000 + (yearGroup.toIntOrNull() ?: 0)
                else -> {
                    val baseYear = refCal.get(Calendar.YEAR)
                    // If SMS arrived in Nov/Dec and due date is in Jan/Feb, roll year forward by 1
                    if (refCal.get(Calendar.MONTH) >= Calendar.NOVEMBER && month <= Calendar.FEBRUARY) {
                        baseYear + 1
                    } else {
                        baseYear
                    }
                }
            }
        }

        val dueCal = Calendar.getInstance().apply {
            clear()
            set(resolvedYear, month, day, 0, 0, 0)
        }
        // Reject impossible dates like 31 Feb if Calendar rolled over
        if (dueCal.get(Calendar.MONTH) != month || dueCal.get(Calendar.DAY_OF_MONTH) != day) {
            return null
        }
        // Guard against wildly stale dates (> 365 days away from now)
        val diffDays = kotlin.math.abs(dueCal.timeInMillis - startOfDayMillis(nowMillis)) / TimeUnit.DAYS.toMillis(1)
        if (diffDays > 365L) return null
        return dueCal.timeInMillis
    }

    fun selectUpcomingRemindersToAlert(
        messages: List<SmsRecord>,
        alreadyAlertedIds: Set<Long>,
        nowMillis: Long
    ): List<SmsRecord> {
        val todayStart = startOfDayMillis(nowMillis)
        val dayMs = TimeUnit.DAYS.toMillis(1)
        return messages.filter { msg ->
            val remType = msg.meta.reminderType ?: return@filter false
            if (msg.meta.reminderCompleted) return@filter false
            if (msg.id in alreadyAlertedIds) return@filter false

            val dueStart = parseReminderDueDayStartMillis(
                dueDateText = msg.meta.reminderDueDate,
                referenceTimestamp = msg.timestamp,
                nowMillis = nowMillis
            ) ?: return@filter false

            val deltaFromToday = dueStart - todayStart
            when (remType) {
                ReminderType.BILL, ReminderType.FLIGHT, ReminderType.TRAIN, ReminderType.APPOINTMENT ->
                    deltaFromToday in 0L..dayMs
                ReminderType.DELIVERY ->
                    deltaFromToday == 0L
            }
        }.sortedBy { it.timestamp }
    }

    private fun startOfDayMillis(timestamp: Long, addDays: Int = 0): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timestamp
            if (addDays != 0) add(Calendar.DAY_OF_YEAR, addDays)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}

/**
 * Periodically checks for upcoming bills, flights, trains, and deliveries due today or tomorrow
 * and posts a one-time proactive reminder notification per SMS.
 */
class ProactiveReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as SiftSmsApplication
        if (!app.repository.hasReadSmsPermission()) return Result.success()

        val config = app.cleanupPreferences.getConfig()
        if (!config.proactiveReminderAlerts) return Result.success()

        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alertedIds = prefs.getStringSet(KEY_ALERTED_IDS, emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toMutableSet()

        val messages = app.repository.syncAndLoadAllSms()
        val dueNow = ReminderAlertEvaluator.selectUpcomingRemindersToAlert(
            messages = messages,
            alreadyAlertedIds = alertedIds,
            nowMillis = System.currentTimeMillis()
        )

        var notified = 0
        for (msg in dueNow.take(5)) {
            SmsNotificationManager.showUpcomingReminderAlert(
                context = applicationContext,
                msg = msg,
                hideSensitiveOnLockScreen = config.hideSensitiveOnLockScreen
            )
            alertedIds.add(msg.id)
            notified++
        }

        if (notified > 0) {
            // Keep set bounded to latest 300 reminder IDs
            val trimmed = alertedIds.sortedDescending().take(300).map { it.toString() }.toSet()
            prefs.edit().putStringSet(KEY_ALERTED_IDS, trimmed).apply()
        }
        return Result.success(workDataOf("reminders_notified" to notified))
    }

    companion object {
        private const val WORK_NAME = "sift_proactive_reminder_alerts"
        private const val PREFS_NAME = "sift_alerted_reminders"
        private const val KEY_ALERTED_IDS = "alerted_sms_ids"

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<ProactiveReminderWorker>(6, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}

/**
 * Periodically creates a rotating XML SMS backup in app-private storage according to the user's
 * configured Auto Backup Schedule ("Daily", "Weekly", "Monthly", or cancelled when "Off").
 */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as SiftSmsApplication
        if (!app.repository.hasReadSmsPermission()) return Result.success()

        val config = app.cleanupPreferences.getConfig()
        if (SmsBackupManager.backupIntervalDays(config.autoBackupFrequency) == null) {
            return Result.success()
        }

        return try {
            val messages = app.repository.syncAndLoadAllSms()
            if (messages.isEmpty()) return Result.success()
            val (_, sizeKb) = SmsBackupManager.createScheduledLocalBackup(applicationContext, messages)
            app.cleanupPreferences.recordBackupMetadata(
                timestamp = System.currentTimeMillis(),
                sizeKb = sizeKb,
                count = messages.size
            )
            Result.success(workDataOf("backed_up_count" to messages.size, "size_kb" to sizeKb))
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "sift_scheduled_auto_backup"

        fun schedule(context: Context, frequency: String) {
            val wm = WorkManager.getInstance(context)
            val intervalDays = SmsBackupManager.backupIntervalDays(frequency)
            if (intervalDays == null) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(intervalDays, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
