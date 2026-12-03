package com.siftsms.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siftsms.app.data.SmsCategory
import com.siftsms.app.data.SmsRecord
import com.siftsms.app.data.SmsThreadSummary
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val rules by viewModel.rules.collectAsState()
    val scheduledList by viewModel.scheduledMessages.collectAsState()

    var activeTab by remember { mutableStateOf(BottomTab.INBOX) }
    var openThreadAddress by remember(initialAddress) { mutableStateOf(initialAddress) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showComposeScreen by remember { mutableStateOf(false) }
    var inboxSearchQuery by remember { mutableStateOf("") }
    var selectedAddresses by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }

    val totalUnreadCount = remember(threads) {
        threads
            .filter { !it.archived && it.category != SmsCategory.SPAM }
            .sumOf { it.unreadCount }
    }

    val openThread = threads.firstOrNull {
        it.normalizedAddress == openThreadAddress || it.rawAddress == openThreadAddress
    }

    if (openThread != null) {
        BackHandler { openThreadAddress = null }
        val threadMessages = messages
            .filter { it.normalizedAddress == openThread.normalizedAddress }
            .sortedBy { it.timestamp }
        val threadScheduled = scheduledList.filter { it.address == openThread.rawAddress }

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
            onChangeCategory = { cat -> viewModel.updateThreadMeta(openThread, categoryOverride = cat) }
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
            rules = rules,
            onBack = { showSettingsScreen = false },
            onRequestDefaultSms = onRequestDefaultSms,
            onUpdateCleanup = { o, p, s -> viewModel.updateCleanupConfig(o, p, s) },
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
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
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
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "New SMS"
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
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ) {
                                        Text(
                                            text = if (totalUnreadCount > 99) "99+" else "$totalUnreadCount",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Forum, contentDescription = "Messages")
                        }
                    },
                    label = {
                        Text(
                            text = "Messages",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            fontWeight = if (activeTab == BottomTab.INBOX) FontWeight.SemiBold else FontWeight.Medium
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
                    icon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = "Finance") },
                    label = {
                        Text(
                            text = "Finance",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            fontWeight = if (activeTab == BottomTab.FINANCE) FontWeight.SemiBold else FontWeight.Medium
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
                    icon = { Icon(Icons.Filled.CalendarMonth, contentDescription = "Reminders") },
                    label = {
                        Text(
                            text = "Reminders",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            fontWeight = if (activeTab == BottomTab.REMINDERS) FontWeight.SemiBold else FontWeight.Medium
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
                    icon = { Icon(Icons.Filled.LocalOffer, contentDescription = "Offers") },
                    label = {
                        Text(
                            text = "Offers",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            fontWeight = if (activeTab == BottomTab.OFFERS) FontWeight.SemiBold else FontWeight.Medium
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
                BottomTab.REMINDERS -> RemindersTab(
                    messages = messages,
                    onToggleComplete = { msg ->
                        viewModel.toggleReminderComplete(msg.id, msg.meta.reminderCompleted)
                    },
                    onCopyRef = { ref -> viewModel.copyToClipboard(ref, ref) }
                )
                BottomTab.OFFERS -> OffersTab(
                    messages = messages,
                    onCopyCode = { code -> viewModel.copyToClipboard(code, "Code $code") },
                    onDismiss = { msg -> viewModel.dismissOffer(msg.id) }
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
                    text = "SMS Organizer2",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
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
                            Text("Set Default", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh SMS",
                            modifier = Modifier.size(19.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Rules and Settings",
                            modifier = Modifier.size(19.dp),
                            tint = MaterialTheme.colorScheme.primary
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
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        tonalElevation = 2.dp
    ) {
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
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Exit selection",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Text(
                    text = "$count selected",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMarkRead) {
                    Icon(
                        imageVector = Icons.Filled.MarkEmailRead,
                        contentDescription = "Mark read",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                IconButton(onClick = onToggleArchive) {
                    Icon(
                        imageVector = if (allArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                        contentDescription = if (allArchived) "Unarchive" else "Archive",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Box {
                    IconButton(onClick = { showMoveMenu = true }) {
                        Icon(
                            imageVector = Icons.Filled.DriveFileMove,
                            contentDescription = "Move category",
                            tint = MaterialTheme.colorScheme.onPrimary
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
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete selected",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = modifier.height(38.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search messages, OTPs, senders",
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear search",
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
                    text = "Set SMS Organizer2 as Default SMS App",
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

private data class SearchableThreadItem(
    val thread: SmsThreadSummary,
    val previewBody: String,
    val displayTimestamp: Long
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun InboxTab(
    threads: List<SmsThreadSummary>,
    allMessages: List<SmsRecord>,
    query: String,
    onQueryChange: (String) -> Unit,
    isLoading: Boolean,
    selectedAddresses: Set<String>,
    onToggleSelect: (SmsThreadSummary) -> Unit,
    onToggleRead: (SmsThreadSummary) -> Unit,
    onToggleArchive: (SmsThreadSummary) -> Unit,
    onOpenThread: (SmsThreadSummary) -> Unit,
    onCopyOtp: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ALL") }
    var unreadOnly by remember { mutableStateOf(false) }

    val filters = listOf("ALL", "PERSONAL", "TRANSACTIONS", "PROMOTIONS", "STARRED", "ARCHIVED", "SPAM")
    val messagesByThread = remember(allMessages) {
        allMessages.groupBy { it.normalizedAddress }
    }
    val searchTerms = remember(query) {
        query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    }

    val filtered = remember(threads, messagesByThread, selectedFilter, unreadOnly, searchTerms) {
        threads.mapNotNull { t ->
            val matchTab = when (selectedFilter) {
                "ALL" -> !t.archived && t.category != SmsCategory.SPAM
                "STARRED" -> !t.archived && t.hasStarred
                "ARCHIVED" -> t.archived
                "SPAM" -> t.category == SmsCategory.SPAM
                else -> !t.archived && t.category.name == selectedFilter
            }
            if (!matchTab) return@mapNotNull null
            if (unreadOnly && t.unreadCount == 0) return@mapNotNull null

            if (searchTerms.isEmpty()) {
                return@mapNotNull SearchableThreadItem(
                    thread = t,
                    previewBody = t.lastMessage.body,
                    displayTimestamp = t.lastMessage.timestamp
                )
            }

            val threadMsgs = messagesByThread[t.normalizedAddress] ?: listOf(t.lastMessage)
            val matchedMsg = threadMsgs
                .sortedByDescending { it.timestamp }
                .firstOrNull { msg ->
                    searchTerms.all { term -> msg.body.contains(term, ignoreCase = true) }
                }

            if (matchedMsg != null) {
                return@mapNotNull SearchableThreadItem(
                    thread = t,
                    previewBody = buildMatchSnippet(matchedMsg.body, searchTerms),
                    displayTimestamp = matchedMsg.timestamp
                )
            }

            val senderMatch = searchTerms.all { term ->
                t.displayName.contains(term, ignoreCase = true) ||
                    t.rawAddress.contains(term, ignoreCase = true)
            }
            if (senderMatch) {
                SearchableThreadItem(
                    thread = t,
                    previewBody = t.lastMessage.body,
                    displayTimestamp = t.lastMessage.timestamp
                )
            } else {
                null
            }
        }
    }

    val highlightBg = MaterialTheme.colorScheme.primaryContainer
    val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
    val isSelectionMode = selectedAddresses.isNotEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactSearchBar(
                query = query,
                onQueryChange = onQueryChange,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(19.dp),
                color = if (unreadOnly) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .clickable { unreadOnly = !unreadOnly }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (unreadOnly) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Text(
                        text = "Unread",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (unreadOnly) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filters) { f ->
                val isSelected = selectedFilter == f
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedFilter = f },
                    modifier = Modifier.height(31.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    label = {
                        Text(
                            text = f.lowercase().replaceFirstChar { it.uppercase() },
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (isLoading) {
                        "Loading and organizing your SMS..."
                    } else if (searchTerms.isNotEmpty()) {
                        "No messages matched \"$query\"."
                    } else if (unreadOnly) {
                        "No unread messages in this category."
                    } else if (selectedFilter == "ARCHIVED") {
                        "No archived conversations."
                    } else {
                        "No messages in this category yet."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 84.dp)
            ) {
                items(filtered, key = { it.thread.normalizedAddress }) { item ->
                    val thread = item.thread
                    val currentThread by rememberUpdatedState(thread)
                    val isSelected = thread.normalizedAddress in selectedAddresses
                    val initials = remember(thread.displayName) {
                        senderInitials(thread.displayName)
                    }
                    val avatarColor = remember(thread.displayName) {
                        pickSenderAvatarColor(thread.displayName)
                    }
                    val highlightedSender = remember(thread.displayName, searchTerms, highlightBg, highlightFg) {
                        buildHighlightedText(thread.displayName, searchTerms, highlightBg, highlightFg)
                    }
                    val highlightedBody = remember(item.previewBody, searchTerms, highlightBg, highlightFg) {
                        buildHighlightedText(item.previewBody, searchTerms, highlightBg, highlightFg)
                    }

                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { targetValue ->
                            when (targetValue) {
                                SwipeToDismissBoxValue.StartToEnd -> {
                                    onToggleRead(currentThread)
                                    false
                                }
                                SwipeToDismissBoxValue.EndToStart -> {
                                    onToggleArchive(currentThread)
                                    false
                                }
                                SwipeToDismissBoxValue.Settled -> false
                            }
                        }
                    )

                    SwipeToDismissBox(
                        state = dismissState,
                        gesturesEnabled = !isSelectionMode,
                        backgroundContent = {
                            val direction = dismissState.dismissDirection
                            val bgColor = when (direction) {
                                SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primary
                                SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.tertiary
                                SwipeToDismissBoxValue.Settled -> Color.Transparent
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(bgColor)
                                    .padding(horizontal = 20.dp),
                                contentAlignment = when (direction) {
                                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                                    SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                                    SwipeToDismissBoxValue.Settled -> Alignment.Center
                                }
                            ) {
                                when (direction) {
                                    SwipeToDismissBoxValue.StartToEnd -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (thread.unreadCount > 0) Icons.Filled.MarkEmailRead
                                                else Icons.Filled.MarkEmailUnread,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Text(
                                                text = if (thread.unreadCount > 0) "Mark Read" else "Mark Unread",
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    SwipeToDismissBoxValue.EndToStart -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = if (thread.archived) "Unarchive" else "Archive",
                                                color = MaterialTheme.colorScheme.onTertiary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Icon(
                                                imageVector = if (thread.archived) Icons.Filled.Unarchive
                                                else Icons.Filled.Archive,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiary
                                            )
                                        }
                                    }
                                    SwipeToDismissBoxValue.Settled -> {}
                                }
                            }
                        }
                    ) {
                        Surface(
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.background,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            if (isSelectionMode) {
                                                onToggleSelect(thread)
                                            } else {
                                                onOpenThread(thread)
                                            }
                                        },
                                        onLongClick = { onToggleSelect(thread) }
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(13.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else avatarColor,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .clickable { onToggleSelect(thread) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        } else {
                                            Text(
                                                text = initials,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        ) {
                                            Text(
                                                text = highlightedSender,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (thread.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (thread.pinned) {
                                                Spacer(Modifier.width(5.dp))
                                                Icon(
                                                    Icons.Filled.PushPin,
                                                    contentDescription = "Pinned",
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            if (thread.muted) {
                                                Spacer(Modifier.width(4.dp))
                                                Icon(
                                                    Icons.Filled.NotificationsOff,
                                                    contentDescription = "Muted",
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = formatShortTime(item.displayTimestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (thread.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (thread.unreadCount > 0) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(Modifier.height(2.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = highlightedBody,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (thread.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                                            color = if (thread.unreadCount > 0) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (thread.unreadCount > 0) {
                                            Spacer(Modifier.width(8.dp))
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primary
                                            ) {
                                                Text(
                                                    text = if (thread.unreadCount > 99) "99+" else "${thread.unreadCount}",
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    val latestOtp = thread.lastMessage.meta.otpCode ?: thread.latestOtpCode
                                    if (latestOtp != null &&
                                        System.currentTimeMillis() - thread.lastMessage.timestamp < 86_400_000L
                                    ) {
                                        Spacer(Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                            modifier = Modifier.clickable { onCopyOtp(latestOtp) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Filled.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = "Copy OTP $latestOtp",
                                                    fontSize = 12.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 64.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun ConversationScreen(
    thread: SmsThreadSummary,
    messages: List<SmsRecord>,
    scheduled: List<com.siftsms.app.data.ScheduledSmsEntity>,
    activeSims: List<com.siftsms.app.telephony.ActiveSimInfo>,
    highlightQuery: String,
    onBack: () -> Unit,
    onSend: (String, Int) -> Unit,
    onSchedule: (String, Int, Long) -> Unit,
    onCancelScheduled: (com.siftsms.app.data.ScheduledSmsEntity) -> Unit,
    onCopy: (String, String) -> Unit,
    onToggleStar: (SmsRecord) -> Unit,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleArchive: () -> Unit,
    onToggleBlock: () -> Unit,
    onDeleteThread: () -> Unit,
    onDeleteMessage: (SmsRecord) -> Unit,
    onChangeCategory: (SmsCategory) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var selectedSimIndex by remember { mutableIntStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteThreadDialog by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf<SmsRecord?>(null) }

    val listState = rememberLazyListState()
    val totalItems = messages.size + scheduled.size
    LaunchedEffect(thread.normalizedAddress, totalItems) {
        if (totalItems > 0) {
            listState.scrollToItem(totalItems - 1)
        }
    }

    val activeSubId = activeSims.getOrNull(selectedSimIndex)?.subscriptionId ?: -1
    val simLabel = activeSims.getOrNull(selectedSimIndex)?.let { "SIM ${it.slotIndex}" } ?: "SIM 1"
    val highlightTerms = remember(highlightQuery) {
        highlightQuery.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    }
    val incomingHighlightBg = MaterialTheme.colorScheme.primaryContainer
    val incomingHighlightFg = MaterialTheme.colorScheme.onPrimaryContainer
    val outgoingHighlightBg = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)
    val outgoingHighlightFg = MaterialTheme.colorScheme.onPrimary

    if (showDeleteThreadDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteThreadDialog = false },
            title = { Text("Delete conversation?") },
            text = {
                Text("Delete all ${messages.size} message(s) with ${thread.displayName}? This cannot be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteThreadDialog = false
                        onDeleteThread()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteThreadDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    actionMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { actionMessage = null },
            title = { Text("Message Options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = msg.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onCopy(msg.body, "message text")
                                actionMessage = null
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Copy Message Text", fontWeight = FontWeight.Medium)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onToggleStar(msg)
                                actionMessage = null
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (msg.meta.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (msg.meta.starred) "Remove Star" else "Star Message",
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onDeleteMessage(msg)
                                actionMessage = null
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Delete Message",
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionMessage = null }) {
                    Text("Close")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary,
                    actionIconContentColor = MaterialTheme.colorScheme.primary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = thread.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${thread.rawAddress} · ${thread.category.name.lowercase().replaceFirstChar { it.uppercase() }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = if (thread.pinned) "Unpin thread" else "Pin thread",
                            tint = if (thread.pinned) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (thread.pinned) "Unpin conversation" else "Pin conversation") },
                                leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onTogglePin()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (thread.muted) "Unmute notifications" else "Mute notifications") },
                                leadingIcon = {
                                    Icon(
                                        if (thread.muted) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleMute()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (thread.archived) "Unarchive" else "Archive") },
                                leadingIcon = {
                                    Icon(
                                        if (thread.archived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleArchive()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (thread.blocked) "Unblock sender" else "Block & Report Spam") },
                                leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleBlock()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Delete conversation",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showDeleteThreadDialog = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(SmsCategory.entries) { cat ->
                    val isSelected = thread.category == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = { onChangeCategory(cat) },
                        modifier = Modifier.height(31.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = MaterialTheme.colorScheme.primary
                        ),
                        label = {
                            Text(
                                text = cat.name.lowercase().replaceFirstChar { it.uppercase() },
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val alignEnd = msg.isOutgoing
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (alignEnd) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { actionMessage = msg }
                                )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                val bubbleBody = remember(msg.body, highlightTerms, alignEnd) {
                                    buildHighlightedText(
                                        text = msg.body,
                                        terms = highlightTerms,
                                        highlightBg = if (alignEnd) outgoingHighlightBg else incomingHighlightBg,
                                        highlightFg = if (alignEnd) outgoingHighlightFg else incomingHighlightFg
                                    )
                                }
                                Text(
                                    text = bubbleBody,
                                    color = if (alignEnd) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium
                                )

                                msg.meta.otpCode?.let { otp ->
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { onCopy(otp, "OTP $otp") },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy OTP $otp", fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatShortTime(msg.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = { onToggleStar(msg) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = if (msg.meta.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "Star message",
                                    modifier = Modifier.size(16.dp),
                                    tint = if (msg.meta.starred) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(scheduled, key = { "sched-${it.id}" }) { sched ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Scheduled · ${formatShortTime(sched.scheduledAtMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(sched.body, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { onCancelScheduled(sched) }) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }

            Surface(tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            if (activeSims.size > 1) {
                                selectedSimIndex = (selectedSimIndex + 1) % activeSims.size
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(simLabel, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Text message...", fontSize = 14.sp) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                        maxLines = 4
                    )

                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSchedule(draft.trim(), activeSubId, 60L)
                                draft = ""
                            }
                        }
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = "Schedule 1 hour later")
                    }

                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSend(draft.trim(), activeSubId)
                                draft = ""
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send SMS")
                    }
                }
            }
        }
    }
}

@Composable
private fun RemindersTab(
    messages: List<SmsRecord>,
    onToggleComplete: (SmsRecord) -> Unit,
    onCopyRef: (String) -> Unit
) {
    val reminders = remember(messages) { messages.filter { it.meta.reminderType != null } }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (reminders.isEmpty()) {
            item {
                Text(
                    text = "Bills, flights, trains, and package deliveries extracted from SMS will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(reminders, key = { it.id }) { msg ->
            val m = msg.meta
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(m.reminderTitle ?: "Reminder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = listOfNotNull(m.reminderDueDate, m.reminderRefCode).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        m.reminderRefCode?.let { ref ->
                            OutlinedButton(onClick = { onCopyRef(ref) }) { Text("Copy Ref") }
                        }
                        Button(onClick = { onToggleComplete(msg) }) {
                            Text(if (m.reminderCompleted) "Completed" else "Mark Done")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OffersTab(
    messages: List<SmsRecord>,
    onCopyCode: (String) -> Unit,
    onDismiss: (SmsRecord) -> Unit
) {
    val offers = remember(messages) {
        messages.filter { it.meta.offerBrand != null && !it.meta.offerDismissed }
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (offers.isEmpty()) {
            item {
                Text(
                    text = "Coupon codes and brand deals detected from SMS will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(offers, key = { it.id }) { msg ->
            val m = msg.meta
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${m.offerBrand} · ${m.offerExpires ?: "Limited time"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(m.offerDiscount ?: "Special Offer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(msg.body, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        m.offerCode?.let { code ->
                            Button(onClick = { onCopyCode(code) }) {
                                Text("Copy $code", fontFamily = FontFamily.Monospace)
                            }
                        } ?: Spacer(Modifier.width(1.dp))
                        IconButton(onClick = { onDismiss(msg) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Dismiss offer")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsAndRulesScreen(
    isDefaultSms: Boolean,
    messageCount: Int,
    otpDays: Int,
    promoDays: Int,
    spamDays: Int,
    rules: List<com.siftsms.app.data.CustomRuleEntity>,
    onBack: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    onUpdateCleanup: (Int, Int, Int) -> Unit,
    onRunCleanupNow: () -> Unit,
    onRetrainMl: () -> Unit,
    onAddRule: (String, SmsCategory) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onBackupToDrive: () -> Unit,
    onExportXml: () -> Unit,
    onImportXml: () -> Unit
) {
    var keyword by remember { mutableStateOf("") }
    var targetCat by remember { mutableStateOf(SmsCategory.TRANSACTIONS) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.primary,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = "Rules & Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Smart ML Classification",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Runs privately on-device in the background using sender identity, weighted keyword scoring, and your reply/read/reclassification history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onRetrainMl,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Re-classify Inbox with ML")
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Google Drive Backup & Restore",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Back up your $messageCount SMS messages directly to Google Drive, or restore an existing backup file from Google Drive without duplicates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onBackupToDrive,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Filled.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Backup to Google Drive")
                        }
                        OutlinedButton(
                            onClick = onImportXml,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Filled.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Restore from Google Drive / File")
                        }
                        TextButton(
                            onClick = onExportXml,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text("Save XML backup to local storage", fontSize = 13.sp)
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Default SMS Handler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isDefaultSms) "SMS Organizer2 is currently your Android Default SMS app."
                            else "Not yet set as Default SMS app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isDefaultSms) {
                            Button(onClick = onRequestDefaultSms) { Text("Set as Default SMS App") }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Auto-Cleanup Schedule", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "OTPs: ${otpDays}d · Promotions: ${promoDays}d · Spam: ${spamDays}d (Starred SMS are never deleted)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onUpdateCleanup(1, 7, 1) }) { Text("Strict (1d/7d)") }
                            OutlinedButton(onClick = { onUpdateCleanup(3, 15, 7) }) { Text("Balanced (3d/15d)") }
                        }
                        Button(onClick = onRunCleanupNow) { Text("Run Cleanup Now") }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Custom Routing Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = keyword,
                            onValueChange = { keyword = it },
                            placeholder = { Text("Keyword or sender ID (e.g. Rent)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(SmsCategory.entries) { cat ->
                                FilterChip(
                                    selected = targetCat == cat,
                                    onClick = { targetCat = cat },
                                    label = { Text(cat.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                if (keyword.isNotBlank()) {
                                    onAddRule(keyword, targetCat)
                                    keyword = ""
                                }
                            }
                        ) { Text("Add Rule") }

                        rules.forEach { rule ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(rule.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete rule")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildMatchSnippet(body: String, terms: List<String>): String {
    if (terms.isEmpty() || body.length <= 90) return body
    val earliest = terms
        .mapNotNull { term -> body.indexOf(term, ignoreCase = true).takeIf { it >= 0 } }
        .minOrNull() ?: return body
    if (earliest <= 42) return body
    val start = (earliest - 26).coerceAtLeast(0)
    // Try snapping to a word boundary so the snippet starts cleanly
    val wordBoundary = body.indexOf(' ', start)
    val cleanStart = if (wordBoundary in start until earliest) wordBoundary + 1 else start
    return "…" + body.substring(cleanStart)
}

private fun buildHighlightedText(
    text: String,
    terms: List<String>,
    highlightBg: Color,
    highlightFg: Color
): AnnotatedString {
    if (terms.isEmpty() || text.isEmpty()) return AnnotatedString(text)

    val ranges = mutableListOf<IntRange>()
    for (term in terms) {
        if (term.isBlank()) continue
        var startIndex = 0
        while (startIndex < text.length) {
            val found = text.indexOf(term, startIndex = startIndex, ignoreCase = true)
            if (found < 0) break
            ranges.add(found until (found + term.length))
            startIndex = found + term.length
        }
    }
    if (ranges.isEmpty()) return AnnotatedString(text)

    val sorted = ranges.sortedBy { it.first }
    val merged = mutableListOf<IntRange>()
    for (r in sorted) {
        if (merged.isEmpty() || r.first > merged.last().last + 1) {
            merged.add(r)
        } else {
            val prev = merged.removeAt(merged.lastIndex)
            merged.add(prev.first..maxOf(prev.last, r.last))
        }
    }

    return buildAnnotatedString {
        append(text)
        for (range in merged) {
            addStyle(
                style = SpanStyle(
                    background = highlightBg,
                    color = highlightFg,
                    fontWeight = FontWeight.Bold
                ),
                start = range.first,
                end = range.last + 1
            )
        }
    }
}

internal fun senderInitials(name: String): String {
    val clean = name.trim().replace(Regex("[^A-Za-z0-9 ]"), "")
    val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
        parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
        parts.size == 1 -> parts[0].uppercase()
        else -> "#"
    }
}

internal fun formatShortTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
