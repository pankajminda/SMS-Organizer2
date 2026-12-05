package com.opensmsorganizer.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class SmsCategory {
    PERSONAL,
    TRANSACTIONS,
    PROMOTIONS,
    SPAM
}

enum class ReminderType {
    BILL,
    FLIGHT,
    TRAIN,
    DELIVERY,
    APPOINTMENT
}

enum class SmsDeliveryStatus {
    NONE,
    SENDING,
    SENT,
    DELIVERED,
    FAILED
}

@Entity(tableName = "thread_meta")
data class ThreadMetaEntity(
    @PrimaryKey val normalizedAddress: String,
    val rawAddress: String,
    val displayName: String,
    val categoryOverride: SmsCategory? = null,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val muted: Boolean = false,
    val blocked: Boolean = false,
    val draftText: String = "",
    val preferredSimId: Int = -1
)

@Entity(tableName = "custom_rules")
data class CustomRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val matchField: String, // "sender" | "body" | "both"
    val keyword: String,
    val targetCategory: SmsCategory,
    val autoStar: Boolean = false,
    val enabled: Boolean = true
)

@Entity(tableName = "parsed_sms_meta")
data class ParsedSmsMetaEntity(
    @PrimaryKey val smsId: Long,
    val normalizedAddress: String,
    val detectedCategory: SmsCategory,
    val starred: Boolean = false,
    val otpCode: String? = null,
    val otpExpiresAt: Long? = null,
    // Transaction columns
    val txnType: String? = null, // "DEBIT" | "CREDIT"
    val txnAmount: Double? = null,
    val txnCurrency: String? = null,
    val txnBankName: String? = null,
    val txnAccountMask: String? = null,
    val txnMerchant: String? = null,
    val txnBalance: Double? = null,
    val txnCategory: String? = null,
    val txnMethod: String? = null,
    // Reminder columns
    val reminderType: ReminderType? = null,
    val reminderTitle: String? = null,
    val reminderDueDate: String? = null,
    val reminderAmount: Double? = null,
    val reminderRefCode: String? = null,
    val reminderCompleted: Boolean = false,
    // Offer columns
    val offerBrand: String? = null,
    val offerCode: String? = null,
    val offerDiscount: String? = null,
    val offerExpires: String? = null,
    val offerDismissed: Boolean = false
)

@Entity(tableName = "scheduled_sms")
data class ScheduledSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val address: String,
    val body: String,
    val subscriptionId: Int = -1,
    val scheduledAtMillis: Long,
    val workId: String = ""
)

data class SmsRecord(
    val id: Long,
    val threadId: Long,
    val address: String,
    val normalizedAddress: String,
    val senderName: String,
    val body: String,
    val timestamp: Long,
    val isOutgoing: Boolean,
    val read: Boolean,
    val subscriptionId: Int,
    val meta: ParsedSmsMetaEntity,
    val deliveryStatus: SmsDeliveryStatus = SmsDeliveryStatus.NONE
)

data class SmsThreadSummary(
    val normalizedAddress: String,
    val rawAddress: String,
    val displayName: String,
    val category: SmsCategory,
    val lastMessage: SmsRecord,
    val unreadCount: Int,
    val hasStarred: Boolean,
    val pinned: Boolean,
    val archived: Boolean,
    val muted: Boolean,
    val blocked: Boolean,
    val latestOtpCode: String?,
    val photoUri: String? = null,
    val draftText: String = "",
    val preferredSimId: Int = -1
)
