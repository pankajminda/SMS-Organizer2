package com.siftsms.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siftsms.app.data.SmsCategory

private enum class BottomTab(val label: String) {
    INBOX("Messages"),
    FINANCE("Finance"),
    REMINDERS("Reminders"),
    OFFERS("Offers")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiftSmsRoot(
    viewModel: MainViewModel,
    initialAddress: String?,
    onRequestDefaultSms: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onBackupToDriveClick: () -> Unit,
    onExportXmlClick: () -> Unit,
    onImportXmlClick: () -> Unit
) {
    val isDefaultSms by viewModel.isDefaultSms.collectAsState()
    val hasReadSmsPermission by viewModel.hasReadSmsPermission.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val syncError by viewModel.syncError.collectAsState()
    val threads by viewModel.threads.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val activeSims by viewModel.activeSims.collectAsState()
    val contacts by viewModel.contacts.collectAsState()
    val cleanupConfig by viewModel.cleanupConfig.collectAsState()
    val batteryStatus by viewModel.batteryStatus.collectAsState()
    val rules by viewModel.rules.collectAsState()
    val scheduledList by viewModel.scheduledMessages.collectAsState()

    var activeTab by rememberSaveable { mutableStateOf(BottomTab.INBOX) }
    var openThreadAddress by remember(initialAddress) { mutableStateOf(initialAddress) }
    var showSettingsScreen by rememberSaveable { mutableStateOf(false) }
    var showComposeScreen by rememberSaveable { mutableStateOf(false) }
    var inboxSearchQuery by rememberSaveable { mutableStateOf("") }
    var inboxSelectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var inboxUnreadOnly by rememberSaveable { mutableStateOf(false) }
    var inboxQuickFilters by remember { mutableStateOf<Set<QuickSearchFilter>>(emptySet()) }
    val inboxListState = rememberLazyListState()
    var selectedAddresses by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }

    val totalUnreadCount = remember(threads) {
        threads
            .filter { !it.archived && it.category != SmsCategory.SPAM }
            .sumOf { it.unreadCount }
    }

    val openThread = remember(threads, openThreadAddress) {
        if (openThreadAddress == null) null
        else threads.firstOrNull {
            it.normalizedAddress == openThreadAddress || it.rawAddress == openThreadAddress
        }
    }

    if (openThread != null) {
        BackHandler { openThreadAddress = null }
        val threadMessages = remember(messages, openThread.normalizedAddress) {
            messages
                .filter { it.normalizedAddress == openThread.normalizedAddress }
                .sortedBy { it.timestamp }
        }
        val threadScheduled = remember(scheduledList, openThread.rawAddress) {
            scheduledList.filter { it.address == openThread.rawAddress }
        }

        ConversationScreen(
            thread = openThread,
            messages = threadMessages,
            scheduled = threadScheduled,
            activeSims = activeSims,
            highlightQuery = inboxSearchQuery,
            onBack = { openThreadAddress = null },
            onSend = { body, subId -> viewModel.sendSms(openThread.rawAddress, body, subId) },
            onSchedule = { body, subId, mins ->
                viewModel.scheduleSms(openThread.rawAddress, body, subId, mins)
            },
            onCancelScheduled = { viewModel.cancelScheduledSms(it) },
            onCopy = { code, label -> viewModel.copyToClipboard(code, label) },
            onToggleStar = { viewModel.toggleStar(it.id, it.meta.starred) },
            onTogglePin = { viewModel.updateThreadMeta(openThread, pinned = !openThread.pinned) },
            onToggleMute = { viewModel.updateThreadMeta(openThread, muted = !openThread.muted) },
            onToggleArchive = {
                viewModel.updateThreadMeta(openThread, archived = !openThread.archived)
            },
            onToggleBlock = {
                val nowBlocked = !openThread.blocked
                viewModel.updateThreadMeta(
                    thread = openThread,
                    blocked = nowBlocked,
                    categoryOverride = if (nowBlocked) SmsCategory.SPAM else SmsCategory.PERSONAL
                )
            },
            onDeleteThread = {
                viewModel.deleteThreads(listOf(openThread))
                openThreadAddress = null
            },
            onDeleteMessage = { msg -> viewModel.deleteMessage(msg.id) },
            onChangeCategory = { cat -> viewModel.updateThreadMeta(openThread, categoryOverride = cat) },
            onRetryMessage = { msg -> viewModel.retryFailedSms(msg) },
            onSaveDraft = { text -> viewModel.saveThreadDraft(openThread, text) },
            onSelectPreferredSim = { subId -> viewModel.saveThreadPreferredSim(openThread, subId) }
        )
        return
    }

