package com.opensmsorganizer.app.engine

import java.net.URI
import java.util.Locale

enum class LinkRiskLevel {
    SAFE,
    CAUTION,
    HIGH_RISK
}

enum class DetectedSpanKind {
    URL,
    PHONE
}

data class DetectedTextSpan(
    val start: Int,
    val end: Int,
    val displayText: String,
    val normalizedTarget: String,
    val kind: DetectedSpanKind
)

data class LinkSafetyReport(
    val rawUrl: String,
    val normalizedUrl: String,
    val host: String,
    val riskLevel: LinkRiskLevel,
    val reasons: List<String>,
    val isBlockedScheme: Boolean = false
)

data class MessageSafetyAssessment(
    val riskLevel: LinkRiskLevel,
    val reasons: List<String>,
    val links: List<LinkSafetyReport>
)

/**
 * Pure-Kotlin, on-device smishing & phishing link analyzer and interactive span extractor.
 * Strictly allows only http/https web URLs and digit-sanitized tel: numbers.
 */
object LinkSafetyAnalyzer {

    private val URL_REGEX = Regex(
        """(?i)\b(?:https?://[^\s<>"'()\[\]{}]+|(?<![@\w])www\.[^\s<>"'()\[\]{}]+)"""
    )

    private val PHONE_REGEX = Regex(
        """(?<![\dA-Za-z])(?:\+\d{1,3}[\s-]?)?(?:\(?\d{3,5}\)?(?:[\s-]?\d{3,6}){1,2})(?![\dA-Za-z])"""
    )

    private val TRAILING_PUNCTUATION = setOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')

    private val NON_PHONE_PREFIX_REGEX = Regex(
        """(?i)(?:rs\.?|inr|usd|eur|gbp|₹|\$|€|£|a/c|acct|account|ref|utr|order|txn|id|pnr|otp)[\s:#-]*$"""
    )

    private val IPV4_REGEX = Regex("""^(?:\d{1,3}\.){3}\d{1,3}$""")

