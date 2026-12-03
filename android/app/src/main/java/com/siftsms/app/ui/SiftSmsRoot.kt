package com.siftsms.app.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    OFFERS("Offers"),
    RULES("Rules")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiftSmsRoot(
    viewModel: MainViewModel,
    initialAddress: String?,
    onRequestDefaultSms: () -> Unit,
    onExportXmlClick: () -> Unit,
    onImportXmlClick: () -> Unit
) {
    val isDefaultSms by viewModel.isDefaultSms.collectAsState()
    val threads by viewModel.threads.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val activeSims by viewModel.activeSims.collectAsState()
    val cleanupConfig by viewModel.cleanupConfig.collectAsState()
    val rules by viewModel.rules.collectAsState()
    val scheduledList by viewModel.scheduledMessages.collectAsState()

    var activeTab by remember { mutableStateOf(BottomTab.INBOX) }
    var openThreadAddress by remember(initialAddress) { mutableStateOf(initialAddress) }

    val openThread = threads.firstOrNull {
        it.normalizedAddress == openThreadAddress || it.rawAddress == openThreadAddress
    }

    if (openThread != null) {
        val threadMessages = messages
            .filter { it.normalizedAddress == openThread.normalizedAddress }
            .sortedBy { it.timestamp }
        val threadScheduled = scheduledList.filter { it.address == openThread.rawAddress }

        ConversationScreen(
            thread = openThread,
            messages = threadMessages,
            scheduled = threadScheduled,
            activeSims = activeSims,
            onBack = { openThreadAddress = null },
            onSend = { body, subId -> viewModel.sendSms(openThread.rawAddress, body, subId) },
            onSchedule = { body, subId, mins ->
                viewModel.scheduleSms(openThread.rawAddress, body, subId, mins)
            },
            onCancelScheduled = { viewModel.cancelScheduledSms(it) },
            onCopy = { code, label -> viewModel.copyToClipboard(code, label) },
            onToggleStar = { viewModel.toggleStar(it.id, it.meta.starred) },
            onTogglePin = { viewModel.updateThreadMeta(openThread, pinned = !openThread.pinned) },
            onChangeCategory = { cat -> viewModel.updateThreadMeta(openThread, categoryOverride = cat) }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = "SMS Organizer2", fontWeight = FontWeight.Bold) },
                actions = {
                    if (!isDefaultSms) {
                        TextButton(onClick = onRequestDefaultSms) {
                            Text("Set Default")
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = activeTab == BottomTab.INBOX,
                    onClick = { activeTab = BottomTab.INBOX },
                    icon = { Icon(Icons.Filled.Forum, contentDescription = "Messages") },
                    label = { Text("Messages") }
                )
                NavigationBarItem(
                    selected = activeTab == BottomTab.FINANCE,
                    onClick = { activeTab = BottomTab.FINANCE },
                    icon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = "Finance") },
                    label = { Text("Finance") }
                )
                NavigationBarItem(
                    selected = activeTab == BottomTab.REMINDERS,
                    onClick = { activeTab = BottomTab.REMINDERS },
                    icon = { Icon(Icons.Filled.CalendarMonth, contentDescription = "Reminders") },
                    label = { Text("Reminders") }
                )
                NavigationBarItem(
                    selected = activeTab == BottomTab.OFFERS,
                    onClick = { activeTab = BottomTab.OFFERS },
                    icon = { Icon(Icons.Filled.LocalOffer, contentDescription = "Offers") },
                    label = { Text("Offers") }
                )
                NavigationBarItem(
                    selected = activeTab == BottomTab.RULES,
                    onClick = { activeTab = BottomTab.RULES },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = "Rules") },
                    label = { Text("Rules") }
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (!isDefaultSms) {
                DefaultSmsBanner(onRequestDefaultSms = onRequestDefaultSms)
            }

            when (activeTab) {
                BottomTab.INBOX -> InboxTab(
                    threads = threads,
                    onOpenThread = { thread ->
                        viewModel.markThreadRead(thread.rawAddress)
                        openThreadAddress = thread.normalizedAddress
                    },
                    onCopyOtp = { otp -> viewModel.copyToClipboard(otp, "OTP $otp") }
                )
                BottomTab.FINANCE -> FinanceTab(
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
                BottomTab.RULES -> RulesAndSettingsTab(
                    isDefaultSms = isDefaultSms,
                    otpDays = cleanupConfig.otpRetentionDays,
                    promoDays = cleanupConfig.promoRetentionDays,
                    spamDays = cleanupConfig.spamRetentionDays,
                    rules = rules,
                    onRequestDefaultSms = onRequestDefaultSms,
                    onUpdateCleanup = { o, p, s -> viewModel.updateCleanupConfig(o, p, s) },
                    onRunCleanupNow = { viewModel.runCleanupNow() },
                    onAddRule = { kw, cat -> viewModel.addCustomRule(kw, cat, false) },
                    onDeleteRule = { viewModel.deleteCustomRule(it) },
                    onExportXml = onExportXmlClick,
                    onImportXml = onImportXmlClick
                )
            }
        }
    }
}

