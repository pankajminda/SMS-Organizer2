package com.siftsms.app.engine

import com.siftsms.app.data.CustomRuleEntity
import com.siftsms.app.data.ParsedSmsMetaEntity
import com.siftsms.app.data.ReminderType
import com.siftsms.app.data.SmsCategory

data class ExtractedOtp(val code: String, val expiresAt: Long)

data class AnalyzedSmsResult(
    val smsId: Long,
    val normalizedAddress: String,
    val senderName: String,
    val category: SmsCategory,
    val otp: ExtractedOtp?,
    val metaEntity: ParsedSmsMetaEntity
)

/**
 * 100% On-Device SMS Classification & Extraction Engine.
 * Runs locally with zero network calls to classify Personal, Transactions, Promotions, and Spam,
 * and extract OTPs, bank/UPI transactions, bill/travel/delivery reminders, and coupon offers.
 */
object SmsIntelligenceEngine {

    private val bankPatterns = listOf(
        Regex("HDFC", RegexOption.IGNORE_CASE) to "HDFC Bank",
        Regex("ICICI", RegexOption.IGNORE_CASE) to "ICICI Bank",
        Regex("SBI", RegexOption.IGNORE_CASE) to "State Bank of India",
        Regex("AXIS", RegexOption.IGNORE_CASE) to "Axis Bank",
        Regex("KOTAK", RegexOption.IGNORE_CASE) to "Kotak Bank",
        Regex("AMEX", RegexOption.IGNORE_CASE) to "American Express",
        Regex("CHASE", RegexOption.IGNORE_CASE) to "Chase Bank",
        Regex("CITI", RegexOption.IGNORE_CASE) to "Citibank",
        Regex("PAYTM", RegexOption.IGNORE_CASE) to "Paytm"
    )

    private val dltPrefixRegex = Regex("^(AD|VM|VK|JX|JD|BZ|DM|TM|QP|CP|AX|BP|IM|MD)-?", RegexOption.IGNORE_CASE)
    private val phoneNumberRegex = Regex("^\\+?\\d[\\d\\s()-]{6,}$")

    private val otpKeywordRegex = Regex(
        "\\b(otp|one[\\s-]?time[\\s-]?password|verification\\s?code|security\\s?code|passcode|login\\s?code|auth\\s?code)\\b",
        RegexOption.IGNORE_CASE
    )
    private val otpExplicitRegex = Regex(
        "(?:otp|code|passcode|pin)(?:\\s+is|\\s*[:#-])?\\s*(\\d{4,8})\\b",
        RegexOption.IGNORE_CASE
    )
    private val otpSixDigitRegex = Regex("\\b(\\d{6})\\b")

    private val spamPatterns = listOf(
        Regex("\\b(congratulations!?\\s+you\\s+(?:have\\s+)?won|lottery|jackpot|claim\\s+your\\s+prize)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(kyc\\s+(?:expired|suspended|blocked)|account\\s+will\\s+be\\s+blocked\\s+today|update\\s+pan\\s+immediately)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(earn\\s+(?:₹|rs\\.?|\\$)?\\s*\\d{4,6}\\s*(?:daily|per\\s+day)|instant\\s+loan\\s+without\\s+cibil)\\b", RegexOption.IGNORE_CASE)
    )