    private val URL_SHORTENERS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "rb.gy", "cutt.ly",
        "is.gd", "ow.ly", "shorturl.at", "tiny.cc", "rebrand.ly", "s.id",
        "bitly.com", "short.io", "t.ly", "v.gd", "bl.ink", "lnkd.in"
    )

    private val SUSPICIOUS_TLDS = setOf(
        "xyz", "top", "click", "loan", "tk", "ml", "ga", "cf", "gq",
        "buzz", "work", "zip", "mov", "icu", "vip", "cfd", "sbs", "quest"
    )

    private val DANGEROUS_FILE_EXTENSIONS = listOf(".apk", ".exe", ".scr", ".bat", ".msi", ".jar")

    private val OFFICIAL_BRAND_DOMAINS: Map<String, Set<String>> = mapOf(
        "hdfc" to setOf("hdfcbank.com", "hdfcbank.net", "hdfc.com", "hdfclife.com", "hdfcsec.com"),
        "icici" to setOf("icicibank.com", "icicidirect.com", "icicilombard.com", "iciciprulife.com"),
        "sbi" to setOf("sbi.co.in", "onlinesbi.sbi", "sbicard.com", "sbigeneral.in"),
        "axis" to setOf("axisbank.com", "axisbank.co.in", "axisdirect.in"),
        "kotak" to setOf("kotak.com", "kotaksecurities.com"),
        "paytm" to setOf("paytm.com", "paytm.in", "paytmbank.com"),
        "phonepe" to setOf("phonepe.com"),
        "amazon" to setOf("amazon.in", "amazon.com", "amzn.in", "amzn.to"),
        "flipkart" to setOf("flipkart.com", "fkrt.it"),
        "bluedart" to setOf("bluedart.com"),
        "indiapost" to setOf("indiapost.gov.in"),
        "airtel" to setOf("airtel.in", "airtel.com"),
        "jio" to setOf("jio.com"),
        "irctc" to setOf("irctc.co.in"),
        "incometax" to setOf("incometax.gov.in", "incometaxindia.gov.in"),
        "uidai" to setOf("uidai.gov.in"),
        "aadhaar" to setOf("uidai.gov.in"),
        "epfo" to setOf("epfindia.gov.in"),
        "paypal" to setOf("paypal.com"),
        "chase" to setOf("chase.com"),
        "citibank" to setOf("citi.com", "citibank.com", "online.citibank.co.in")
    )

    private val BRAND_DISPLAY_NAMES: Map<String, String> = mapOf(
        "hdfc" to "HDFC Bank",
        "icici" to "ICICI Bank",
        "sbi" to "SBI",
        "axis" to "Axis Bank",
        "kotak" to "Kotak Bank",
        "paytm" to "Paytm",
        "phonepe" to "PhonePe",
        "amazon" to "Amazon",
        "flipkart" to "Flipkart",
        "bluedart" to "Blue Dart",
        "indiapost" to "India Post",
        "airtel" to "Airtel",
        "jio" to "Jio",
        "irctc" to "IRCTC",
        "incometax" to "Income Tax",
        "uidai" to "UIDAI",
        "aadhaar" to "Aadhaar",
        "epfo" to "EPFO",
        "paypal" to "PayPal",
        "chase" to "Chase",
        "citibank" to "Citibank"
    )

    private val URGENT_SMISHING_PATTERNS: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)\bkyc\b.{0,32}\b(expir|pend|suspend|block|updat|verif|incomplet)""") to
            "Uses urgent KYC verification language common in phishing",
        Regex("""(?i)\b(account|a/c|card|sim|netbanking|upi)\b.{0,28}\b(block|suspend|deactivat|frozen|terminat|closed)""") to
            "Threatens account or card suspension to create urgency",
        Regex("""(?i)\belectricity\b.{0,35}\b(disconnect|power\s*cut|cut\s*off|tonight)""") to
            "Matches electricity disconnection scam pattern",
        Regex("""(?i)\b(pan|aadhaar|aadhar)\b.{0,28}\b(block|suspend|link|update|verify|expire)""") to
            "Requests urgent PAN/Aadhaar verification",
        Regex("""(?i)\b(won|winner|lottery|jackpot|lucky\s+draw|cash\s+prize)\b""") to
            "Claims an unexpected prize or lottery win",
        Regex("""(?i)\b(customs|parcel|shipment)\b.{0,32}\b(held|fee|duty|address\s+incomplet|redeliver)""") to
            "Matches fake delivery fee or parcel-hold scam pattern",
        Regex("""(?i)\b(challan|traffic\s+fine)\b.{0,32}\b(pay|pending|court|link|apk)""") to
            "Matches fake traffic challan payment scam pattern",
        Regex("""(?i)\b(install|download)\b.{0,24}\b(apk|app\s+from\s+link|support\s+app)""") to
            "Asks to install an unverified app outside the Play Store"
    )

    private val PERSONAL_MOBILE_SENDER_REGEX = Regex("""^\+?\d{10,15}$""")

    /**
     * Extracts non-overlapping clickable URLs (http/https/www) and phone numbers from SMS text.
     */
    fun extractInteractiveSpans(text: String): List<DetectedTextSpan> {
        if (text.isBlank()) return emptyList()
        val spans = mutableListOf<DetectedTextSpan>()

        // 1. URLs take priority over phone numbers
        for (match in URL_REGEX.findAll(text)) {
            var end = match.range.last + 1
            val start = match.range.first
            while (end > start && text[end - 1] in TRAILING_PUNCTUATION) {
                end--
            }
            if (end <= start) continue
            val raw = text.substring(start, end)
            val normalized = normalizeSafeWebUrl(raw) ?: continue
            spans.add(
                DetectedTextSpan(
                    start = start,
                    end = end,
                    displayText = raw,
                    normalizedTarget = normalized,
                    kind = DetectedSpanKind.URL
                )
            )
        }

        // 2. Phone numbers (10-15 digits, excluding OTPs, currency amounts, and URL overlaps)
        for (match in PHONE_REGEX.findAll(text)) {
            val start = match.range.first
            val end = match.range.last + 1
            if (spans.any { start < it.end && end > it.start }) continue

            val raw = match.value.trim()
            val digitsOnly = raw.filter { it.isDigit() }
            if (digitsOnly.length !in 10..15) continue

            // Skip currency amounts, account/reference/order numbers
            val prefixWindowStart = (start - 16).coerceAtLeast(0)
            val prefix = text.substring(prefixWindowStart, start)
            if (NON_PHONE_PREFIX_REGEX.containsMatchIn(prefix)) continue

            // Avoid matching decimal numbers while still allowing sentence-ending periods
            if (start >= 2 && text[start - 1] == '.' && text[start - 2].isDigit()) continue
            if (end + 1 < text.length && text[end] == '.' && text[end + 1].isDigit()) continue

            val telTarget = if (raw.startsWith("+")) "+$digitsOnly" else digitsOnly
            spans.add(
                DetectedTextSpan(
                    start = start,
                    end = end,
                    displayText = raw,
                    normalizedTarget = telTarget,
                    kind = DetectedSpanKind.PHONE
                )
            )
        }

        return spans.sortedBy { it.start }
    }

    /**
     * Validates and normalizes an external web URL. Strictly allows http/https only.
     * Returns null for blocked schemes (javascript:, data:, file:, intent:, etc.).
     */
    fun normalizeSafeWebUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return trimmed
        }
        if (lower.startsWith("www.")) {
            return "https://$trimmed"
        }
        // Reject any other explicit scheme (javascript:, data:, file:, intent:, etc.)
        return null
    }

    /**
     * Evaluates a single URL in the context of its SMS body and sender.
     */
    fun analyzeUrl(
        rawUrl: String,
        messageBody: String = "",
        senderAddress: String = ""
    ): LinkSafetyReport {
        val normalized = normalizeSafeWebUrl(rawUrl)
        if (normalized == null) {
            return LinkSafetyReport(
                rawUrl = rawUrl,
                normalizedUrl = "",
                host = "",
                riskLevel = LinkRiskLevel.HIGH_RISK,
                reasons = listOf("Blocked unsupported or unsafe link scheme"),
                isBlockedScheme = true
            )
        }

        val parsedUri = runCatching { URI(normalized) }.getOrNull()
        val scheme = parsedUri?.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return LinkSafetyReport(
                rawUrl = rawUrl,
                normalizedUrl = "",
                host = "",
                riskLevel = LinkRiskLevel.HIGH_RISK,
                reasons = listOf("Blocked unsupported or unsafe link scheme"),
                isBlockedScheme = true
            )
        }

        val rawAuthority = parsedUri?.rawAuthority.orEmpty()
        val host = extractHost(parsedUri, normalized).lowercase(Locale.ROOT)
        val pathLower = (parsedUri?.rawPath.orEmpty() + " " + parsedUri?.rawQuery.orEmpty()).lowercase(Locale.ROOT)

        val reasons = mutableListOf<String>()
        var risk = LinkRiskLevel.SAFE

        fun elevate(level: LinkRiskLevel, reason: String) {
            if (reason !in reasons) reasons.add(reason)
            if (level.ordinal > risk.ordinal) risk = level
        }

        if (host.isBlank()) {
            elevate(LinkRiskLevel.HIGH_RISK, "Malformed link destination")
        }

        // 1. Userinfo "@" obfuscation (e.g., https://hdfcbank.com@evil.xyz)
        if (rawAuthority.contains("@") || parsedUri?.userInfo != null) {
            elevate(LinkRiskLevel.HIGH_RISK, "Link disguises its real destination using '@' credentials")
        }

        // 2. Direct IP address host
        if (IPV4_REGEX.matches(host) || host.startsWith("[")) {
            elevate(LinkRiskLevel.HIGH_RISK, "Points to a raw IP address instead of a verified website")
        }

        // 3. Punycode / lookalike IDN encoding or non-ASCII characters in host
        if (host.contains("xn--") || host.any { it.code > 127 }) {
            elevate(LinkRiskLevel.HIGH_RISK, "Uses lookalike internationalized domain encoding")
        }

        // 4. Direct installable APK / executable download
        if (DANGEROUS_FILE_EXTENSIONS.any { ext -> pathLower.contains(ext) }) {
            elevate(LinkRiskLevel.HIGH_RISK, "Links directly to an installable app or executable file")
        }

        // 5. URL shortener
        val isShortener = URL_SHORTENERS.any { short -> host == short || host.endsWith(".$short") }
        if (isShortener) {
            elevate(LinkRiskLevel.CAUTION, "Shortened link hides its final destination")
        }

        // 6. High-abuse / free TLD
        val tld = host.substringAfterLast('.', "")
        val hasSuspiciousTld = tld in SUSPICIOUS_TLDS
        if (hasSuspiciousTld) {
            elevate(LinkRiskLevel.CAUTION, "Uses a domain extension (.$tld) frequently seen in SMS scams")
        }

        // 7. Brand impersonation inside host (e.g., hdfc-kyc-update.com, sbi-reward.xyz)
        for ((brandKey, officialDomains) in OFFICIAL_BRAND_DOMAINS) {
            val isOfficial = officialDomains.any { d -> host == d || host.endsWith(".$d") }
            if (isOfficial) continue

            val hostHasBrand = host.contains(brandKey)
            val bodyOrSenderMentionsBrand =
                messageBody.contains(brandKey, ignoreCase = true) ||
                    senderAddress.contains(brandKey, ignoreCase = true)

            if (hostHasBrand) {
                val brandLabel = BRAND_DISPLAY_NAMES[brandKey] ?: brandKey.uppercase(Locale.ROOT)
                elevate(
                    LinkRiskLevel.HIGH_RISK,
                    "Domain mimics $brandLabel but is not an official $brandLabel website"
                )
                break
            } else if (bodyOrSenderMentionsBrand && (isShortener || hasSuspiciousTld)) {
                val brandLabel = BRAND_DISPLAY_NAMES[brandKey] ?: brandKey.uppercase(Locale.ROOT)
                elevate(
                    LinkRiskLevel.HIGH_RISK,
                    "Mentions $brandLabel while linking to an unverified domain ($host)"
                )
                break
            }
        }

        // 8. Unencrypted HTTP
        if (scheme == "http") {
            elevate(LinkRiskLevel.CAUTION, "Uses an unencrypted HTTP connection")
        }

        // 9. Urgent smishing lure text combined with a non-official link
        val lureReasons = detectSmishingLures(messageBody)
        val isTrustedOfficialDomain = OFFICIAL_BRAND_DOMAINS.values.any { domains ->
            domains.any { d -> host == d || host.endsWith(".$d") }
        }
        if (lureReasons.isNotEmpty() && !isTrustedOfficialDomain) {
            elevate(LinkRiskLevel.HIGH_RISK, lureReasons.first())
        }

        // 10. Personal 10-digit mobile number sending urgent/bank-style links
        val cleanedSender = senderAddress.replace(Regex("""[\s()-]"""), "")
        if (PERSONAL_MOBILE_SENDER_REGEX.matches(cleanedSender) &&
            !isTrustedOfficialDomain &&
            (lureReasons.isNotEmpty() || isShortener || hasSuspiciousTld)
        ) {
            elevate(
                LinkRiskLevel.HIGH_RISK,
                "Sent from a personal phone number rather than an official sender ID"
            )
        }

        return LinkSafetyReport(
            rawUrl = rawUrl,
            normalizedUrl = normalized,
            host = host.ifBlank { normalized },
            riskLevel = risk,
            reasons = reasons,
            isBlockedScheme = false
        )
    }

    /**
     * Assesses an entire SMS message for smishing/phishing link threats.
     * Outgoing messages are always treated as SAFE for warning banners.
     */
    fun assessMessage(
        body: String,
        senderAddress: String = "",
        isOutgoing: Boolean = false
    ): MessageSafetyAssessment {
        if (body.isBlank() || isOutgoing) {
            return MessageSafetyAssessment(
                riskLevel = LinkRiskLevel.SAFE,
                reasons = emptyList(),
                links = emptyList()
            )
        }

        val urlSpans = extractInteractiveSpans(body).filter { it.kind == DetectedSpanKind.URL }
        val linkReports = urlSpans.map { span ->
            analyzeUrl(
                rawUrl = span.displayText,
                messageBody = body,
                senderAddress = senderAddress
            )
        }

        val combinedReasons = LinkedHashSet<String>()
        var highestRisk = LinkRiskLevel.SAFE

        for (report in linkReports) {
            if (report.riskLevel.ordinal > highestRisk.ordinal) {
                highestRisk = report.riskLevel
            }
            combinedReasons.addAll(report.reasons)
        }

        // Even without a URL, flag classic linkless smishing (e.g., "Electricity will be disconnected tonight, call 98xxx")
        if (linkReports.isEmpty()) {
            val lures = detectSmishingLures(body)
            val hasPhone = extractInteractiveSpans(body).any { it.kind == DetectedSpanKind.PHONE }
            val cleanedSender = senderAddress.replace(Regex("""[\s()-]"""), "")
            val fromPersonalNumber = PERSONAL_MOBILE_SENDER_REGEX.matches(cleanedSender)
            if (lures.isNotEmpty() && (hasPhone || fromPersonalNumber)) {
                highestRisk = if (lures.size >= 2 || (hasPhone && fromPersonalNumber)) {
                    LinkRiskLevel.HIGH_RISK
                } else {
                    LinkRiskLevel.CAUTION
                }
                combinedReasons.addAll(lures)
            }
        }

        return MessageSafetyAssessment(
            riskLevel = highestRisk,
            reasons = combinedReasons.toList(),
            links = linkReports
        )
    }

    private fun detectSmishingLures(body: String): List<String> {
        if (body.isBlank()) return emptyList()
        return URGENT_SMISHING_PATTERNS.mapNotNull { (regex, reason) ->
            if (regex.containsMatchIn(body)) reason else null
        }
    }

    private fun extractHost(uri: URI?, fallbackUrl: String): String {
        val uriHost = uri?.host
        if (!uriHost.isNullOrBlank()) return uriHost
        // Fallback for URLs with underscores or unusual chars that URI.host leaves null
        val afterScheme = fallbackUrl.substringAfter("://", "")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPart = authority.substringAfterLast('@')
        return if (hostPart.startsWith("[")) {
            hostPart.substringBefore(']') + "]"
        } else {
            hostPart.substringBefore(':')
        }
    }
}
