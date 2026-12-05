package com.opensmsorganizer.app.backup

import com.opensmsorganizer.app.data.ParsedSmsMetaEntity
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class SmsBackupManagerTest {

    private fun makeRecord(
        id: Long,
        address: String,
        senderName: String,
        body: String,
        timestamp: Long,
        isOutgoing: Boolean = false,
        read: Boolean = true
    ): SmsRecord {
        return SmsRecord(
            id = id,
            threadId = id,
            address = address,
            normalizedAddress = address,
            senderName = senderName,
            body = body,
            timestamp = timestamp,
            isOutgoing = isOutgoing,
            read = read,
            subscriptionId = 1,
            meta = ParsedSmsMetaEntity(
                smsId = id,
                normalizedAddress = address,
                detectedCategory = SmsCategory.PERSONAL
            )
        )
    }

    @Test
    fun escapeXmlAttribute_escapesReservedCharactersAndStripsIllegalControlChars() {
        val raw = "A & B <tag> \"quote\" 'apos'\nline2\u0000\u0007"
        val escaped = SmsBackupManager.escapeXmlAttribute(raw)
        assertEquals("A &amp; B &lt;tag&gt; &quot;quote&quot; &apos;apos&apos;&#10;line2", escaped)
    }

    @Test
    fun serializeAndParseBackupXml_roundTripsMessagesWithSpecialCharactersAndDirection() {
        val messages = listOf(
            makeRecord(
                id = 1L,
                address = "+919800000001",
                senderName = "Alex & Co.",
                body = "Hi <Alex>, \"dinner\" at 8'o clock?\nSee you!",
                timestamp = 1_733_200_000_000L,
                isOutgoing = false,
                read = false
            ),
            makeRecord(
                id = 2L,
                address = "AD-HDFCBK-T",
                senderName = "HDFC Bank",
                body = "Rs. 500 debited",
                timestamp = 1_733_200_060_000L,
                isOutgoing = true,
                read = true
            )
        )

        val xml = SmsBackupManager.serializeMessagesToXml(messages)
        assertTrue(xml.contains("count=\"2\""))

        val parsed = SmsBackupManager.parseBackupXml(
            ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8))
        )
        assertEquals(2, parsed.size)

        assertEquals("+919800000001", parsed[0].address)
        assertEquals("Alex & Co.", parsed[0].contactName)
        assertEquals("Hi <Alex>, \"dinner\" at 8'o clock?\nSee you!", parsed[0].body)
        assertEquals(1_733_200_000_000L, parsed[0].date)
        assertEquals(SmsBackupManager.TYPE_INBOX, parsed[0].type)
        assertEquals(0, parsed[0].read)

        assertEquals("AD-HDFCBK-T", parsed[1].address)
        assertEquals("Rs. 500 debited", parsed[1].body)
        assertEquals(SmsBackupManager.TYPE_SENT, parsed[1].type)
        assertEquals(1, parsed[1].read)
    }

    @Test
    fun parseBackupXml_skipsBlankAddressAndUsesFallbackDefaultsForMissingAttributes() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <smses count="2">
              <sms address="   " body="Should skip" date="1000" />
              <sms address="+919800000005" body="Minimal entry" />
            </smses>
        """.trimIndent()

        val fallbackNow = 1_700_000_000_000L
        val parsed = SmsBackupManager.parseBackupXml(
            stream = ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)),
            defaultTimestamp = fallbackNow
        )

        assertEquals(1, parsed.size)
        assertEquals("+919800000005", parsed[0].address)
        assertEquals("Minimal entry", parsed[0].body)
        assertEquals(fallbackNow, parsed[0].date)
        assertEquals(SmsBackupManager.TYPE_INBOX, parsed[0].type)
        assertEquals(1, parsed[0].read)
    }

    @Test
    fun filterRestorableMessages_skipsExistingAndWithinFileDuplicates() {
        val existingKeys = mutableSetOf("+919800000001|1000")
        val parsed = listOf(
            ParsedBackupSms("+919800000001", "Already present", 1000L, 1, 1),
            ParsedBackupSms("+919800000002", "Brand new", 2000L, 1, 1),
            ParsedBackupSms("+919800000002", "Duplicate in same file", 2000L, 1, 1),
            ParsedBackupSms("+919800000002", "Different timestamp", 3000L, 2, 1)
        )

        val (toRestore, skipped) = SmsBackupManager.filterRestorableMessages(parsed, existingKeys)

        assertEquals(2, toRestore.size)
        assertEquals(2, skipped)
        assertEquals("Brand new", toRestore[0].body)
        assertEquals("Different timestamp", toRestore[1].body)
        assertTrue(existingKeys.contains("+919800000002|2000"))
        assertTrue(existingKeys.contains("+919800000002|3000"))
    }

    @Test
    fun parseBackupXml_rejectsExternalDtdEntityDeclarations() {
        val xxePayload = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE smses [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <smses count="1">
              <sms address="TEST" body="&xxe;" date="1000" />
            </smses>
        """.trimIndent()

        var threwOrSafe = false
        try {
            val parsed = SmsBackupManager.parseBackupXml(
                ByteArrayInputStream(xxePayload.toByteArray(StandardCharsets.UTF_8))
            )
            // Even if a parser implementation ignores disallow-doctype-decl, it must not expand entity
            assertFalse(parsed.any { it.body.contains("root:") })
            threwOrSafe = true
        } catch (_: Exception) {
            threwOrSafe = true
        }
        assertTrue(threwOrSafe)
    }

    @Test
    fun backupIntervalDays_mapsConfiguredFrequenciesAndDisablesOff() {
        assertEquals(1L, requireNotNull(SmsBackupManager.backupIntervalDays("Daily")))
        assertEquals(1L, requireNotNull(SmsBackupManager.backupIntervalDays("  daily ")))
        assertEquals(7L, requireNotNull(SmsBackupManager.backupIntervalDays("Weekly")))
        assertEquals(30L, requireNotNull(SmsBackupManager.backupIntervalDays("Monthly")))
        assertNull(SmsBackupManager.backupIntervalDays("Off"))
        assertNull(SmsBackupManager.backupIntervalDays("Unknown"))
    }

    @Test
    fun selectBackupsToPrune_keepsNewestSnapshotsAndPrunesOverflow() {
        val newestFirst = listOf(
            "auto_20261207.xml",
            "auto_20261206.xml",
            "auto_20261205.xml",
            "auto_20261204.xml",
            "auto_20261203.xml",
            "auto_20261202.xml",
            "auto_20261201.xml"
        )
        assertEquals(
            listOf("auto_20261202.xml", "auto_20261201.xml"),
            SmsBackupManager.selectBackupsToPrune(newestFirst, maxKeep = 5)
        )
        assertTrue(
            SmsBackupManager.selectBackupsToPrune(newestFirst.take(5), maxKeep = 5).isEmpty()
        )
        assertTrue(
            SmsBackupManager.selectBackupsToPrune(emptyList(), maxKeep = 5).isEmpty()
        )
    }
}