    private val amountRegex = Regex("(?:₹|Rs\\.?|INR|\\$|USD|€|EUR|£|GBP)\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE)
    private val balanceRegex = Regex(
        "(?:avl\\.?\\s*bal|avail(?:able)?\\s*bal(?:ance)?|bal(?:ance)?(?:\\s*is)?)[:\\s]*(?:₹|Rs\\.?|INR|\\$|USD|€|£)?\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)",
        RegexOption.IGNORE_CASE
    )
    private val accountRegex = Regex("(?:a/c|acct|account|card|ending(?:\\s+in)?|xx|x{2,4})[\\s:-]*([xX*]*\\d{4})\\b", RegexOption.IGNORE_CASE)
    private val merchantRegex = Regex(
        "(?:at|to|towards|via\\s+UPI\\s+to|VPA|merchant)\\s+([A-Za-z0-9 &'.@_-]{2,32}?)(?:\\s+on|\\s+ref|\\s+avl|\\s+bal|\\s+using|\\.|,|$)",
        RegexOption.IGNORE_CASE
    )

    fun normalizeAddress(address: String): String {
        val trimmed = address.trim().uppercase()
        if (phoneNumberRegex.matches(trimmed)) {
            return trimmed.replace(Regex("[^+0-9]"), "")
        }
        return dltPrefixRegex.replace(trimmed, "").replace(Regex("[^A-Z0-9]"), "").ifBlank { trimmed }
    }

    fun inferDisplayName(address: String, contactName: String?): String {
        if (!contactName.isNullOrBlank()) return contactName
        bankPatterns.firstOrNull { it.first.containsMatchIn(address) }?.let { return it.second }
        return when {
            address.contains("INDIGO", true) -> "IndiGo Airlines"
            address.contains("IRCTC", true) -> "IRCTC Rail"
            address.contains("AMZN", true) || address.contains("AMAZON", true) -> "Amazon"
            address.contains("AIRTEL", true) -> "Airtel"
            address.contains("SWIGGY", true) -> "Swiggy"
            address.contains("ZOMATO", true) -> "Zomato"
            address.contains("MYNTRA", true) -> "Myntra"
            else -> address
        }
    }

    fun analyze(
        smsId: Long,
        address: String,
        senderName: String?,
        body: String,
        timestamp: Long,
        customRules: List<CustomRuleEntity> = emptyList(),
        isOutgoing: Boolean = false
    ): AnalyzedSmsResult {
        val normalized = normalizeAddress(address)
        val displayName = inferDisplayName(address, senderName)

        // 1. OTP extraction
        val otp: ExtractedOtp? = if (!isOutgoing && otpKeywordRegex.containsMatchIn(body)) {
            val code = otpExplicitRegex.find(body)?.groupValues?.get(1)
                ?: otpSixDigitRegex.find(body)?.groupValues?.get(1)
            code?.let { ExtractedOtp(it, timestamp + 10 * 60 * 1000L) }
        } else null

        // 2. Transaction extraction
        val isPromo = Regex("\\b(get\\s+up\\s+to|cashback\\s+offer|pre-approved|use\\s+code|flat\\s+\\d+%?\\s+off)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)
        val isDebit = Regex("\\b(debited|spent|paid|deducted|withdrawn|charged|purchase)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)
        val isCredit = Regex("\\b(credited|received|deposited|refund(?:ed)?|salary\\s+credited)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)
        val isBillNoticeOnly = Regex("\\b(bill\\s+of|statement\\s+generated|total\\s+due)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
            !Regex("\\b(paid|debited)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)

        var txnType: String? = null
        var txnAmount: Double? = null
        var txnCurrency: String? = null
        var txnBank: String? = null
        var txnMask: String? = null
        var txnMerchant: String? = null
        var txnBalance: Double? = null
        var txnCategory: String? = null
        var txnMethod: String? = null

        if (!isOutgoing && !isPromo && !isBillNoticeOnly && (isDebit || isCredit)) {
            val amt = amountRegex.find(body)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
            if (amt != null && amt > 0.0) {
                txnType = if (isDebit && !isCredit) "DEBIT" else if (isCredit && !isDebit) "CREDIT" else "DEBIT"
                txnAmount = amt
                txnCurrency = detectCurrency(body)
                txnBank = bankPatterns.firstOrNull { it.first.containsMatchIn(address) || it.first.containsMatchIn(body) }?.second ?: displayName
                txnMask = accountRegex.find(body)?.groupValues?.get(1)?.takeLast(4)?.let { "••$it" } ?: "••0000"
                txnMerchant = merchantRegex.find(body)?.groupValues?.get(1)?.trim()?.ifBlank { displayName } ?: displayName
                txnBalance = balanceRegex.find(body)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
                txnMethod = when {
                    body.contains("UPI", true) || body.contains("VPA", true) -> "UPI"
                    body.contains("card", true) -> "Card"
                    body.contains("NEFT", true) || body.contains("IMPS", true) -> "NetBanking"
                    else -> "Account"
                }
                txnCategory = classifyExpenseCategory(body, txnMerchant, txnType == "CREDIT")
            }
        }

        // 3. Reminder extraction (Flight, Train, Bill, Delivery)
        var remType: ReminderType? = null
        var remTitle: String? = null
        var remDueDate: String? = null
        var remAmount: Double? = null
        var remRef: String? = null

        if (!isOutgoing) {
            when {
                Regex("\\b(flight|boarding|indigo|vistara|delta|united)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
                    Regex("\\b(pnr|flight|boarding)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> {
                    remType = ReminderType.FLIGHT
                    val route = Regex("\\b([A-Z]{3})\\s*(?:to|->|-)\\s*([A-Z]{3})\\b").find(body)
                    remTitle = if (route != null) "Flight ${route.groupValues[1]} → ${route.groupValues[2]}" else "$displayName Flight"
                    remRef = Regex("\\bPNR[:\\s#-]*([A-Z0-9]{5,10})\\b", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.let { "PNR $it" }
                    remDueDate = Regex("(\\d{1,2}\\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec))", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1) ?: "Upcoming"
                }
                Regex("\\b(train|irctc|coach|berth)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
                    Regex("\\b(pnr|confirmed|coach)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> {
                    remType = ReminderType.TRAIN
                    remTitle = "$displayName Train Journey"
                    remRef = Regex("\\bPNR[:\\s#-]*(\\d{8,12}|[A-Z0-9]{6,10})\\b", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.let { "PNR $it" }
                    remDueDate = Regex("(\\d{1,2}[-\\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec))", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1) ?: "Upcoming"
                }
                Regex("\\b(bill|statement|electricity|broadband|postpaid|credit\\s+card)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
                    Regex("\\b(due|pay\\s+by|last\\s+date|due\\s+date)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> {
                    remType = ReminderType.BILL
                    remTitle = "$displayName Bill Due"
                    remAmount = amountRegex.find(body)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
                    remDueDate = Regex("(?:due(?:\\s+date|\\s+by)?|pay\\s+by)[:\\s]*(\\d{1,2}[-\\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)(?:[-\\s]\\d{2,4})?)", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1) ?: "Due soon"
                }
                Regex("\\b(out\\s+for\\s+delivery|arriving\\s+today|dispatched|shipped)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> {
                    remType = ReminderType.DELIVERY
                    remTitle = "$displayName Delivery"
                    remRef = Regex("(?:Order|AWB|Tracking)[:\\s#-]*([A-Z0-9-]{5,18})", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.let { "#$it" }
                    remDueDate = if (body.contains("today", true)) "Today" else "In transit"
                }
            }
        }

        // 4. Offer extraction
        val isSpam = !isOutgoing && spamPatterns.any { it.containsMatchIn(body) }
        var offerBrand: String? = null
        var offerCode: String? = null
        var offerDiscount: String? = null
        var offerExpires: String? = null

        if (!isOutgoing && !isSpam && Regex("\\b(flat\\s+\\d+%?|up\\s+to\\s+\\d+%?\\s+off|use\\s+code|coupon|cashback|discount)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)) {
            offerBrand = displayName
            offerCode = Regex("(?:use\\s+code|code|coupon|promo)[:\\s-]*([A-Z0-9]{4,14})\\b", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.uppercase()
            offerDiscount = Regex("(flat\\s+(?:₹|Rs\\.?|\\$)?\\s?\\d+(?:%|\\s*off)?|up\\s+to\\s+\\d+%\\s+off|\\d+%\\s+(?:off|cashback))", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.uppercase() ?: "Special Offer"
            offerExpires = Regex("(?:valid\\s+(?:till|until)|before|ends?)[:\\s]*(\\d{1,2}\\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)|today|tonight)", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.let { "Valid $it" } ?: "Limited time"
        }

        // 5. Base Category Determination
        val looksLikeShortcode = !phoneNumberRegex.matches(address.trim())
        var category = when {
            isSpam -> SmsCategory.SPAM
            txnAmount != null || otp != null || remType != null -> SmsCategory.TRANSACTIONS
            offerBrand != null || Regex("\\b(sale|offer|discount|unsubscribe|shop\\s+now|promo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> SmsCategory.PROMOTIONS
            looksLikeShortcode && !isOutgoing -> SmsCategory.PROMOTIONS
            else -> SmsCategory.PERSONAL
        }

        var autoStar = false
        for (rule in customRules) {
            if (!rule.enabled || rule.keyword.isBlank()) continue
            val hitSender = address.contains(rule.keyword, true) || displayName.contains(rule.keyword, true)
            val hitBody = body.contains(rule.keyword, true)
            val matched = when (rule.matchField) {
                "sender" -> hitSender
                "body" -> hitBody
                else -> hitSender || hitBody
            }
            if (matched) {
                category = rule.targetCategory
                if (rule.autoStar) autoStar = true
                break
            }
        }

        val entity = ParsedSmsMetaEntity(
            smsId = smsId,
            normalizedAddress = normalized,
            detectedCategory = category,
            starred = autoStar,
            otpCode = otp?.code,
            otpExpiresAt = otp?.expiresAt,
            txnType = txnType,
            txnAmount = txnAmount,
            txnCurrency = txnCurrency,
            txnBankName = txnBank,
            txnAccountMask = txnMask,
            txnMerchant = txnMerchant,
            txnBalance = txnBalance,
            txnCategory = txnCategory,
            txnMethod = txnMethod,
            reminderType = remType,
            reminderTitle = remTitle,
            reminderDueDate = remDueDate,
            reminderAmount = remAmount,
            reminderRefCode = remRef,
            offerBrand = offerBrand,
            offerCode = offerCode,
            offerDiscount = offerDiscount,
            offerExpires = offerExpires
        )

        return AnalyzedSmsResult(
            smsId = smsId,
            normalizedAddress = normalized,
            senderName = displayName,
            category = category,
            otp = otp,
            metaEntity = entity
        )
    }

    private fun detectCurrency(body: String): String = when {
        Regex("₹|\\bRs\\.?|\\bINR\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> "₹"
        Regex("\\$|\\bUSD\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> "$"
        Regex("€|\\bEUR\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> "€"
        Regex("£|\\bGBP\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> "£"
        else -> "₹"
    }

    private fun classifyExpenseCategory(body: String, merchant: String, isCredit: Boolean): String {
        if (isCredit) return "Salary & Credits"
        val text = "$merchant $body".lowercase()
        return when {
            Regex("swiggy|zomato|starbucks|coffee|cafe|restaurant|dining|pizza").containsMatchIn(text) -> "Food & Dining"
            Regex("amazon|flipkart|myntra|nykaa|apple|target|walmart|store").containsMatchIn(text) -> "Shopping"
            Regex("indigo|irctc|uber|ola|fuel|petrol|flight|metro|fastag").containsMatchIn(text) -> "Travel & Fuel"
            Regex("airtel|jio|electricity|broadband|fiber|bill|postpaid|utility").containsMatchIn(text) -> "Bills & Utilities"
            Regex("netflix|spotify|youtube|prime|subscription").containsMatchIn(text) -> "Subscriptions"
            Regex("upi|vpa|neft|imps|transfer").containsMatchIn(text) -> "Transfers & UPI"
            else -> "Other"
        }
    }
}
