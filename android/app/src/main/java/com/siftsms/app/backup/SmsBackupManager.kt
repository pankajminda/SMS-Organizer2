package com.siftsms.app.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.util.Xml
import androidx.core.content.FileProvider
import com.siftsms.app.data.SmsRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RestoreResult(
    val restoredCount: Int,
    val skippedDuplicates: Int
)

/**
 * Exports and restores SMS messages in standard Android "SMS Backup & Restore" XML format.
 * Supports direct Save to Google Drive via FileProvider and duplicate-safe restore from
 * Google Drive or local storage via Android Storage Access Framework.
 */
object SmsBackupManager {

    private fun writeXmlToStream(stream: OutputStream, messages: List<SmsRecord>) {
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

    suspend fun exportToXml(context: Context, uri: Uri, messages: List<SmsRecord>): Int =
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                writeXmlToStream(stream, messages)
            }
            messages.size
        }

    /**
     * Writes an XML backup to app cache and returns a content:// Uri via FileProvider
     * ready to be sent directly to Google Drive ("Save to Drive").
     */
    suspend fun createDriveBackupUri(context: Context, messages: List<SmsRecord>): Pair<Uri, Int> =
        withContext(Dispatchers.IO) {
            val backupDir = File(context.cacheDir, "backups").apply { mkdirs() }
            // Clean previous temporary backup files to keep cache lean
            backupDir.listFiles()?.forEach { it.delete() }

            val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val outFile = File(backupDir, "sms-organizer2-backup-$dateStamp.xml")
            outFile.outputStream().use { stream ->
                writeXmlToStream(stream, messages)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            uri to messages.size
        }

    private fun loadExistingMessageKeys(context: Context): HashSet<String> {
        val keys = HashSet<String>()
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.DATE),
                null,
                null,
                null
            )?.use { cursor ->
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                while (cursor.moveToNext()) {
                    val addr = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty().trim() else ""
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    if (addr.isNotBlank() && date > 0L) {
                        keys.add("$addr|$date")
                    }
                }
            }
        }
        return keys
    }

    suspend fun importFromXml(context: Context, uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val existingKeys = loadExistingMessageKeys(context)
        var restored = 0
        var skipped = 0

        context.contentResolver.openInputStream(uri)?.use { stream ->
            val parser = Xml.newPullParser()
            parser.setInput(stream, "UTF-8")
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name == "sms") {
                    val address = parser.getAttributeValue(null, "address").orEmpty().trim()
                    val body = parser.getAttributeValue(null, "body").orEmpty()
                    val date = parser.getAttributeValue(null, "date")?.toLongOrNull()
                        ?: System.currentTimeMillis()
                    val type = parser.getAttributeValue(null, "type")?.toIntOrNull()
                        ?: Telephony.Sms.MESSAGE_TYPE_INBOX
                    val read = parser.getAttributeValue(null, "read")?.toIntOrNull() ?: 1

                    if (address.isNotBlank()) {
                        val key = "$address|$date"
                        if (existingKeys.contains(key)) {
                            skipped++
                        } else {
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
                                existingKeys.add(key)
                                restored++
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        }
        RestoreResult(restoredCount = restored, skippedDuplicates = skipped)
    }
}
