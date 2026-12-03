package com.siftsms.app.telephony

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.siftsms.app.MainActivity
import com.siftsms.app.data.SmsCategory

object SmsNotificationManager {

    const val CHANNEL_PERSONAL = "sift_personal"
    const val CHANNEL_TRANSACTIONS = "sift_transactions_otp"
    const val CHANNEL_PROMOTIONS = "sift_promotions"
    const val CHANNEL_REMINDERS = "sift_reminders"

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_PERSONAL,
                "Personal Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "SMS from personal contacts and family" },
            NotificationChannel(
                CHANNEL_TRANSACTIONS,
                "Transactions & OTPs",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Bank alerts, UPI updates, and one-time passwords" },
            NotificationChannel(
                CHANNEL_PROMOTIONS,
                "Promotions & Offers",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Quiet notifications for promotional offers" },
            NotificationChannel(
                CHANNEL_REMINDERS,
                "Bill & Travel Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Upcoming bills, flights, trains, and deliveries" }
        )
        nm.createNotificationChannels(channels)
    }

    fun showIncomingSmsNotification(
        context: Context,
        smsId: Long,
        address: String,
        displayName: String,
        body: String,
        category: SmsCategory,
        otpCode: String?
    ) {
        val channelId = when (category) {
            SmsCategory.PERSONAL -> CHANNEL_PERSONAL
            SmsCategory.TRANSACTIONS -> CHANNEL_TRANSACTIONS
            SmsCategory.PROMOTIONS -> CHANNEL_PROMOTIONS
            SmsCategory.SPAM -> return
        }

        val notifId = smsId.toInt()
        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_address", address)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(if (otpCode != null) "$displayName · OTP $otpCode" else displayName)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .setPriority(
                if (category == SmsCategory.PROMOTIONS) NotificationCompat.PRIORITY_LOW
                else NotificationCompat.PRIORITY_HIGH
            )

        // One-tap Copy OTP button right in Android notification shade
        if (!otpCode.isNullOrBlank()) {
            val copyIntent = PendingIntent.getBroadcast(
                context,
                notifId + 1000,
                Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_COPY_OTP
                    putExtra(NotificationActionReceiver.EXTRA_OTP_CODE, otpCode)
                    putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notifId)
                    putExtra(NotificationActionReceiver.EXTRA_SMS_ID, smsId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Copy $otpCode", copyIntent)

            val deleteOtpIntent = PendingIntent.getBroadcast(
                context,
                notifId + 2000,
                Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_DELETE_SMS
                    putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notifId)
                    putExtra(NotificationActionReceiver.EXTRA_SMS_ID, smsId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Delete OTP", deleteOtpIntent)
        } else {
            val markReadIntent = PendingIntent.getBroadcast(
                context,
                notifId + 3000,
                Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_MARK_READ
                    putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notifId)
                    putExtra(NotificationActionReceiver.EXTRA_SMS_ID, smsId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Mark as Read", markReadIntent)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS permission not yet granted on Android 13+
        }
    }
}

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_COPY_OTP = "com.siftsms.app.ACTION_COPY_OTP"
        const val ACTION_MARK_READ = "com.siftsms.app.ACTION_MARK_READ"
        const val ACTION_DELETE_SMS = "com.siftsms.app.ACTION_DELETE_SMS"
        const val EXTRA_OTP_CODE = "extra_otp_code"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_SMS_ID = "extra_sms_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        val smsId = intent.getLongExtra(EXTRA_SMS_ID, -1L)

        when (intent.action) {
            ACTION_COPY_OTP -> {
                val otp = intent.getStringExtra(EXTRA_OTP_CODE) ?: return
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("OTP Code", otp))
                Toast.makeText(context, "Copied OTP $otp", Toast.LENGTH_SHORT).show()
                markMessageRead(context, smsId)
            }
            ACTION_MARK_READ -> {
                markMessageRead(context, smsId)
            }
            ACTION_DELETE_SMS -> {
                if (smsId > 0L) {
                    val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, smsId)
                    context.contentResolver.delete(uri, null, null)
                }
            }
        }

        if (notifId != -1) {
            NotificationManagerCompat.from(context).cancel(notifId)
        }
    }

    private fun markMessageRead(context: Context, smsId: Long) {
        if (smsId <= 0L) return
        val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, smsId)
        val values = ContentValues().apply {
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
        }
        context.contentResolver.update(uri, values, null, null)
    }
}
