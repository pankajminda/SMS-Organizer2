package com.siftsms.app.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.siftsms.app.SiftSmsApplication
import com.siftsms.app.data.SmsCategory
import com.siftsms.app.telephony.DefaultSmsRoleHelper
import com.siftsms.app.telephony.SmsSenderManager
import java.util.concurrent.TimeUnit

/**
 * Background Machine Learning Classification Service.
 * Periodically (and on user feedback/reclassification) builds historical per-sender interaction
 * profiles (replies, read ratios, stars, pins, blocks, overrides), retrains the on-device
 * Naive Bayes model, and re-scores SMS metadata in Room without blocking the UI.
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

        return try {
            val reclassifiedCount = app.repository.runBackgroundMlTrainingAndClassification()
            Result.success(workDataOf("reclassified_count" to reclassifiedCount))
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "sift_periodic_ml_classifier"
        private const val IMMEDIATE_WORK_NAME = "sift_immediate_ml_classifier"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<MlClassificationWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<MlClassificationWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}

/**
 * Periodic daily worker that deletes expired OTPs, old promotions, and spam directly from
 * Android's Telephony.Sms ContentProvider while protecting starred messages.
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
        val allSms = app.repository.syncAndLoadAllSms()
        val now = System.currentTimeMillis()
        val dayMs = TimeUnit.DAYS.toMillis(1)

        val idsToDelete = allSms.filter { msg ->
            if (msg.meta.starred) return@filter false
            val age = now - msg.timestamp
            when {
                config.otpRetentionDays > 0 && msg.meta.otpCode != null && age > config.otpRetentionDays * dayMs -> true
                config.promoRetentionDays > 0 && msg.meta.detectedCategory == SmsCategory.PROMOTIONS && age > config.promoRetentionDays * dayMs -> true
                config.spamRetentionDays > 0 && msg.meta.detectedCategory == SmsCategory.SPAM && age > config.spamRetentionDays * dayMs -> true
                else -> false
            }
        }.map { it.id }

        if (idsToDelete.isNotEmpty()) {
            app.repository.deleteSmsByIds(idsToDelete)
        }

        return Result.success(workDataOf("deleted_count" to idsToDelete.size))
    }

    companion object {
        private const val WORK_NAME = "sift_daily_auto_cleanup"

        fun scheduleDaily(context: Context) {
            val request = PeriodicWorkRequestBuilder<AutoCleanupWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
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
