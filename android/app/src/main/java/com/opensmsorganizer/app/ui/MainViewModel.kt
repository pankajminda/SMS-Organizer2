package com.opensmsorganizer.app.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.opensmsorganizer.app.SiftSmsApplication
import com.opensmsorganizer.app.backup.SmsBackupManager
import com.opensmsorganizer.app.data.BatterySaverPolicy
import com.opensmsorganizer.app.data.BatteryStatus
import com.opensmsorganizer.app.data.CleanupConfig
import com.opensmsorganizer.app.data.ContactEntry
import com.opensmsorganizer.app.data.CustomRuleEntity
import com.opensmsorganizer.app.data.ScheduledSmsEntity
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import com.opensmsorganizer.app.data.SmsThreadSummary
import com.opensmsorganizer.app.data.ThreadMetaEntity
import com.opensmsorganizer.app.telephony.ActiveSimInfo
import com.opensmsorganizer.app.telephony.DefaultSmsRoleHelper
import com.opensmsorganizer.app.telephony.SmsSenderManager
import com.opensmsorganizer.app.workers.AutoBackupWorker
import com.opensmsorganizer.app.workers.AutoCleanupWorker
import com.opensmsorganizer.app.workers.MlClassificationWorker
import com.opensmsorganizer.app.workers.ProactiveReminderWorker
import com.opensmsorganizer.app.workers.ScheduledSmsWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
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

    private val _hasReadSmsPermission = MutableStateFlow(repo.hasReadSmsPermission())
    val hasReadSmsPermission: StateFlow<Boolean> = _hasReadSmsPermission

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError

    private val _messages = MutableStateFlow<List<SmsRecord>>(emptyList())
    val messages: StateFlow<List<SmsRecord>> = _messages

    private val _activeSims = MutableStateFlow<List<ActiveSimInfo>>(emptyList())
    val activeSims: StateFlow<List<ActiveSimInfo>> = _activeSims

    private val _contacts = MutableStateFlow<List<ContactEntry>>(emptyList())
    val contacts: StateFlow<List<ContactEntry>> = _contacts

    private val _batteryStatus = MutableStateFlow(BatterySaverPolicy.readBatteryStatus(application))
    val batteryStatus: StateFlow<BatteryStatus> = _batteryStatus

    private var refreshJob: Job? = null
    private var observerDebounceJob: Job? = null
    private var lastSyncedAtMillis: Long = 0L
    private var suppressObserverUntilMillis: Long = 0L
    private var lastAppliedLowPowerSchedule: Boolean? = null

    private fun isBatteryThrottlingActive(): Boolean {
        return cleanupConfig.value.batterySaverMode && _batteryStatus.value.isLowBattery
    }

    private val smsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            // Skip redundant full reload immediately after our own optimistic write (mark read/delete)
            if (System.currentTimeMillis() < suppressObserverUntilMillis) return
            observerDebounceJob?.cancel()
            val debounceMs = if (isBatteryThrottlingActive()) {
                BatterySaverPolicy.LOW_BATTERY_OBSERVER_DEBOUNCE_MS
            } else {
                BatterySaverPolicy.NORMAL_OBSERVER_DEBOUNCE_MS
            }
            observerDebounceJob = viewModelScope.launch {
                delay(debounceMs)
                refreshState()
            }
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            val updated = BatterySaverPolicy.parseBatteryIntent(intent)
            _batteryStatus.value = updated
            val shouldThrottle = cleanupConfig.value.batterySaverMode && updated.isLowBattery
            if (lastAppliedLowPowerSchedule != shouldThrottle) {
                lastAppliedLowPowerSchedule = shouldThrottle
                viewModelScope.launch(Dispatchers.IO) {
                    BatterySaverPolicy.syncBackgroundSchedules(app, cleanupConfig.value.batterySaverMode)
                }
            }
        }
    }

    init {
        try {
            app.contentResolver.registerContentObserver(
                Telephony.Sms.CONTENT_URI,
                true,
                smsObserver
            )
        } catch (_: Exception) {
            // Safe ignore if provider unavailable
        }
        runCatching {
            app.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { app.contentResolver.unregisterContentObserver(smsObserver) }
        runCatching { app.unregisterReceiver(batteryReceiver) }
    }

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
                    else -> latest.meta.detectedCategory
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
                    latestOtpCode = latest.meta.otpCode,
                    photoUri = repo.resolveContactPhotoUri(latest.address),
                    draftText = meta?.draftText.orEmpty(),
                    preferredSimId = meta?.preferredSimId ?: -1
                )
            }
            .sortedWith(
                compareByDescending<SmsThreadSummary> { it.pinned }
                    .thenByDescending { it.lastMessage.timestamp }
            )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Called from MainActivity.onResume(): avoids redundant 3,000-SMS reloads when returning
     * from another app if data is already loaded and permissions have not changed.
     */
    fun refreshIfNeeded() {
        val nowDefault = DefaultSmsRoleHelper.isDefaultSmsApp(app)
        val nowHasRead = repo.hasReadSmsPermission()
        val roleChanged = nowDefault != _isDefaultSms.value || nowHasRead != _hasReadSmsPermission.value
        val staleThresholdMs = if (isBatteryThrottlingActive()) {
            BatterySaverPolicy.LOW_BATTERY_STALE_SYNC_MS
        } else {
            BatterySaverPolicy.NORMAL_STALE_SYNC_MS
        }
        val stale = (System.currentTimeMillis() - lastSyncedAtMillis) > staleThresholdMs

        _isDefaultSms.value = nowDefault
        _hasReadSmsPermission.value = nowHasRead
        if (_activeSims.value.isEmpty()) {
            _activeSims.value = SmsSenderManager.getActiveSims(app)
        }

        if (_messages.value.isEmpty() || roleChanged || stale) {
            refreshState()
        }
    }

    fun refreshState() {
        _isDefaultSms.value = DefaultSmsRoleHelper.isDefaultSmsApp(app)
        _hasReadSmsPermission.value = repo.hasReadSmsPermission()
        if (_activeSims.value.isEmpty()) {
            _activeSims.value = SmsSenderManager.getActiveSims(app)
        }

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _isLoading.value = true
            _syncError.value = null
            repo.syncAndLoadAllSmsProgressive { progress ->
                _hasReadSmsPermission.value = progress.hasReadPermission
                _messages.value = progress.messages
                _syncError.value = progress.error
                if (progress.isComplete) {
                    lastSyncedAtMillis = System.currentTimeMillis()
                    _isLoading.value = false
                }
            }
            if (_contacts.value.isEmpty()) {
                _contacts.value = repo.getContacts()
            }
            purgeExpiredOtpsIfEnabled(showFeedback = false)
            _isLoading.value = false
        }
    }

    /**
     * Triggered by pull-to-refresh on Messages and Finance tabs:
     * re-reads incoming SMS from Android's Telephony provider, runs on-device ML & rule
     * re-categorization across messages, and refreshes UI state.
     */
    fun pullToRefreshAndRecategorize() {
        if (_isRefreshing.value) return
        _isDefaultSms.value = DefaultSmsRoleHelper.isDefaultSmsApp(app)
        _hasReadSmsPermission.value = repo.hasReadSmsPermission()
        if (_activeSims.value.isEmpty()) {
            _activeSims.value = SmsSenderManager.getActiveSims(app)
        }

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _isRefreshing.value = true
            _syncError.value = null
            try {
                val updatedCount = runCatching {
                    repo.runBackgroundMlTrainingAndClassification(skipNonUrgent = false)
                }.getOrDefault(0)

                repo.syncAndLoadAllSmsProgressive { progress ->
                    _hasReadSmsPermission.value = progress.hasReadPermission
                    _messages.value = progress.messages
                    _syncError.value = progress.error
                    if (progress.isComplete) {
                        lastSyncedAtMillis = System.currentTimeMillis()
                    }
                }
                if (_contacts.value.isEmpty()) {
                    _contacts.value = repo.getContacts()
                }
                purgeExpiredOtpsIfEnabled(showFeedback = false)

                if (updatedCount > 0) {
                    Toast.makeText(
                        app,
                        "Re-categorized $updatedCount message(s)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                _isRefreshing.value = false
                _isLoading.value = false
            }
        }
    }

    fun markThreadRead(address: String) {
        val norm = com.opensmsorganizer.app.engine.SmsIntelligenceEngine.normalizeAddress(address)
        val hasUnread = _messages.value.any { it.normalizedAddress == norm && !it.isOutgoing && !it.read }
        if (!hasUnread) return

        // Instant optimistic UI update (0ms latency)
        _messages.value = _messages.value.map { msg ->
            if (msg.normalizedAddress == norm && !msg.isOutgoing && !msg.read) {
                msg.copy(read = true)
            } else msg
        }
        suppressObserverUntilMillis = System.currentTimeMillis() + 600L
        viewModelScope.launch {
            repo.markThreadRead(address)
        }
    }

    fun markThreadUnread(address: String) {
        val norm = com.opensmsorganizer.app.engine.SmsIntelligenceEngine.normalizeAddress(address)
        val latestIncomingId = _messages.value
            .filter { it.normalizedAddress == norm && !it.isOutgoing }
            .maxByOrNull { it.timestamp }
            ?.id ?: return

        // Instant optimistic UI update
        _messages.value = _messages.value.map { msg ->
            if (msg.id == latestIncomingId) msg.copy(read = false) else msg
        }
        suppressObserverUntilMillis = System.currentTimeMillis() + 600L
        viewModelScope.launch {
            repo.markThreadUnread(address)
        }
    }

    fun toggleThreadRead(thread: SmsThreadSummary) {
        if (thread.unreadCount > 0) {
            markThreadRead(thread.rawAddress)
        } else {
            markThreadUnread(thread.rawAddress)
        }
    }

    fun deleteMessage(smsId: Long) {
        viewModelScope.launch {
            if (!DefaultSmsRoleHelper.isDefaultSmsApp(app)) {
                Toast.makeText(app, "Set OpenSMS Organizer as Default SMS App to delete SMS", Toast.LENGTH_SHORT).show()
                return@launch
            }
            _messages.value = _messages.value.filterNot { it.id == smsId }
            suppressObserverUntilMillis = System.currentTimeMillis() + 600L
            val deleted = repo.deleteSmsByIds(listOf(smsId))
            if (deleted > 0) {
                Toast.makeText(app, "Message deleted", Toast.LENGTH_SHORT).show()
            } else {
                refreshState()
            }
        }
    }

    fun deleteThreads(targetThreads: List<SmsThreadSummary>) {
        if (targetThreads.isEmpty()) return
        viewModelScope.launch {
            if (!DefaultSmsRoleHelper.isDefaultSmsApp(app)) {
                Toast.makeText(app, "Set OpenSMS Organizer as Default SMS App to delete SMS", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val normSet = targetThreads.map { it.normalizedAddress }.toSet()
            val ids = _messages.value.filter { it.normalizedAddress in normSet }.map { it.id }
            // Instant optimistic removal from UI
            _messages.value = _messages.value.filterNot { it.normalizedAddress in normSet }
            suppressObserverUntilMillis = System.currentTimeMillis() + 800L
            val deleted = repo.deleteSmsByIds(ids)
            Toast.makeText(app, "Deleted $deleted message(s)", Toast.LENGTH_SHORT).show()
        }
    }

    fun batchMarkRead(targetThreads: List<SmsThreadSummary>) {
        if (targetThreads.isEmpty()) return
        val normSet = targetThreads.map { it.normalizedAddress }.toSet()
        _messages.value = _messages.value.map { msg ->
            if (msg.normalizedAddress in normSet && !msg.isOutgoing && !msg.read) {
                msg.copy(read = true)
            } else msg
        }
        suppressObserverUntilMillis = System.currentTimeMillis() + 800L
        viewModelScope.launch {
            targetThreads.forEach { repo.markThreadRead(it.rawAddress) }
            Toast.makeText(app, "Marked ${targetThreads.size} conversation(s) read", Toast.LENGTH_SHORT).show()
        }
    }

    fun batchArchive(targetThreads: List<SmsThreadSummary>, archived: Boolean = true) {
        if (targetThreads.isEmpty()) return
        viewModelScope.launch {
            targetThreads.forEach { thread ->
                repo.upsertThreadMeta(
                    ThreadMetaEntity(
                        normalizedAddress = thread.normalizedAddress,
                        rawAddress = thread.rawAddress,
                        displayName = thread.displayName,
                        categoryOverride = thread.category,
                        pinned = thread.pinned,
                        archived = archived,
                        muted = thread.muted,
                        blocked = thread.blocked,
                        draftText = thread.draftText,
                        preferredSimId = thread.preferredSimId
                    )
                )
            }
            Toast.makeText(
                app,
                if (archived) "Archived ${targetThreads.size} conversation(s)" else "Unarchived ${targetThreads.size} conversation(s)",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun batchChangeCategory(targetThreads: List<SmsThreadSummary>, category: SmsCategory) {
        if (targetThreads.isEmpty()) return
        viewModelScope.launch {
            targetThreads.forEach { thread ->
                repo.upsertThreadMeta(
                    ThreadMetaEntity(
                        normalizedAddress = thread.normalizedAddress,
                        rawAddress = thread.rawAddress,
                        displayName = thread.displayName,
                        categoryOverride = category,
                        pinned = thread.pinned,
                        archived = thread.archived,
                        muted = thread.muted,
                        blocked = category == SmsCategory.SPAM,
                        draftText = thread.draftText,
                        preferredSimId = thread.preferredSimId
                    )
                )
                val sampleBodies = _messages.value
                    .filter { it.normalizedAddress == thread.normalizedAddress && !it.isOutgoing }
                    .map { it.body }
                repo.recordUserFeedback(thread.normalizedAddress, sampleBodies, category)
            }
            MlClassificationWorker.enqueueNow(app)
            Toast.makeText(
                app,
                "Moved ${targetThreads.size} conversation(s) to ${category.name.lowercase().replaceFirstChar { it.uppercase() }}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun saveThreadDraft(thread: SmsThreadSummary, draftText: String) {
        viewModelScope.launch {
            repo.saveThreadDraft(
                normalizedAddress = thread.normalizedAddress,
                rawAddress = thread.rawAddress,
                displayName = thread.displayName,
                draftText = draftText
            )
        }
    }

    fun saveThreadPreferredSim(thread: SmsThreadSummary, subscriptionId: Int) {
        viewModelScope.launch {
            repo.saveThreadPreferredSim(
                normalizedAddress = thread.normalizedAddress,
                rawAddress = thread.rawAddress,
                displayName = thread.displayName,
                preferredSimId = subscriptionId
            )
        }
    }

    fun sendSms(address: String, body: String, subscriptionId: Int = -1) {
        viewModelScope.launch {
            val norm = com.opensmsorganizer.app.engine.SmsIntelligenceEngine.normalizeAddress(address)
            SmsSenderManager.sendSms(app, address, body, subscriptionId)
            repo.saveThreadDraft(norm, address, address, "")
            if (subscriptionId != -1) {
                repo.saveThreadPreferredSim(norm, address, address, subscriptionId)
            }
            MlClassificationWorker.enqueueNow(app)
            refreshState()
        }
    }

    fun retryFailedSms(msg: SmsRecord) {
        viewModelScope.launch {
            if (DefaultSmsRoleHelper.isDefaultSmsApp(app)) {
                _messages.value = _messages.value.filterNot { it.id == msg.id }
                suppressObserverUntilMillis = System.currentTimeMillis() + 600L
                repo.deleteSmsByIds(listOf(msg.id))
            }
            SmsSenderManager.sendSms(app, msg.address, msg.body, msg.subscriptionId)
            Toast.makeText(app, "Retrying message…", Toast.LENGTH_SHORT).show()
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
            val norm = com.opensmsorganizer.app.engine.SmsIntelligenceEngine.normalizeAddress(address)
            repo.saveThreadDraft(norm, address, address, "")
            if (subscriptionId != -1) {
                repo.saveThreadPreferredSim(norm, address, address, subscriptionId)
            }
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
        val next = !currentlyStarred
        _messages.value = _messages.value.map { msg ->
            if (msg.id == smsId) msg.copy(meta = msg.meta.copy(starred = next)) else msg
        }
        viewModelScope.launch {
            repo.setMessageStarred(smsId, next)
        }
    }

    fun toggleReminderComplete(smsId: Long, currentlyCompleted: Boolean) {
        val next = !currentlyCompleted
        _messages.value = _messages.value.map { msg ->
            if (msg.id == smsId) msg.copy(meta = msg.meta.copy(reminderCompleted = next)) else msg
        }
        viewModelScope.launch {
            repo.setReminderCompleted(smsId, next)
        }
    }

    fun dismissOffer(smsId: Long) {
        _messages.value = _messages.value.map { msg ->
            if (msg.id == smsId) msg.copy(meta = msg.meta.copy(offerDismissed = true)) else msg
        }
        viewModelScope.launch {
            repo.dismissOffer(smsId)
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
            val effectiveCategory = if (blocked) SmsCategory.SPAM else categoryOverride
            repo.upsertThreadMeta(
                ThreadMetaEntity(
                    normalizedAddress = thread.normalizedAddress,
                    rawAddress = thread.rawAddress,
                    displayName = thread.displayName,
                    categoryOverride = effectiveCategory,
                    pinned = pinned,
                    archived = archived,
                    muted = muted,
                    blocked = blocked,
                    draftText = thread.draftText,
                    preferredSimId = thread.preferredSimId
                )
            )
            // Online ML feedback: train model immediately from user correction / block
            if (effectiveCategory != null && (blocked || effectiveCategory != thread.category)) {
                val sampleBodies = _messages.value
                    .filter { it.normalizedAddress == thread.normalizedAddress && !it.isOutgoing }
                    .map { it.body }
                repo.recordUserFeedback(
                    normalizedAddress = thread.normalizedAddress,
                    sampleBodies = sampleBodies,
                    targetCategory = effectiveCategory
                )
                MlClassificationWorker.enqueueNow(app)
            }
        }
    }

    fun retrainMlClassifierNow() {
        viewModelScope.launch {
            _isLoading.value = true
            runCatching {
                repo.runBackgroundMlTrainingAndClassification()
            }.onSuccess { updated ->
                refreshState()
                Toast.makeText(
                    app,
                    if (updated > 0) "ML updated $updated message categories" else "ML classification is up to date",
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                _isLoading.value = false
                Toast.makeText(app, "ML classification error: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun updateCleanupConfig(otpDays: Int, promoDays: Int, spamDays: Int) {
        viewModelScope.launch {
            prefs.updateConfig(otpDays, promoDays, spamDays)
        }
    }

    fun setAutoDeleteOtpAfter24h(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateAutoDeleteOtpAfter24h(enabled)
            if (enabled) {
                AutoCleanupWorker.scheduleDaily(app)
                if (!DefaultSmsRoleHelper.isDefaultSmsApp(app)) {
                    Toast.makeText(
                        app,
                        "Enabled · Set OpenSMS Organizer as Default SMS App for automatic cleanup",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    val deleted = purgeExpiredOtpsIfEnabled(showFeedback = false)
                    val msg = if (deleted > 0) {
                        "Auto-delete OTPs (24h) enabled · cleaned $deleted old OTP(s)"
                    } else {
                        "Auto-delete OTPs after 24 hours enabled"
                    }
                    Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(app, "Auto-delete OTPs after 24 hours turned off", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun setBatterySaverMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateBatterySaverMode(enabled)
            val status = BatterySaverPolicy.readBatteryStatus(app)
            _batteryStatus.value = status
            val throttling = enabled && status.isLowBattery
            lastAppliedLowPowerSchedule = throttling
            BatterySaverPolicy.syncBackgroundSchedules(app, enabled)
            val msg = when {
                enabled && status.isLowBattery ->
                    "Battery-saving mode active (${status.levelPercent}%) · Promotions & Spam sync reduced"
                enabled ->
                    "Battery-saving mode enabled (activates below 20%)"
                else ->
                    "Battery-saving mode turned off"
            }
            Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun setHideSensitiveOnLockScreen(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateHideSensitiveOnLockScreen(enabled)
            Toast.makeText(
                app,
                if (enabled) "OTP & bank alerts hidden on lock screen" else "Lock-screen privacy turned off",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun setProactiveReminderAlerts(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateProactiveReminderAlerts(enabled)
            ProactiveReminderWorker.schedule(app, enabled)
            Toast.makeText(
                app,
                if (enabled) "Proactive bill & travel alerts enabled" else "Proactive reminder alerts turned off",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private suspend fun purgeExpiredOtpsIfEnabled(showFeedback: Boolean): Int {
        val cfg = prefs.getConfig()
        if (!cfg.autoDeleteOtpAfter24h) return 0
        if (!DefaultSmsRoleHelper.isDefaultSmsApp(app)) return 0

        val now = System.currentTimeMillis()
        val otp24hMs = TimeUnit.HOURS.toMillis(24)
        val expiredOtpIds = _messages.value
            .filter { msg ->
                !msg.meta.starred &&
                    msg.meta.otpCode != null &&
                    (now - msg.timestamp) >= otp24hMs
            }
            .map { it.id }

        if (expiredOtpIds.isEmpty()) return 0

        val idSet = expiredOtpIds.toSet()
        _messages.value = _messages.value.filterNot { it.id in idSet }
        suppressObserverUntilMillis = System.currentTimeMillis() + 800L
        val deleted = repo.deleteSmsByIds(expiredOtpIds)
        if (showFeedback && deleted > 0) {
            Toast.makeText(app, "Auto-deleted $deleted expired OTP(s)", Toast.LENGTH_SHORT).show()
        }
        return deleted
    }

    fun runCleanupNow() {
        viewModelScope.launch {
            if (!DefaultSmsRoleHelper.isDefaultSmsApp(app)) {
                Toast.makeText(app, "Set OpenSMS Organizer as Default SMS App to delete SMS", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val cfg = cleanupConfig.value
            val now = System.currentTimeMillis()
            val dayMs = TimeUnit.DAYS.toMillis(1)
            val otpCutoffMs = when {
                cfg.autoDeleteOtpAfter24h -> TimeUnit.HOURS.toMillis(24)
                cfg.otpRetentionDays > 0 -> cfg.otpRetentionDays * dayMs
                else -> Long.MAX_VALUE
            }
            val targets = _messages.value.filter { msg ->
                if (msg.meta.starred) return@filter false
                val age = now - msg.timestamp
                (otpCutoffMs != Long.MAX_VALUE && msg.meta.otpCode != null && age >= otpCutoffMs) ||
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

    fun updateAutoBackupFrequency(frequency: String) {
        viewModelScope.launch {
            prefs.updateAutoBackupFrequency(frequency)
            AutoBackupWorker.schedule(app, frequency)
            val msg = if (frequency.equals("Off", ignoreCase = true)) {
                "Automatic backups turned off"
            } else {
                "Auto backup scheduled ($frequency)"
            }
            Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun prepareDriveBackup(onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            val current = _messages.value
            if (current.isEmpty()) {
                Toast.makeText(app, "No SMS messages loaded yet to back up", Toast.LENGTH_SHORT).show()
                return@launch
            }
            runCatching {
                SmsBackupManager.createDriveBackupUri(app, current)
            }.onSuccess { (uri, count) ->
                val sizeKb = estimateUriSizeKb(uri, current)
                prefs.recordBackupMetadata(System.currentTimeMillis(), sizeKb, count)
                Toast.makeText(app, "Prepared $count messages for Google Drive", Toast.LENGTH_SHORT).show()
                onReady(uri)
            }.onFailure { err ->
                Toast.makeText(app, "Backup failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun exportBackupXml(uri: Uri) {
        viewModelScope.launch {
            val current = _messages.value
            runCatching {
                SmsBackupManager.exportToXml(app, uri, current)
            }.onSuccess { count ->
                val sizeKb = estimateUriSizeKb(uri, current)
                prefs.recordBackupMetadata(System.currentTimeMillis(), sizeKb, count)
                Toast.makeText(app, "Exported $count messages to XML", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(app, "Export failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun estimateUriSizeKb(uri: Uri, messages: List<SmsRecord>): Long {
        val exactBytes = runCatching {
            app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        if (exactBytes > 0L) return (exactBytes / 1024L).coerceAtLeast(1L)
        val estimatedBytes = messages.sumOf { (it.body.length + 140).toLong() }
        return (estimatedBytes / 1024L).coerceAtLeast(1L)
    }

    fun importBackupXml(uri: Uri) {
        viewModelScope.launch {
            if (!DefaultSmsRoleHelper.isDefaultSmsApp(app)) {
                Toast.makeText(
                    app,
                    "Set OpenSMS Organizer as Default SMS App before restoring messages",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            runCatching {
                SmsBackupManager.importFromXml(app, uri)
            }.onSuccess { result ->
                refreshState()
                val msg = if (result.skippedDuplicates > 0) {
                    "Restored ${result.restoredCount} SMS (${result.skippedDuplicates} duplicates skipped)"
                } else {
                    "Restored ${result.restoredCount} SMS messages"
                }
                Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(app, "Restore failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
