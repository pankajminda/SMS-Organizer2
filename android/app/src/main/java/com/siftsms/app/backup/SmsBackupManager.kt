package com.siftsms.app.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.util.Xml
import com.siftsms.app.data.SmsRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

/**
 * Exports and restores SMS messages in standard Android "SMS Backup & Restore" XML format
 * via Storage Access Framework URIs (100% local, compatible with Google Drive / local files).
 */
object SmsBackupManager {

    suspend fun exportToXml(context: Context, uri: Uri, messages: List<SmsRecord>): Int =
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                val serializer = Xml.newSerializer()
                serializer.setOutput(stream, "UTF-8")
                serializer.startDocument("UTF-8", true)
                serializer.startTag("", "smses")
                serializer.attribute("", "count", messages.size.toString())

                for (msg in messages) {
                    serializer.startTag("", "sms")
                    serializer.attribute("", "protocol", "0")
                    serializer.attribute("", "address", msg.address)
                    serializer.attribute("", "date", msg.timestamp.toString())
                    serializer.attribute("", "type", if (msg.isOutgoing) "2" else "1")
                    serializer.attribute("", "body", msg.body)
                    serializer.attribute("", "read", if (msg.read) "1" else "0")
                    serializer.attribute("", "contact_name", msg.senderName)
                    serializer.endTag("", "sms")
                }

                serializer.endTag("", "smses")
                serializer.endDocument()
            }
            messages.size
        }

    suspend fun importFromXml(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        var restored = 0
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val parser = Xml.newPullParser()
            parser.setInput(stream, "UTF-8")
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name == "sms") {
                    val address = parser.getAttributeValue(null, "address").orEmpty()
                    val body = parser.getAttributeValue(null, "body").orEmpty()
                    val date = parser.getAttributeValue(null, "date")?.toLongOrNull()
                        ?: System.currentTimeMillis()
                    val type = parser.getAttributeValue(null, "type")?.toIntOrNull()
                        ?: Telephony.Sms.MESSAGE_TYPE_INBOX
                    val read = parser.getAttributeValue(null, "read")?.toIntOrNull() ?: 1

                    if (address.isNotBlank()) {
                        val values = ContentValues().apply {
                            put(Telephony.Sms.ADDRESS, address)
                            put(Telephony.Sms.BODY, body)
                            put(Telephony.Sms.DATE, date)
                            put(Telephony.Sms.TYPE, type)
                            put(Telephony.Sms.READ, read)
                            put(Telephony.Sms.SEEN, 1)
                        }
                        val targetUri = if (type == Telephony.Sms.MESSAGE_TYPE_SENT) {
                            Telephony.Sms.Sent.CONTENT_URI
                        } else {
                            Telephony.Sms.Inbox.CONTENT_URI
                        }
                        if (context.contentResolver.insert(targetUri, values) != null) {
                            restored++
                        }
                    }
                }
                eventType = parser.next()
            }
        }
        restored
    }
}
