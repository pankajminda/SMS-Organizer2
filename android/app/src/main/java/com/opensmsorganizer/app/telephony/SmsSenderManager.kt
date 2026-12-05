package com.opensmsorganizer.app.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

data class ActiveSimInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val carrierName: String,
    val displayName: String
)

object SmsSenderManager {

    const val ACTION_SMS_SENT = "com.opensmsorganizer.app.ACTION_SMS_SENT"
    const val ACTION_SMS_DELIVERED = "com.opensmsorganizer.app.ACTION_SMS_DELIVERED"
    const val EXTRA_SMS_URI = "extra_sms_uri"

    @SuppressLint("MissingPermission")
    fun getActiveSims(context: Context): List<ActiveSimInfo> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        val subManager = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return subManager.activeSubscriptionInfoList.orEmpty().map { info ->
            ActiveSimInfo(
                subscriptionId = info.subscriptionId,
                slotIndex = info.simSlotIndex + 1,
                carrierName = info.carrierName?.toString().orEmpty(),
                displayName = info.displayName?.toString()?.ifBlank { "SIM ${info.simSlotIndex + 1}" }
                    ?: "SIM ${info.simSlotIndex + 1}"
            )
        }
    }

    fun sendSms(
        context: Context,
        address: String,
        body: String,
        subscriptionId: Int = -1
    ): Long {
        val smsManager = resolveSmsManager(context, subscriptionId)

        // Write outgoing message to system Telephony.Sms.Sent provider
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            if (subscriptionId != -1) {
                put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
            }
        }
        val insertedUri = context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, values)
        val requestCode = (System.currentTimeMillis() and 0xFFFF).toInt()

        val sentIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, SmsDeliveryStatusReceiver::class.java).apply {
                action = ACTION_SMS_SENT
                putExtra(EXTRA_SMS_URI, insertedUri?.toString())
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deliveredIntent = PendingIntent.getBroadcast(
            context,
            requestCode + 1,
            Intent(context, SmsDeliveryStatusReceiver::class.java).apply {
                action = ACTION_SMS_DELIVERED
                putExtra(EXTRA_SMS_URI, insertedUri?.toString())
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val parts = smsManager.divideMessage(body)
        if (parts.size > 1) {
            val sentIntents = ArrayList(parts.map { sentIntent })
            val deliveredIntents = ArrayList(parts.map { deliveredIntent })
            smsManager.sendMultipartTextMessage(address, null, parts, sentIntents, deliveredIntents)
        } else {
            smsManager.sendTextMessage(address, null, body, sentIntent, deliveredIntent)
        }

        return insertedUri?.lastPathSegment?.toLongOrNull() ?: System.currentTimeMillis()
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(context: Context, subscriptionId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (subscriptionId != -1) base.createForSubscriptionId(subscriptionId) else base
        } else {
            if (subscriptionId != -1) {
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } else {
                SmsManager.getDefault()
            }
        }
    }
}

class SmsDeliveryStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uriString = intent.getStringExtra(SmsSenderManager.EXTRA_SMS_URI) ?: return
        val uri = android.net.Uri.parse(uriString)
        val values = ContentValues()
        when (intent.action) {
            SmsSenderManager.ACTION_SMS_SENT -> {
                val nextType = if (resultCode == Activity.RESULT_OK) {
                    Telephony.Sms.MESSAGE_TYPE_SENT
                } else {
                    Telephony.Sms.MESSAGE_TYPE_FAILED
                }
                values.put(Telephony.Sms.TYPE, nextType)
            }
            SmsSenderManager.ACTION_SMS_DELIVERED -> {
                values.put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_COMPLETE)
            }
        }
        if (values.size() > 0) {
            context.contentResolver.update(uri, values, null, null)
        }
    }
}
