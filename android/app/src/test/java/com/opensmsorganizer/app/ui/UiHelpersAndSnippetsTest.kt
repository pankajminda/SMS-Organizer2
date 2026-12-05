package com.opensmsorganizer.app.ui

import androidx.compose.ui.graphics.Color
import com.opensmsorganizer.app.data.ParsedSmsMetaEntity
import com.opensmsorganizer.app.data.ReminderType
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

class UiHelpersAndSnippetsTest {

    // --- Sender Initials & Avatar Color ---

    @Test
    fun senderInitials_handlesMultiWordSingleWordSymbolsAndBlank() {
        assertEquals("HB", senderInitials("HDFC Bank"))
        assertEquals("IA", senderInitials("IndiGo Airlines"))
        assertEquals("SW", senderInitials("Swiggy"))
        assertEquals("A", senderInitials("A"))
        assertEquals("#", senderInitials("   ---  "))
        assertEquals("#", senderInitials(""))
    }

    @Test
    fun pickSenderAvatarColor_isDeterministicForSameSeed() {
        val first = pickSenderAvatarColor("HDFC Bank")
        val second = pickSenderAvatarColor("HDFC Bank")
        assertEquals(first, second)
    }

    // --- Search Snippet & Highlighting ---

    @Test
    fun buildMatchSnippet_trimsPrefixWhenMatchIsDeepInLongBody() {
        val shortBody = "Your OTP is 482916"
        assertEquals(shortBody, buildMatchSnippet(shortBody, listOf("482916")))

        val longBody =
            "Dear valued customer, thank you for using our banking services every single day. Your order reference SWIGGY-9981 has been delivered to reception."
        val snippet = buildMatchSnippet(longBody, listOf("SWIGGY-9981"))
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.contains("SWIGGY-9981"))
        assertTrue(snippet.length < longBody.length)
    }

    @Test
    fun buildHighlightedText_mergesOverlappingMatchesCaseInsensitively() {
        val highlighted = buildHighlightedText(
            text = "HDFC Bank UPI payment via HDFC",
            terms = listOf("hdfc", "hdfc bank", "   "),
            highlightBg = Color(0xFFFFEB3B),
            highlightFg = Color(0xFF000000)
        )

        assertEquals("HDFC Bank UPI payment via HDFC", highlighted.text)
        // "HDFC" (0..4) and "HDFC Bank" (0..9) merge into one span (0..9), plus second "HDFC" (26..30)
        assertEquals(2, highlighted.spanStyles.size)
        assertEquals(0, highlighted.spanStyles[0].start)
        assertEquals(9, highlighted.spanStyles[0].end)
        assertEquals(26, highlighted.spanStyles[1].start)
        assertEquals(30, highlighted.spanStyles[1].end)

        val emptyHighlight = buildHighlightedText(
            text = "No match here",
            terms = listOf("xyz"),
            highlightBg = Color(0xFFFFEB3B),
            highlightFg = Color(0xFF000000)
        )
        assertTrue(emptyHighlight.spanStyles.isEmpty())
    }

    // --- Formatting Helpers ---

    @Test
    fun formatMoneyFast_omitsDecimalForWholeNumbersAndRetainsUpToTwoDecimals() {
        val intFormatter = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            maximumFractionDigits = 0
            minimumFractionDigits = 0
        }
        val decFormatter = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 0
        }

        assertEquals(intFormatter.format(12500.0), formatMoneyFast(12500.0))
        assertEquals(decFormatter.format(1250.75), formatMoneyFast(1250.75))
    }

    @Test
    fun formatShortTime_returnsNonBlankReadableTimestamp() {
        val formatted = formatShortTime(1_733_200_000_000L)
        assertTrue(formatted.isNotBlank())
        assertTrue(formatted.contains(":"))
    }

    // --- Partial Copy Snippets ---

    @Test
    fun extractCopyableSnippets_extractsDeduplicatedStructuredAndRegexTokensWithCap() {
        val msg = SmsRecord(
            id = 1L,
            threadId = 1L,
            address = "AD-INDIGO-S",
            normalizedAddress = "INDIGO",
            senderName = "IndiGo Airlines",
            body = "OTP 482916 for PNR AB12CD3. Paid Rs. 4,500.50. Track at https://indigo.example/t/123. Call +919800000001.",
            timestamp = 1_733_200_000_000L,
            isOutgoing = false,
            read = true,
            subscriptionId = 1,
            meta = ParsedSmsMetaEntity(
                smsId = 1L,
                normalizedAddress = "INDIGO",
                detectedCategory = SmsCategory.TRANSACTIONS,
                otpCode = "482916",
                reminderRefCode = "AB12CD3",
                offerCode = "FLY10"
            )
        )

        val snippets = extractCopyableSnippets(msg)
        val values = snippets.map { it.second }

        assertTrue(snippets.size <= 8)
        assertEquals("OTP" to "482916", snippets[0])
        assertEquals("Ref / PNR" to "AB12CD3", snippets[1])
        assertEquals("Code" to "FLY10", snippets[2])
        assertTrue(values.contains("Rs. 4,500.50"))
        assertTrue(values.contains("https://indigo.example/t/123"))
        assertTrue(values.contains("919800000001"))
        // 482916 must not be duplicated by the fallback number regex
        assertEquals(1, values.count { it == "482916" })
    }

    // --- Compose SMS Segmentation & Schedule Presets ---

    @Test
    fun calculateSmsSegmentInfo_computesCounterVisibilityAndMultipartSegments() {
        val shortDraft = calculateSmsSegmentInfo("Hello!")
        assertEquals(6, shortDraft.charCount)
        assertFalse(shortDraft.showCounter)
        assertEquals(1, shortDraft.segments)
        assertEquals("6 / 160", shortDraft.label)

        val thresholdDraft = calculateSmsSegmentInfo("a".repeat(80))
        assertTrue(thresholdDraft.showCounter)
        assertEquals(1, thresholdDraft.segments)
        assertEquals("80 / 160", thresholdDraft.label)

        val exactSingle = calculateSmsSegmentInfo("a".repeat(160))
        assertEquals(1, exactSingle.segments)
        assertEquals("160 / 160", exactSingle.label)

        val twoSegments = calculateSmsSegmentInfo("a".repeat(161))
        assertEquals(2, twoSegments.segments)
        assertEquals("161 · 2 SMS", twoSegments.label)

        val threeSegments = calculateSmsSegmentInfo("a".repeat(307))
        assertEquals(3, threeSegments.segments)
        assertEquals("307 · 3 SMS", threeSegments.label)
    }

    @Test
    fun buildSchedulePresets_buildsExpectedFixedAndTomorrowMorningDelays() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 3, 21, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val presets = buildSchedulePresets(nowMillis = cal.timeInMillis)
        assertEquals(4, presets.size)
        assertEquals("In 30m", presets[0].label)
        assertEquals(30L, presets[0].delayMinutes)
        assertEquals("In 1 hr", presets[1].label)
        assertEquals(60L, presets[1].delayMinutes)
        assertEquals("In 3 hrs", presets[2].label)
        assertEquals(180L, presets[2].delayMinutes)
        assertEquals("Tomorrow 9 AM", presets[3].label)
        // From 21:00 to next day 09:00 = 12 hours = 720 minutes
        assertEquals(720L, presets[3].delayMinutes)
    }

    // --- Smart Search Filter Chips ---

    @Test
    fun matchesQuickSearchFilter_matchesOtpLinksBillsStarredAndUnreadAccurately() {
        val base = SmsRecord(
            id = 10L,
            threadId = 10L,
            address = "AD-BANK-S",
            normalizedAddress = "BANK",
            senderName = "Demo Bank",
            body = "Plain alert without url",
            timestamp = 1_733_200_000_000L,
            isOutgoing = false,
            read = true,
            subscriptionId = 1,
            meta = ParsedSmsMetaEntity(
                smsId = 10L,
                normalizedAddress = "BANK",
                detectedCategory = SmsCategory.TRANSACTIONS
            )
        )

        val otpMsg = base.copy(meta = base.meta.copy(otpCode = "912834"))
        assertTrue(matchesQuickSearchFilter(otpMsg, QuickSearchFilter.OTP))
        assertFalse(matchesQuickSearchFilter(base, QuickSearchFilter.OTP))

        val linkMsg = base.copy(body = "Track invoice at https://pay.example.com/bill/99")
        val wwwMsg = base.copy(body = "Visit www.example.com for details")
        assertTrue(matchesQuickSearchFilter(linkMsg, QuickSearchFilter.LINKS))
        assertTrue(matchesQuickSearchFilter(wwwMsg, QuickSearchFilter.LINKS))
        assertFalse(matchesQuickSearchFilter(base, QuickSearchFilter.LINKS))

        val billMsg = base.copy(meta = base.meta.copy(reminderType = ReminderType.BILL))
        val flightMsg = base.copy(meta = base.meta.copy(reminderType = ReminderType.FLIGHT))
        assertTrue(matchesQuickSearchFilter(billMsg, QuickSearchFilter.BILLS))
        assertFalse(matchesQuickSearchFilter(flightMsg, QuickSearchFilter.BILLS))

        val starredMsg = base.copy(meta = base.meta.copy(starred = true))
        assertTrue(matchesQuickSearchFilter(starredMsg, QuickSearchFilter.STARRED))
        assertFalse(matchesQuickSearchFilter(base, QuickSearchFilter.STARRED))

        val unreadIncoming = base.copy(isOutgoing = false, read = false)
        val unreadOutgoing = base.copy(isOutgoing = true, read = false)
        assertTrue(matchesQuickSearchFilter(unreadIncoming, QuickSearchFilter.UNREAD))
        assertFalse(matchesQuickSearchFilter(unreadOutgoing, QuickSearchFilter.UNREAD))
        assertFalse(matchesQuickSearchFilter(base, QuickSearchFilter.UNREAD))
    }
}
