package com.opensmsorganizer.app.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.FileProvider
import com.opensmsorganizer.app.data.SmsRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

data class RestoreResult(
    val restoredCount: Int,
    val skippedDuplicates: Int
)

internal data class ParsedBackupSms(
    val address: String,
    val body: String,
    val date: Long,
    val type: Int,
    val read: Int,
    val contactName: String = ""
)

/**
 * Exports and restores SMS messages in standard Android "SMS Backup & Restore" XML format.
 * Supports direct Save to Google Drive via FileProvider and duplicate-safe restore from
 * Google Drive or local storage via Android Storage Access Framework.
 */
object SmsBackupManager {

    internal const val TYPE_INBOX = 1
    internal const val TYPE_SENT = 2
    internal const val MAX_ROTATING_BACKUPS = 5

    internal fun backupIntervalDays(frequency: String): Long? {
        return when (frequency.trim().lowercase(Locale.ROOT)) {
            "daily" -> 1L
            "weekly" -> 7L
            "monthly" -> 30L
            else -> null
        }
    }

    internal fun selectBackupsToPrune(
        fileNamesSortedNewestFirst: List<String>,
        maxKeep: Int = MAX_ROTATING_BACKUPS
    ): List<String> {
        if (maxKeep <= 0) return fileNamesSortedNewestFirst
        return if (fileNamesSortedNewestFirst.size <= maxKeep) emptyList()
        else fileNamesSortedNewestFirst.drop(maxKeep)
    }

    internal fun escapeXmlAttribute(value: String): String {
        val sb = StringBuilder(value.length + 16)
        for (ch in value) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                '\n' -> sb.append("&#10;")
                '\r' -> sb.append("&#13;")
                '\t' -> sb.append("&#9;")
                else -> {
                    val code = ch.code
                    // Strip XML 1.0 illegal control characters so generated XML is always well-formed
                    if (code >= 0x20) sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    internal fun serializeMessagesToXml(messages: List<SmsRecord>): String {
        val sb = StringBuilder(messages.size * 180 + 96)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        sb.append("<smses count=\"").append(messages.size).append("\">\n")
        for (msg in messages) {
            sb.append("  <sms protocol=\"0\"")
                .append(" address=\"").append(escapeXmlAttribute(msg.address)).append('"')
                .append(" date=\"").append(msg.timestamp).append('"')
                .append(" type=\"").append(if (msg.isOutgoing) TYPE_SENT else TYPE_INBOX).append('"')
                .append(" body=\"").append(escapeXmlAttribute(msg.body)).append('"')
                .append(" read=\"").append(if (msg.read) "1" else "0").append('"')
                .append(" contact_name=\"").append(escapeXmlAttribute(msg.senderName)).append('"')
                .append(" />\n")
        }
        sb.append("</smses>\n")
        return sb.toString()
    }

    internal fun parseBackupXml(
        stream: InputStream,
        defaultTimestamp: Long = System.currentTimeMillis()
    ): List<ParsedBackupSms> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            // Hardened against XXE / external DTD resolution
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            isExpandEntityReferences = false
        }
        val doc = factory.newDocumentBuilder().parse(stream)
        val nodes = doc.getElementsByTagName("sms")
        val results = ArrayList<ParsedBackupSms>(nodes.length)
        for (i in 0 until nodes.length) {
            val elem = nodes.item(i) as? Element ?: continue
            val address = elem.getAttribute("address").trim()
            if (address.isBlank()) continue
            val body = elem.getAttribute("body")
            val date = elem.getAttribute("date").toLongOrNull() ?: defaultTimestamp
            val type = elem.getAttribute("type").toIntOrNull() ?: TYPE_INBOX
            val read = elem.getAttribute("read").toIntOrNull() ?: 1
            val contactName = elem.getAttribute("contact_name")
            results.add(
                ParsedBackupSms(
                    address = address,
                    body = body,
                    date = date,
                    type = type,
                    read = read,
                    contactName = contactName
                )
            )
        }
        return results
    }

    internal fun filterRestorableMessages(
        parsed: List<ParsedBackupSms>,
        existingKeys: MutableSet<String>
    ): Pair<List<ParsedBackupSms>, Int> {
        val toRestore = mutableListOf<ParsedBackupSms>()
        var skipped = 0
        for (sms in parsed) {
            val key = "${sms.address}|${sms.date}"
            if (existingKeys.contains(key)) {
                skipped++
            } else {
                existingKeys.add(key)
                toRestore.add(sms)
            }
        }
        return toRestore to skipped
    }

    private fun writeXmlToStream(stream: OutputStream, messages: List<SmsRecord>) {
        stream.write(serializeMessagesToXml(messages).toByteArray(StandardCharsets.UTF_8))
    }

    suspend fun exportToXml(context: Context, uri: Uri, messages: List<SmsRecord>): Int =
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                writeXmlToStream(stream, messages)
            }
            messages.size
        }

    /**
     * Writes an automated rotating XML backup to internal app storage and prunes
     * snapshots beyond [MAX_ROTATING_BACKUPS]. Returns (backupFile, sizeKb).
     */
    suspend fun createScheduledLocalBackup(
        context: Context,
        messages: List<SmsRecord>
    ): Pair<File, Long> = withContext(Dispatchers.IO) {
        val backupDir = File(context.filesDir, "auto_backups").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val outFile = File(backupDir, "opensms-auto-backup-$stamp.xml")
        outFile.outputStream().use { stream ->
            writeXmlToStream(stream, messages)
        }
        val existingSorted = backupDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".xml") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        val namesToPrune = selectBackupsToPrune(existingSorted.map { it.name }).toSet()
        existingSorted.forEach { f ->
            if (f.name in namesToPrune) runCatching { f.delete() }
        }
        val sizeKb = (outFile.length() / 1024L).coerceAtLeast(1L)
        outFile to sizeKb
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
            val outFile = File(backupDir, "opensms-organizer-backup-$dateStamp.xml")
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
            val parsed = parseBackupXml(stream)
            val (toInsert, skippedDupes) = filterRestorableMessages(parsed, existingKeys)
            skipped += skippedDupes

            for (sms in toInsert) {
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, sms.address)
                    put(Telephony.Sms.BODY, sms.body)
                    put(Telephony.Sms.DATE, sms.date)
                    put(Telephony.Sms.TYPE, sms.type)
                    put(Telephony.Sms.READ, sms.read)
                    put(Telephony.Sms.SEEN, 1)
                }
                val targetUri = if (sms.type == Telephony.Sms.MESSAGE_TYPE_SENT) {
                    Telephony.Sms.Sent.CONTENT_URI
                } else {
                    Telephony.Sms.Inbox.CONTENT_URI
                }
                if (context.contentResolver.insert(targetUri, values) != null) {
                    restored++
                }
            }
        }
        RestoreResult(restoredCount = restored, skippedDuplicates = skipped)
    }
}