    if (showComposeScreen) {
        BackHandler { showComposeScreen = false }
        ComposeSmsScreen(
            contacts = contacts,
            activeSims = activeSims,
            onBack = { showComposeScreen = false },
            onSendNew = { addr, body, subId ->
                viewModel.sendSms(addr, body, subId)
                showComposeScreen = false
                openThreadAddress = addr
            },
            onScheduleNew = { addr, body, subId, mins ->
                viewModel.scheduleSms(addr, body, subId, mins)
                showComposeScreen = false
            }
        )
        return
    }

    if (showSettingsScreen) {
        BackHandler { showSettingsScreen = false }
        SettingsAndRulesScreen(
            isDefaultSms = isDefaultSms,
            messageCount = messages.size,
            otpDays = cleanupConfig.otpRetentionDays,
            promoDays = cleanupConfig.promoRetentionDays,
            spamDays = cleanupConfig.spamRetentionDays,
            autoDeleteOtpAfter24h = cleanupConfig.autoDeleteOtpAfter24h,
            batterySaverMode = cleanupConfig.batterySaverMode,
            batteryLevelPercent = batteryStatus.levelPercent,
            isBatterySaverActive = cleanupConfig.batterySaverMode && batteryStatus.isLowBattery,
            hideSensitiveOnLockScreen = cleanupConfig.hideSensitiveOnLockScreen,
            proactiveReminderAlerts = cleanupConfig.proactiveReminderAlerts,
            lastBackupTimestamp = cleanupConfig.lastBackupTimestamp,
            lastBackupSizeKb = cleanupConfig.lastBackupSizeKb,
            lastBackupCount = cleanupConfig.lastBackupCount,
            autoBackupFrequency = cleanupConfig.autoBackupFrequency,
            rules = rules,
            onBack = { showSettingsScreen = false },
            onRequestDefaultSms = onRequestDefaultSms,
            onUpdateCleanup = { o, p, s -> viewModel.updateCleanupConfig(o, p, s) },
            onToggleAutoDeleteOtpAfter24h = { viewModel.setAutoDeleteOtpAfter24h(it) },
            onToggleBatterySaverMode = { viewModel.setBatterySaverMode(it) },
            onToggleHideSensitiveOnLockScreen = { viewModel.setHideSensitiveOnLockScreen(it) },
            onToggleProactiveReminderAlerts = { viewModel.setProactiveReminderAlerts(it) },
            onUpdateAutoBackup = { freq -> viewModel.updateAutoBackupFrequency(freq) },
            onRunCleanupNow = { viewModel.runCleanupNow() },
            onRetrainMl = { viewModel.retrainMlClassifierNow() },
            onAddRule = { kw, cat -> viewModel.addCustomRule(kw, cat, false) },
            onDeleteRule = { viewModel.deleteCustomRule(it) },
            onBackupToDrive = onBackupToDriveClick,
            onExportXml = onExportXmlClick,
            onImportXml = onImportXmlClick
        )
        return
    }

    val isSelectionMode = activeTab == BottomTab.INBOX && selectedAddresses.isNotEmpty()
    if (isSelectionMode) {
        BackHandler { selectedAddresses = emptySet() }
    }

    val selectedThreads = remember(threads, selectedAddresses) {
        if (selectedAddresses.isEmpty()) emptyList()
        else threads.filter { it.normalizedAddress in selectedAddresses }
    }

