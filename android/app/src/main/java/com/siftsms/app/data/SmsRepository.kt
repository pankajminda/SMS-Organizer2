package com.siftsms.app.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.siftsms.app.engine.AnalyzedSmsResult
import com.siftsms.app.engine.SmsIntelligenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Bridges Android's native Telephony.Sms ContentProvider with Room overlay tables
 * (categories, pins, stars, finance/reminder/offer cache, custom rules, and scheduled SMS).
 */
class SmsRepository(
    private val context: Context,
    private val db: SiftDatabase
) {
    private val contactCache = mutableMapOf<String, String>()

    fun observeThreadMeta(): Flow<List<ThreadMetaEntity>> = db.threadMetaDao().observeAll()
    fun observeRules(): Flow<List<CustomRuleEntity>> = db.customRuleDao().observeRules()
    fun observeScheduledSms(): Flow<List<ScheduledSmsEntity>> = db.scheduledSmsDao().observeAll()

    suspend fun getEnabledRules(): List<CustomRuleEntity> = db.customRuleDao().getEnabledRules()

    suspend fun getThreadMeta(address: String): ThreadMetaEntity? {
        val norm = SmsIntelligenceEngine.normalizeAddress(address)
        return db.threadMetaDao().getByAddress(norm)
    }

    suspend fun saveParsedMetadata(result: AnalyzedSmsResult) {
        db.parsedSmsMetaDao().upsert(result.metaEntity)
        val existing = db.threadMetaDao().getByAddress(result.normalizedAddress)
        if (existing == null) {
            db.threadMetaDao().upsert(
                ThreadMetaEntity(
                    normalizedAddress = result.normalizedAddress,
                    rawAddress = result.normalizedAddress,
                    displayName = result.senderName
                )
            )
        }
    }

    fun resolveContactName(phoneNumber: String): String? {
        contactCache[phoneNumber]?.let { return it }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null

        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        return try {
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.also { contactCache[phoneNumber] = it }
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads all SMS messages directly from Android's Telephony.Sms ContentProvider
     * and enriches any unparsed messages using the on-device SmsIntelligenceEngine.
     */
    suspend fun syncAndLoadAllSms(): List<SmsRecord> = withContext(Dispatchers.IO) {
        val hasReadSms = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasReadSms) return@withContext emptyList()

        val cachedMap = db.parsedSmsMetaDao().getAll().associateBy { it.smsId }
        val rules = db.customRuleDao().getEnabledRules()
        val newlyParsed = mutableListOf<ParsedSmsMetaEntity>()
        val results = mutableListOf<SmsRecord>()

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
            Telephony.Sms.SUBSCRIPTION_ID
        )

        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
            val threadIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
            val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
            val readIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.READ)
            val subIdx = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val threadId = cursor.getLong(threadIdx)
                val address = cursor.getString(addrIdx) ?: "Unknown"
                val body = cursor.getString(bodyIdx).orEmpty()
                val date = cursor.getLong(dateIdx)
                val type = cursor.getInt(typeIdx)
                val isOutgoing = type == Telephony.Sms.MESSAGE_TYPE_SENT ||
                    type == Telephony.Sms.MESSAGE_TYPE_OUTBOX ||
                    type == Telephony.Sms.MESSAGE_TYPE_QUEUED
                val read = cursor.getInt(readIdx) == 1
                val subId = if (subIdx >= 0) cursor.getInt(subIdx) else -1

                val contactName = resolveContactName(address)
                val normalized = SmsIntelligenceEngine.normalizeAddress(address)
                val displayName = SmsIntelligenceEngine.inferDisplayName(address, contactName)

                val meta = cachedMap[id] ?: SmsIntelligenceEngine.analyze(
                    smsId = id,
                    address = address,
                    senderName = contactName,
                    body = body,
                    timestamp = date,
                    customRules = rules,
                    isOutgoing = isOutgoing
                ).metaEntity.also { newlyParsed.add(it) }

                results.add(
                    SmsRecord(
                        id = id,
                        threadId = threadId,
                        address = address,
                        normalizedAddress = normalized,
                        senderName = displayName,
                        body = body,
                        timestamp = date,
                        isOutgoing = isOutgoing,
                        read = read,
                        subscriptionId = subId,
                        meta = meta
                    )
                )
            }
        }

        if (newlyParsed.isNotEmpty()) {
            db.parsedSmsMetaDao().upsertAll(newlyParsed)
        }
        results
    }

    suspend fun markThreadRead(address: String) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
        }
        context.contentResolver.update(
            Telephony.Sms.Inbox.CONTENT_URI,
            values,
            "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.READ} = 0",
            arrayOf(address)
        )
    }

    suspend fun deleteSmsByIds(ids: List<Long>): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        for (id in ids) {
            val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id)
            deleted += context.contentResolver.delete(uri, null, null)
        }
        if (ids.isNotEmpty()) {
            db.parsedSmsMetaDao().deleteByIds(ids)
        }
        deleted
    }

    suspend fun setMessageStarred(smsId: Long, starred: Boolean) {
        db.parsedSmsMetaDao().setStarred(smsId, starred)
    }

    suspend fun setReminderCompleted(smsId: Long, completed: Boolean) {
        db.parsedSmsMetaDao().setReminderCompleted(smsId, completed)
    }

    suspend fun dismissOffer(smsId: Long) {
        db.parsedSmsMetaDao().dismissOffer(smsId)
    }

    suspend fun upsertThreadMeta(meta: ThreadMetaEntity) {
        db.threadMetaDao().upsert(meta)
    }

    suspend fun addRule(rule: CustomRuleEntity) {
        db.customRuleDao().insert(rule)
    }

    suspend fun toggleRule(id: Long, enabled: Boolean) {
        db.customRuleDao().setEnabled(id, enabled)
    }

    suspend fun deleteRule(id: Long) {
        db.customRuleDao().delete(id)
    }

    suspend fun insertScheduledSms(item: ScheduledSmsEntity): Long =
        db.scheduledSmsDao().insert(item)

    suspend fun getScheduledSms(id: Long): ScheduledSmsEntity? =
        db.scheduledSmsDao().getById(id)

    suspend fun deleteScheduledSms(id: Long) =
        db.scheduledSmsDao().delete(id)
}
