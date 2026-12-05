package com.opensmsorganizer.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkSafetyAnalyzerTest {

    // --- Interactive Span Extraction ---

    @Test
    fun extractInteractiveSpans_extractsUrlsWithoutTrailingPunctuationAndNormalizesWww() {
        val text = "Track at https://www.hdfcbank.com/track?id=42. Or visit www.amazon.in/orders, thanks!"
        val spans = LinkSafetyAnalyzer.extractInteractiveSpans(text)

        assertEquals(2, spans.size)
        assertEquals(DetectedSpanKind.URL, spans[0].kind)
        assertEquals("https://www.hdfcbank.com/track?id=42", spans[0].displayText)
        assertEquals("https://www.hdfcbank.com/track?id=42", spans[0].normalizedTarget)

        assertEquals(DetectedSpanKind.URL, spans[1].kind)
        assertEquals("www.amazon.in/orders", spans[1].displayText)
        assertEquals("https://www.amazon.in/orders", spans[1].normalizedTarget)
    }

    @Test
    fun extractInteractiveSpans_extractsPhoneNumbersWhileIgnoringOtpsAndCurrencyOrReferenceIds() {
        val text = "OTP 482916 for Ref 987654321012. Paid Rs. 9876543210. Call +91 98201-44120 for help."
        val spans = LinkSafetyAnalyzer.extractInteractiveSpans(text)

        assertEquals(1, spans.size)
        assertEquals(DetectedSpanKind.PHONE, spans[0].kind)
        assertEquals("+91 98201-44120", spans[0].displayText)
        assertEquals("+919820144120", spans[0].normalizedTarget)
    }

    // --- Scheme Allowlist & Injection Blocking ---

    @Test
    fun normalizeSafeWebUrl_blocksDangerousSchemesAndAllowsHttpHttpsWww() {
        assertNull(LinkSafetyAnalyzer.normalizeSafeWebUrl("javascript:alert(1)"))
        assertNull(LinkSafetyAnalyzer.normalizeSafeWebUrl("data:text/html,<script>alert(1)</script>"))
        assertNull(LinkSafetyAnalyzer.normalizeSafeWebUrl("file:///etc/passwd"))
        assertNull(LinkSafetyAnalyzer.normalizeSafeWebUrl("intent://scan/#Intent;end"))

        assertEquals("https://example.com", LinkSafetyAnalyzer.normalizeSafeWebUrl("https://example.com"))
        assertEquals("http://example.com", LinkSafetyAnalyzer.normalizeSafeWebUrl("http://example.com"))
        assertEquals("https://www.example.com", LinkSafetyAnalyzer.normalizeSafeWebUrl("www.example.com"))
    }

    @Test
    fun analyzeUrl_blocksUnsupportedSchemeWithHighRiskFlag() {
        val report = LinkSafetyAnalyzer.analyzeUrl("javascript:alert(1)")
        assertEquals(LinkRiskLevel.HIGH_RISK, report.riskLevel)
        assertTrue(report.isBlockedScheme)
        assertEquals("", report.normalizedUrl)
    }

    // --- Technical URL Threat Heuristics ---

    @Test
    fun analyzeUrl_flagsUserinfoSpoofingRawIpPunycodeAndApkDownloadsAsHighRisk() {
        val userinfo = LinkSafetyAnalyzer.analyzeUrl("https://hdfcbank.com@evil.example/login")
        assertEquals(LinkRiskLevel.HIGH_RISK, userinfo.riskLevel)
        assertTrue(userinfo.reasons.any { it.contains("@") })

        val rawIp = LinkSafetyAnalyzer.analyzeUrl("http://45.33.12.9/kyc")
        assertEquals(LinkRiskLevel.HIGH_RISK, rawIp.riskLevel)
        assertTrue(rawIp.reasons.any { it.contains("IP address", ignoreCase = true) })

        val punycode = LinkSafetyAnalyzer.analyzeUrl("https://xn--hdfcbnk-9wa.com/verify")
        assertEquals(LinkRiskLevel.HIGH_RISK, punycode.riskLevel)

        val apk = LinkSafetyAnalyzer.analyzeUrl("https://downloads.example.com/echallan.apk")
        assertEquals(LinkRiskLevel.HIGH_RISK, apk.riskLevel)
        assertTrue(apk.reasons.any { it.contains("installable", ignoreCase = true) })
    }

    @Test
    fun analyzeUrl_marksOfficialBankHttpsLinkSafeAndFlagsLookalikeDomainHighRisk() {
        val official = LinkSafetyAnalyzer.analyzeUrl(
            rawUrl = "https://www.hdfcbank.com/personal/pay",
            messageBody = "Your HDFC Bank statement is ready at https://www.hdfcbank.com/personal/pay",
            senderAddress = "AD-HDFCBK"
        )
        assertEquals(LinkRiskLevel.SAFE, official.riskLevel)
        assertTrue(official.reasons.isEmpty())

        val lookalike = LinkSafetyAnalyzer.analyzeUrl(
            rawUrl = "https://hdfc-kyc-verify.xyz/login",
            messageBody = "URGENT: Your HDFC KYC expired. Verify at https://hdfc-kyc-verify.xyz/login",
            senderAddress = "+919800000099"
        )
        assertEquals(LinkRiskLevel.HIGH_RISK, lookalike.riskLevel)
        assertTrue(lookalike.reasons.any { it.contains("HDFC Bank") })
    }

    @Test
    fun analyzeUrl_shortenerAloneIsCautionButEscalatesToHighRiskWithSmishingLure() {
        val benignShort = LinkSafetyAnalyzer.analyzeUrl(
            rawUrl = "https://bit.ly/team-notes",
            messageBody = "Here are the meeting notes https://bit.ly/team-notes",
            senderAddress = "Alex"
        )
        assertEquals(LinkRiskLevel.CAUTION, benignShort.riskLevel)

        val scamShort = LinkSafetyAnalyzer.analyzeUrl(
            rawUrl = "https://bit.ly/kyc-now",
            messageBody = "Your SBI account will be blocked today. Update KYC immediately at https://bit.ly/kyc-now",
            senderAddress = "+919811112222"
        )
        assertEquals(LinkRiskLevel.HIGH_RISK, scamShort.riskLevel)
    }

    @Test
    fun analyzeUrl_flagsUnencryptedHttpAsCaution() {
        val report = LinkSafetyAnalyzer.analyzeUrl("http://example.org/status")
        assertEquals(LinkRiskLevel.CAUTION, report.riskLevel)
        assertTrue(report.reasons.any { it.contains("HTTP") })
    }

    // --- Whole-Message Smishing Assessment ---

    @Test
    fun assessMessage_flagsLinklessElectricityDisconnectionScamFromPersonalNumber() {
        val scam = LinkSafetyAnalyzer.assessMessage(
            body = "Dear consumer your electricity will be disconnected tonight at 9:30 PM because last month bill not updated. Call officer 9876543210 immediately.",
            senderAddress = "+919800112233",
            isOutgoing = false
        )
        assertEquals(LinkRiskLevel.HIGH_RISK, scam.riskLevel)
        assertTrue(scam.reasons.any { it.contains("electricity", ignoreCase = true) })
    }

    @Test
    fun assessMessage_neverFlagsOutgoingMessagesAsIncomingThreats() {
        val outgoing = LinkSafetyAnalyzer.assessMessage(
            body = "Look at this scam I got: http://hdfc-kyc-verify.xyz/login",
            senderAddress = "+919800112233",
            isOutgoing = true
        )
        assertEquals(LinkRiskLevel.SAFE, outgoing.riskLevel)
        assertFalse(outgoing.reasons.isNotEmpty())
    }
}
