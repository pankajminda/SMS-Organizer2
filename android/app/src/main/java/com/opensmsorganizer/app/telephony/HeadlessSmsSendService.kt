package com.opensmsorganizer.app.telephony

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.telephony.TelephonyManager

/**
 * Mandatory Service handling android.intent.action.RESPOND_VIA_MESSAGE so users can reject
 * incoming phone calls with a quick SMS response through OpenSMS Organizer.
 */
class HeadlessSmsSendService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            val message = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val recipient = extractRecipient(intent.data)
            if (recipient.isNotBlank() && message.isNotBlank()) {
                SmsSenderManager.sendSms(
                    context = this,
                    address = recipient,
                    body = message,
                    subscriptionId = -1
                )
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun extractRecipient(uri: Uri?): String {
        val raw = uri?.schemeSpecificPart.orEmpty()
        return raw.substringBefore('?').trim()
    }
}