@Composable
private fun DefaultSmsBanner(onRequestDefaultSms: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Set SMS Organizer2 as your Default SMS App",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Required by Android to organize incoming SMS, copy OTPs, and auto-clean clutter.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(onClick = onRequestDefaultSms) {
                Text("Enable")
            }
        }
    }
}

@Composable
private fun InboxTab(
    threads: List<SmsThreadSummary>,
    onOpenThread: (SmsThreadSummary) -> Unit,
    onCopyOtp: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ALL") }
    var query by remember { mutableStateOf("") }

    val filters = listOf("ALL", "PERSONAL", "TRANSACTIONS", "PROMOTIONS", "STARRED", "SPAM")
    val filtered = remember(threads, selectedFilter, query) {
        threads.filter { t ->
            val matchTab = when (selectedFilter) {
                "ALL" -> !t.archived && t.category != SmsCategory.SPAM
                "STARRED" -> !t.archived && t.hasStarred
                "SPAM" -> t.category == SmsCategory.SPAM
                else -> !t.archived && t.category.name == selectedFilter
            }
            val matchQuery = query.isBlank() ||
                t.displayName.contains(query, true) ||
                t.lastMessage.body.contains(query, true)
            matchTab && matchQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search senders, OTPs, PNRs, amounts...") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filters) { f ->
                FilterChip(
                    selected = selectedFilter == f,
                    onClick = { selectedFilter = f },
                    label = { Text(f.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No messages in this category yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { it.normalizedAddress }) { thread ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenThread(thread) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = thread.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (thread.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (thread.pinned) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Filled.PushPin,
                                        contentDescription = "Pinned",
                                        modifier = Modifier.height(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = formatShortTime(thread.lastMessage.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (thread.unreadCount > 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = thread.lastMessage.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (thread.latestOtpCode != null &&
                            System.currentTimeMillis() - thread.lastMessage.timestamp < 3600_000L
                        ) {
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = { onCopyOtp(thread.latestOtpCode) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.height(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Copy OTP ${thread.latestOtpCode}",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversationScreen(
    thread: SmsThreadSummary,
    messages: List<SmsRecord>,
    scheduled: List<com.siftsms.app.data.ScheduledSmsEntity>,
    activeSims: List<com.siftsms.app.telephony.ActiveSimInfo>,
    onBack: () -> Unit,
    onSend: (String, Int) -> Unit,
    onSchedule: (String, Int, Long) -> Unit,
    onCancelScheduled: (com.siftsms.app.data.ScheduledSmsEntity) -> Unit,
    onCopy: (String, String) -> Unit,
    onToggleStar: (SmsRecord) -> Unit,
    onTogglePin: () -> Unit,
    onChangeCategory: (SmsCategory) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var selectedSimIndex by remember { mutableIntStateOf(0) }
    val activeSubId = activeSims.getOrNull(selectedSimIndex)?.subscriptionId ?: -1
    val simLabel = activeSims.getOrNull(selectedSimIndex)?.let { "SIM ${it.slotIndex}" } ?: "SIM 1"

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(thread.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${thread.rawAddress} · ${thread.category.name.lowercase().replaceFirstChar { it.uppercase() }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onTogglePin) {
                        Icon(Icons.Filled.PushPin, contentDescription = "Pin thread")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Quick Category Reclassification Strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SmsCategory.entries) { cat ->
                    FilterChip(
                        selected = thread.category == cat,
                        onClick = { onChangeCategory(cat) },
                        label = { Text(cat.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val alignEnd = msg.isOutgoing
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (alignEnd) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(0.86f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = msg.body,
                                    color = if (alignEnd) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium
                                )

                                msg.meta.otpCode?.let { otp ->
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(onClick = { onCopy(otp, "OTP $otp") }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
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
                            IconButton(onClick = { onToggleStar(msg) }) {
                                Icon(
                                    imageVector = if (msg.meta.starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "Star message",
                                    modifier = Modifier.height(16.dp)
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

            // Composer with Dual-SIM switcher and Schedule Send (+60 min quick button)
            Surface(tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            if (activeSims.size > 1) {
                                selectedSimIndex = (selectedSimIndex + 1) % activeSims.size
                            }
                        }
                    ) {
                        Text(simLabel, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Text message...") },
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
private fun FinanceTab(
    messages: List<SmsRecord>,
    onOpenAddress: (String) -> Unit
) {
    val txns = remember(messages) { messages.filter { it.meta.txnAmount != null } }
    val totalDebit = txns.filter { it.meta.txnType == "DEBIT" }.sumOf { it.meta.txnAmount ?: 0.0 }
    val totalCredit = txns.filter { it.meta.txnType == "CREDIT" }.sumOf { it.meta.txnAmount ?: 0.0 }
    val currency = txns.firstOrNull()?.meta?.txnCurrency ?: "₹"

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Card(modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Total Spent", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "$currency${NumberFormat.getNumberInstance().format(totalDebit)}",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Card(modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Total Credited", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "$currency${NumberFormat.getNumberInstance().format(totalCredit)}",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        items(txns, key = { it.id }) { msg ->
            val m = msg.meta
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpenAddress(msg.normalizedAddress) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(m.txnMerchant ?: msg.senderName, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${m.txnCategory ?: "Other"} · ${m.txnBankName ?: ""} ${m.txnAccountMask ?: ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val prefix = if (m.txnType == "CREDIT") "+" else "-"
                        Text(
                            text = "$prefix${m.txnCurrency ?: "₹"}${NumberFormat.getNumberInstance().format(m.txnAmount ?: 0.0)}",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        m.txnBalance?.let { bal ->
                            Text(
                                text = "Bal ${m.txnCurrency ?: "₹"}${NumberFormat.getNumberInstance().format(bal)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(offers, key = { it.id }) { msg ->
            val m = msg.meta
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

@Composable
private fun RulesAndSettingsTab(
    isDefaultSms: Boolean,
    otpDays: Int,
    promoDays: Int,
    spamDays: Int,
    rules: List<com.siftsms.app.data.CustomRuleEntity>,
    onRequestDefaultSms: () -> Unit,
    onUpdateCleanup: (Int, Int, Int) -> Unit,
    onRunCleanupNow: () -> Unit,
    onAddRule: (String, SmsCategory) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onExportXml: () -> Unit,
    onImportXml: () -> Unit
) {
    var keyword by remember { mutableStateOf("") }
    var targetCat by remember { mutableStateOf(SmsCategory.TRANSACTIONS) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Default SMS Handler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (isDefaultSms) "SMS Organizer2 is currently your Android Default SMS app."
                        else "Not yet set as Default SMS app.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (!isDefaultSms) {
                        Button(onClick = onRequestDefaultSms) { Text("Set as Default SMS App") }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Auto-Cleanup Schedule", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "OTPs: ${otpDays}d · Promotions: ${promoDays}d · Spam: ${spamDays}d (Starred SMS are never deleted)",
                        style = MaterialTheme.typography.bodySmall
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
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Custom Routing Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        placeholder = { Text("Keyword or sender ID (e.g. Rent)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("SMS Backup & Restore (XML)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Export or import standard Android SMS Backup & Restore XML files locally.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onExportXml) { Text("Export XML") }
                        OutlinedButton(onClick = onImportXml) { Text("Import XML") }
                    }
                }
            }
        }
    }
}

private fun formatShortTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