    if (showBulkDeleteDialog && selectedThreads.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteDialog = false },
            title = { Text("Delete ${selectedThreads.size} conversation(s)?") },
            text = {
                Text("All messages in the selected conversation(s) will be permanently deleted from your device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteThreads(selectedThreads)
                        selectedAddresses = emptySet()
                        showBulkDeleteDialog = false
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val navColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = Color.Transparent,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (isSelectionMode) {
                val allArchived = selectedThreads.isNotEmpty() && selectedThreads.all { it.archived }
                SelectionActionBar(
                    count = selectedAddresses.size,
                    allArchived = allArchived,
                    onClearSelection = { selectedAddresses = emptySet() },
                    onMarkRead = {
                        viewModel.batchMarkRead(selectedThreads)
                        selectedAddresses = emptySet()
                    },
                    onToggleArchive = {
                        viewModel.batchArchive(selectedThreads, archived = !allArchived)
                        selectedAddresses = emptySet()
                    },
                    onMoveCategory = { cat ->
                        viewModel.batchChangeCategory(selectedThreads, cat)
                        selectedAddresses = emptySet()
                    },
                    onDeleteClick = { showBulkDeleteDialog = true }
                )
            } else {
                CompactAppHeader(
                    isDefaultSms = isDefaultSms,
                    onRequestDefaultSms = onRequestDefaultSms,
                    onRefresh = { viewModel.refreshState() },
                    onOpenSettings = { showSettingsScreen = true }
                )
            }
        },
        floatingActionButton = {
            if (activeTab == BottomTab.INBOX && !isSelectionMode) {
                FloatingActionButton(
                    onClick = { showComposeScreen = true },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 2.dp,
                        pressedElevation = 4.dp
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "New SMS",
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = activeTab == BottomTab.INBOX,
                    onClick = { activeTab = BottomTab.INBOX },
                    colors = navColors,
                    icon = {
                        BadgedBox(
                            badge = {
                                if (totalUnreadCount > 0) {
                                    UnreadCountBadge(count = totalUnreadCount, compact = true)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Forum,
                                contentDescription = "Messages",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    label = {
                        Text(
                            text = "Messages",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            fontWeight = if (activeTab == BottomTab.INBOX) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                )
                NavigationBarItem(
                    selected = activeTab == BottomTab.FINANCE,
                    onClick = {
                        selectedAddresses = emptySet()
                        activeTab = BottomTab.FINANCE
                    },
                    colors = navColors,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.AccountBalanceWallet,
                            contentDescription = "Finance",
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Finance",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            fontWeight = if (activeTab == BottomTab.FINANCE) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                )
                NavigationBarItem(
                    selected = activeTab == BottomTab.REMINDERS,
                    onClick = {
                        selectedAddresses = emptySet()
                        activeTab = BottomTab.REMINDERS
                    },
                    colors = navColors,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = "Reminders",
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Reminders",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            fontWeight = if (activeTab == BottomTab.REMINDERS) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                )
                NavigationBarItem(
                    selected = activeTab == BottomTab.OFFERS,
                    onClick = {
                        selectedAddresses = emptySet()
                        activeTab = BottomTab.OFFERS
                    },
                    colors = navColors,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.LocalOffer,
                            contentDescription = "Offers",
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Offers",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            fontWeight = if (activeTab == BottomTab.OFFERS) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp)
                )
            }
            if (!isDefaultSms) {
                DefaultSmsBanner(onRequestDefaultSms = onRequestDefaultSms)
            }
            if (!hasReadSmsPermission || syncError != null) {
                PermissionOrErrorBanner(
                    message = syncError ?: "SMS read permission is currently denied by Android.",
                    onOpenAppSettings = onOpenAppSettings,
                    onRetry = { viewModel.refreshState() }
                )
            }

            when (activeTab) {
                BottomTab.INBOX -> InboxTab(
                    threads = threads,
                    allMessages = messages,
                    query = inboxSearchQuery,
                    onQueryChange = { inboxSearchQuery = it },
                    selectedFilter = inboxSelectedFilter,
                    onSelectFilter = { inboxSelectedFilter = it },
                    unreadOnly = inboxUnreadOnly,
                    onToggleUnreadOnly = { inboxUnreadOnly = !inboxUnreadOnly },
                    activeQuickFilters = inboxQuickFilters,
                    onToggleQuickFilter = { qf ->
                        inboxQuickFilters = if (qf in inboxQuickFilters) {
                            inboxQuickFilters - qf
                        } else {
                            inboxQuickFilters + qf
                        }
                    },
                    listState = inboxListState,
                    isLoading = isLoading,
                    selectedAddresses = selectedAddresses,
                    onToggleSelect = { thread ->
                        val addr = thread.normalizedAddress
                        selectedAddresses = if (addr in selectedAddresses) {
                            selectedAddresses - addr
                        } else {
                            selectedAddresses + addr
                        }
                    },
                    onToggleRead = { thread -> viewModel.toggleThreadRead(thread) },
                    onToggleArchive = { thread ->
                        viewModel.updateThreadMeta(thread, archived = !thread.archived)
                    },
                    onOpenThread = { thread ->
                        viewModel.markThreadRead(thread.rawAddress)
                        openThreadAddress = thread.normalizedAddress
                    },
                    onCopyOtp = { otp -> viewModel.copyToClipboard(otp, "OTP $otp") }
                )
                BottomTab.FINANCE -> FinancePassbookTab(
                    messages = messages,
                    onOpenAddress = { addr -> openThreadAddress = addr }
                )
                BottomTab.REMINDERS -> RemindersHubTab(
                    messages = messages,
                    onToggleComplete = { msg ->
                        viewModel.toggleReminderComplete(msg.id, msg.meta.reminderCompleted)
                    },
                    onCopyRef = { ref -> viewModel.copyToClipboard(ref, ref) },
                    onOpenAddress = { addr -> openThreadAddress = addr }
                )
                BottomTab.OFFERS -> OffersVaultTab(
                    messages = messages,
                    onCopyCode = { code -> viewModel.copyToClipboard(code, "Code $code") },
                    onDismiss = { msg -> viewModel.dismissOffer(msg.id) },
                    onOpenAddress = { addr -> openThreadAddress = addr }
                )
            }
        }
    }
}

@Composable
private fun CompactAppHeader(
    isDefaultSms: Boolean,
    onRequestDefaultSms: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(42.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "OpenSMS Organizer",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!isDefaultSms) {
                        TextButton(
                            onClick = onRequestDefaultSms,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Set Default", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh SMS",
                            modifier = Modifier.size(19.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Rules and Settings",
                            modifier = Modifier.size(19.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun SelectionActionBar(
    count: Int,
    allArchived: Boolean,
    onClearSelection: () -> Unit,
    onMarkRead: () -> Unit,
    onToggleArchive: () -> Unit,
    onMoveCategory: (SmsCategory) -> Unit,
    onDeleteClick: () -> Unit
) {
    var showMoveMenu by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 1.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(46.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClearSelection) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Exit selection",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "$count selected",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMarkRead) {
                        Icon(
                            imageVector = Icons.Outlined.MarkEmailRead,
                            contentDescription = "Mark read",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onToggleArchive) {
                        Icon(
                            imageVector = if (allArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                            contentDescription = if (allArchived) "Unarchive" else "Archive",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoveMenu = true }) {
                            Icon(
                                imageVector = Icons.Outlined.DriveFileMove,
                                contentDescription = "Move category",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = showMoveMenu,
                            onDismissRequest = { showMoveMenu = false }
                        ) {
                            SmsCategory.entries.forEach { cat ->
                                DropdownMenuItem(
                                    text = {
                                        Text("Move to ${cat.name.lowercase().replaceFirstChar { it.uppercase() }}")
                                    },
                                    onClick = {
                                        showMoveMenu = false
                                        onMoveCategory(cat)
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDeleteClick) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete selected",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun DefaultSmsBanner(onRequestDefaultSms: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = "Set OpenSMS Organizer as Default SMS App",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Required to organize incoming SMS, copy OTPs, and auto-clean clutter.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(
                onClick = onRequestDefaultSms,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text("Enable", fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun PermissionOrErrorBanner(
    message: String,
    onOpenAppSettings: () -> Unit,
    onRetry: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenAppSettings) {
                    Text("Open App Info")
                }
                OutlinedButton(onClick = onRetry) {
                    Text("Retry Sync")
                }
            }
        }
    }
}
