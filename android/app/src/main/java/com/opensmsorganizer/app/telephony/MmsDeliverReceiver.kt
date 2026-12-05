package com.opensmsorganizer.app.telephony

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * Mandatory BroadcastReceiver for WAP_PUSH_DELIVER (MMS) required for Android Default SMS App role.
 */
class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        // Trigger MMS PDU download & storage via SmsManager.downloadMultimediaMessage when MMS is configured
    }
}
