package com.siftsms.app.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.siftsms.app.SiftSmsApplication
import com.siftsms.app.backup.SmsBackupManager
import com.siftsms.app.data.CleanupConfig
import com.siftsms.app.data.CustomRuleEntity
import com.siftsms.app.data.ScheduledSmsEntity
import com.siftsms.app.data.SmsCategory
import com.siftsms.app.data.SmsRecord
import com.siftsms.app.data.SmsThreadSummary
import com.siftsms.app.data.ThreadMetaEntity
import com.siftsms.app.telephony.ActiveSimInfo
import com.siftsms.app.telephony.DefaultSmsRoleHelper
import com.siftsms.app.telephony.SmsSenderManager
import com.siftsms.app.workers.ScheduledSmsWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.TimeUnit

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SiftSmsApplication
    private val repo = app.repository
    private val prefs = app.cleanupPreferences

    private val _isDefaultSms = MutableStateFlow(DefaultSmsRoleHelper.isDefaultSmsApp(application))
    val isDefaultSms: StateFlow<Boolean> = _isDefaultSms

    private val _messages = MutableStateFlow<List<SmsRecord>>(emptyList())
    val messages: StateFlow<List<SmsRecord>> = _messages

    private val _activeSims = MutableStateFlow<List<ActiveSimInfo>>(emptyList())
    val activeSims: StateFlow<List<ActiveSimInfo>> = _activeSims

    val cleanupConfig: StateFlow<CleanupConfig> = prefs.configFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        CleanupConfig()
    )

    val rules: StateFlow<List<CustomRuleEntity>> = repo.observeRules().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val scheduledMessages: StateFlow<List<ScheduledSmsEntity>> = repo.observeScheduledSms().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val threads: StateFlow<List<SmsThreadSummary>> = combine(
        _messages,
        repo.observeThreadMeta()
    ) { allMessages, metaList ->
        val metaMap = metaList.associateBy { it.normalizedAddress }
        allMessages
            .groupBy { it.normalizedAddress }
            .map { (normAddr, list) ->
                val sorted = list.sortedBy { it.timestamp }
                val latest = sorted.last()
                val meta = metaMap[normAddr]
                val lastIncoming = sorted.lastOrNull { !it.isOutgoing }
                val effectiveCategory = when {
                    meta?.blocked == true -> SmsCategory.SPAM
                    meta?.categoryOverride != null -> meta.categoryOverride
                    lastIncoming != null -> lastIncoming.meta.detectedCategory
                    else -> SmsCategory.PERSONAL
                }
                SmsThreadSummary(
                    normalizedAddress = normAddr,
                    rawAddress = latest.address,
                    displayName = meta?.displayName?.ifBlank { latest.senderName } ?: latest.senderName,
                    category = effectiveCategory,
                    lastMessage = latest,
                    unreadCount = sorted.count { !it.isOutgoing && !it.read },
                    hasStarred = sorted.any { it.meta.starred },
                    pinned = meta?.pinned == true,
                    archived = meta?.archived == true,
                    muted = meta?.muted == true,
                    blocked = meta?.blocked == true,
                    latestOtpCode = sorted.lastOrNull { it.meta.otpCode != null }?.meta?.otpCode
                )
            }
            .sortedWith(
                compareByDescending<SmsThreadSummary> { it.pinned }
                    .thenByDescending { it.lastMessage.timestamp }
            )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun refreshState() {
        _isDefaultSms.value = DefaultSmsRoleHelper.isDefaultSmsApp(app)
        _activeSims.value = SmsSenderManager.getActiveSims(app)
        viewModelScope.launch {
            _messages.value = repo.syncAndLoadAllSms()
        }
    }

    fun markThreadRead(address: String) {
        viewModelScope.launch {
            repo.markThreadRead(address)
            refreshState()
        }
    }

    fun sendSms(address: String, body: String, subscriptionId: Int = -1) {
        viewModelScope.launch {
            SmsSenderManager.sendSms(app, address, body, subscriptionId)
            refreshState()
        }
    }

    fun scheduleSms(address: String, body: String, subscriptionId: Int, delayMinutes: Long) {
        viewModelScope.launch {
            val delayMs = TimeUnit.MINUTES.toMillis(delayMinutes.coerceAtLeast(1))
            val scheduledAt = System.currentTimeMillis() + delayMs
            val id = repo.insertScheduledSms(
                ScheduledSmsEntity(
                    address = address,
                    body = body,
                    subscriptionId = subscriptionId,
                    scheduledAtMillis = scheduledAt
                )
            )
            val workId = ScheduledSmsWorker.enqueue(app, id, delayMs)
            repo.insertScheduledSms(
                ScheduledSmsEntity(
                    id = id,
                    address = address,
                    body = body,
                    subscriptionId = subscriptionId,
                    scheduledAtMillis = scheduledAt,
                    workId = workId
                )
            )
            Toast.makeText(app, "Scheduled SMS for $delayMinutes min from now", Toast.LENGTH_SHORT).show()
        }
    }

    fun cancelScheduledSms(item: ScheduledSmsEntity) {
        viewModelScope.launch {
            if (item.workId.isNotBlank()) {
                runCatching { WorkManager.getInstance(app).cancelWorkById(UUID.fromString(item.workId)) }
            }
            repo.deleteScheduledSms(item.id)
        }
    }

    fun copyToClipboard(text: String, label: String) {
        val clipboard = app.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(app, "Copied $label", Toast.LENGTH_SHORT).show()
    }

    fun toggleStar(smsId: Long, currentlyStarred: Boolean) {
        viewModelScope.launch {
            repo.setMessageStarred(smsId, !currentlyStarred)
            refreshState()
        }
    }

    fun toggleReminderComplete(smsId: Long, currentlyCompleted: Boolean) {
        viewModelScope.launch {
            repo.setReminderCompleted(smsId, !currentlyCompleted)
            refreshState()
        }
    }

    fun dismissOffer(smsId: Long) {
        viewModelScope.launch {
            repo.dismissOffer(smsId)
            refreshState()
        }
    }

    fun updateThreadMeta(
        thread: SmsThreadSummary,
        pinned: Boolean = thread.pinned,
        archived: Boolean = thread.archived,
        muted: Boolean = thread.muted,
        blocked: Boolean = thread.blocked,
        categoryOverride: SmsCategory? = thread.category
    ) {
        viewModelScope.launch {
            repo.upsertThreadMeta(
                ThreadMetaEntity(
                    normalizedAddress = thread.normalizedAddress,
                    rawAddress = thread.rawAddress,
                    displayName = thread.displayName,
                    categoryOverride = categoryOverride,
                    pinned = pinned,
                    archived = archived,
                    muted = muted,
                    blocked = blocked
                )
            )
        }
    }

    fun updateCleanupConfig(otpDays: Int, promoDays: Int, spamDays: Int) {
        viewModelScope.launch {
            prefs.updateConfig(otpDays, promoDays, spamDays)
        }
    }

    fun runCleanupNow() {
        viewModelScope.launch {
            if (!DefaultSmsRoleHelper.isDefaultSmsApp(app)) {
                Toast.makeText(app, "Set SMS Organizer2 as Default SMS App to delete SMS", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val cfg = cleanupConfig.value
            val now = System.currentTimeMillis()
            val dayMs = TimeUnit.DAYS.toMillis(1)
            val targets = _messages.value.filter { msg ->
                if (msg.meta.starred) return@filter false
                val age = now - msg.timestamp
                (cfg.otpRetentionDays > 0 && msg.meta.otpCode != null && age > cfg.otpRetentionDays * dayMs) ||
                    (cfg.promoRetentionDays > 0 && msg.meta.detectedCategory == SmsCategory.PROMOTIONS && age > cfg.promoRetentionDays * dayMs) ||
                    (cfg.spamRetentionDays > 0 && msg.meta.detectedCategory == SmsCategory.SPAM && age > cfg.spamRetentionDays * dayMs)
            }.map { it.id }

            val deleted = repo.deleteSmsByIds(targets)
            refreshState()
            Toast.makeText(app, "Cleaned up $deleted messages", Toast.LENGTH_SHORT).show()
        }
    }

    fun addCustomRule(keyword: String, category: SmsCategory, autoStar: Boolean) {
        if (keyword.isBlank()) return
        viewModelScope.launch {
            repo.addRule(
                CustomRuleEntity(
                    name = "Route \"$keyword\" to ${category.name.lowercase()}",
                    matchField = "both",
                    keyword = keyword.trim(),
                    targetCategory = category,
                    autoStar = autoStar,
                    enabled = true
                )
            )
        }
    }

    fun deleteCustomRule(id: Long) {
        viewModelScope.launch { repo.deleteRule(id) }
    }

    fun exportBackupXml(uri: Uri) {
        viewModelScope.launch {
            val count = SmsBackupManager.exportToXml(app, uri, _messages.value)
            Toast.makeText(app, "Exported $count messages to XML", Toast.LENGTH_SHORT).show()
        }
    }

    fun importBackupXml(uri: Uri) {
        viewModelScope.launch {
            val count = SmsBackupManager.importFromXml(app, uri)
            refreshState()
            Toast.makeText(app, "Restored $count messages", Toast.LENGTH_SHORT).show()
        }
    }
}
