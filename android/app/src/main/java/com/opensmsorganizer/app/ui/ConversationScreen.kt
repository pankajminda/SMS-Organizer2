package com.opensmsorganizer.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensmsorganizer.app.data.ScheduledSmsEntity
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsDeliveryStatus
import com.opensmsorganizer.app.data.SmsRecord
import com.opensmsorganizer.app.data.SmsThreadSummary
import com.opensmsorganizer.app.engine.LinkRiskLevel
import com.opensmsorganizer.app.engine.LinkSafetyAnalyzer
import com.opensmsorganizer.app.engine.LinkSafetyReport
import com.opensmsorganizer.app.telephony.ActiveSimInfo
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun ConversationScreen(
    thread: SmsThreadSummary,
    messages: List<SmsRecord>,
    scheduled: List<ScheduledSmsEntity>,
    activeSims: List<ActiveSimInfo>,
    highlightQuery: String,
    onBack: () -> Unit,
    onSend: (String, Int) -> Unit,
    onSchedule: (String, Int, Long) -> Unit,
    onCancelScheduled: (ScheduledSmsEntity) -> Unit,
    onCopy: (String, String) -> Unit,
    onToggleStar: (SmsRecord) -> Unit,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleArchive: () -> Unit,
    onToggleBlock: () -> Unit,
    onDeleteThread: () -> Unit,
    onDeleteMessage: (SmsRecord) -> Unit,
    onChangeCategory: (SmsCategory) -> Unit,
    onRetryMessage: (SmsRecord) -> Unit,
    onSaveDraft: (String) -> Unit,
    onSelectPreferredSim: (Int) -> Unit
) {
    var draft by remember(thread.normalizedAddress) { mutableStateOf(thread.draftText) }
    val initialSimIndex = remember(thread.normalizedAddress, thread.preferredSimId, activeSims) {
        if (thread.preferredSimId != -1) {
            activeSims.indexOfFirst { it.subscriptionId == thread.preferredSimId }.takeIf { it >= 0 } ?: 0
        } else 0
    }
    var selectedSimIndex by remember(thread.normalizedAddress, activeSims.size) {
        mutableIntStateOf(initialSimIndex)
    }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteThreadDialog by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf<SmsRecord?>(null) }
    var partialCopyMessage by remember { mutableStateOf<SmsRecord?>(null) }
    var pendingLinkReport by remember { mutableStateOf<LinkSafetyReport?>(null) }
    var pendingPhoneNumber by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    fun openSafeExternalUrl(rawUrl: String) {
        val safeUrl = LinkSafetyAnalyzer.normalizeSafeWebUrl(rawUrl) ?: return
        val uri = Uri.parse(safeUrl)
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openSafeDialer(phoneNumber: String) {
        val cleaned = buildString {
            phoneNumber.forEachIndexed { idx, ch ->
                if (ch.isDigit() || (idx == 0 && ch == '+')) append(ch)
            }
        }
        if (cleaned.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    val latestDraft by rememberUpdatedState(draft)
    val latestOnSaveDraft by rememberUpdatedState(onSaveDraft)
    LaunchedEffect(thread.normalizedAddress, draft) {
        if (draft != thread.draftText) {
            delay(350L)
            latestOnSaveDraft(draft)
        }
    }
    DisposableEffect(thread.normalizedAddress) {
        onDispose {
            if (latestDraft != thread.draftText) {
                latestOnSaveDraft(latestDraft)
            }
        }
    }

    val listState = rememberLazyListState()
    val totalItems = messages.size + scheduled.size
    LaunchedEffect(thread.normalizedAddress, totalItems) {
        if (totalItems > 0) {
            listState.scrollToItem(totalItems - 1)
        }
    }

    val activeSubId = activeSims.getOrNull(selectedSimIndex)?.subscriptionId ?: -1
    val highlightTerms = remember(highlightQuery) {
        val trimmed = highlightQuery.trim()
        if (trimmed.isEmpty()) emptyList()
        else trimmed.split(SEARCH_SPLIT_REGEX).filter { it.isNotBlank() }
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
                                partialCopyMessage = msg
                                actionMessage = null
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SelectAll,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text("Select & Copy Part", fontWeight = FontWeight.Medium)
                            Text(
                                text = "Highlight any word, code, or number",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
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
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Copy Full Message", fontWeight = FontWeight.Medium)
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
                            imageVector = Icons.Outlined.Delete,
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

    partialCopyMessage?.let { msg ->
        PartialCopySmsDialog(
            msg = msg,
            onDismiss = { partialCopyMessage = null },
            onCopySnippet = { snippet, label ->
                onCopy(snippet, label)
                partialCopyMessage = null
            }
        )
    }

    pendingLinkReport?.let { report ->
        val isHighRisk = report.riskLevel == LinkRiskLevel.HIGH_RISK
        AlertDialog(
            onDismissRequest = { pendingLinkReport = null },
            icon = {
                Icon(
                    imageVector = if (isHighRisk) Icons.Outlined.GppMaybe else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (isHighRisk) MaterialTheme.colorScheme.error else Color(0xFFB45309)
                )
            },
            title = {
                Text(
                    text = if (isHighRisk) "Suspicious Link Warning" else "Check Link Before Opening",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isHighRisk) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Destination: ${report.host.ifBlank { "Unknown" }}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isHighRisk) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = report.normalizedUrl.ifBlank { report.rawUrl },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        report.reasons.forEach { reason ->
                            Text(
                                text = "• $reason",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                onCopy(report.normalizedUrl.ifBlank { report.rawUrl }, "link")
                                pendingLinkReport = null
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("Copy link", fontSize = 12.sp)
                        }
                        if (isHighRisk && !thread.blocked) {
                            OutlinedButton(
                                onClick = {
                                    pendingLinkReport = null
                                    onToggleBlock()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    "Block sender",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingLinkReport = null }) {
                    Text("Stay Safe", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                if (!report.isBlockedScheme && report.normalizedUrl.isNotBlank()) {
                    TextButton(
                        onClick = {
                            val target = report.normalizedUrl
                            pendingLinkReport = null
                            openSafeExternalUrl(target)
                        }
                    ) {
                        Text(
                            "Open Anyway",
                            color = if (isHighRisk) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        )
    }

    pendingPhoneNumber?.let { phone ->
        AlertDialog(
            onDismissRequest = { pendingPhoneNumber = null },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Call,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(phone, fontFamily = FontFamily.Monospace, fontSize = 18.sp) },
            text = {
                Text(
                    "Open your phone dialer or copy this number? Only call numbers you trust.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPhoneNumber = null
                        openSafeDialer(phone)
                    }
                ) {
                    Text("Open Dialer", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            onCopy(phone, "phone number")
                            pendingPhoneNumber = null
                        }
                    ) {
                        Text("Copy")
                    }
                    TextButton(onClick = { pendingPhoneNumber = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(48.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                        ContactAvatar(
                            displayName = thread.displayName,
                            photoUri = thread.photoUri,
                            size = 32.dp,
                            fontSize = 11.5.sp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = thread.displayName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${thread.rawAddress} · ${thread.category.name.lowercase().replaceFirstChar { it.uppercase() }}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PushPin,
                                contentDescription = if (thread.pinned) "Unpin thread" else "Pin thread",
                                modifier = Modifier.size(19.dp),
                                tint = if (thread.pinned) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "More options",
                                    modifier = Modifier.size(19.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (thread.pinned) "Unpin conversation" else "Pin conversation") },
                                    leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onTogglePin()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (thread.muted) "Unmute notifications" else "Mute notifications") },
                                    leadingIcon = {
                                        Icon(
                                            if (thread.muted) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff,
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
                                            if (thread.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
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
                                    leadingIcon = { Icon(Icons.Outlined.Block, contentDescription = null) },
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
                                            Icons.Outlined.Delete,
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
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
            }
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
                                val safety = remember(msg.id, msg.body, msg.address, alignEnd) {
                                    LinkSafetyAnalyzer.assessMessage(
                                        body = msg.body,
                                        senderAddress = msg.address,
                                        isOutgoing = alignEnd
                                    )
                                }
                                val unsafeUrls = remember(safety) {
                                    safety.links
                                        .filter { it.riskLevel != LinkRiskLevel.SAFE }
                                        .flatMap { listOf(it.rawUrl, it.normalizedUrl) }
                                        .toSet()
                                }

                                if (!alignEnd && safety.riskLevel != LinkRiskLevel.SAFE) {
                                    val isHighRisk = safety.riskLevel == LinkRiskLevel.HIGH_RISK
                                    val bannerBg = if (isHighRisk) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        Color(0xFFFEF3C7)
                                    }
                                    val bannerFg = if (isHighRisk) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        Color(0xFF92400E)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = bannerBg,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isHighRisk) Icons.Outlined.GppMaybe else Icons.Outlined.WarningAmber,
                                                contentDescription = null,
                                                tint = bannerFg,
                                                modifier = Modifier.size(16.dp).padding(top = 1.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                Text(
                                                    text = if (isHighRisk) "Suspicious link / scam detected"
                                                    else "Unverified link — inspect before opening",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = bannerFg
                                                )
                                                safety.reasons.firstOrNull()?.let { firstReason ->
                                                    Text(
                                                        text = firstReason,
                                                        fontSize = 11.sp,
                                                        color = bannerFg.copy(alpha = 0.9f),
                                                        lineHeight = 14.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                val linkColor = if (alignEnd) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.primary
                                val suspiciousLinkColor = if (alignEnd) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.error
                                val bubbleBody = remember(
                                    msg.body,
                                    highlightTerms,
                                    alignEnd,
                                    unsafeUrls,
                                    linkColor,
                                    suspiciousLinkColor
                                ) {
                                    buildInteractiveMessageText(
                                        text = msg.body,
                                        terms = highlightTerms,
                                        highlightBg = if (alignEnd) outgoingHighlightBg else incomingHighlightBg,
                                        highlightFg = if (alignEnd) outgoingHighlightFg else incomingHighlightFg,
                                        linkColor = linkColor,
                                        suspiciousLinkColor = suspiciousLinkColor,
                                        unsafeRawUrls = unsafeUrls,
                                        onUrlClick = { rawUrl ->
                                            val report = LinkSafetyAnalyzer.analyzeUrl(
                                                rawUrl = rawUrl,
                                                messageBody = msg.body,
                                                senderAddress = msg.address
                                            )
                                            if (report.riskLevel == LinkRiskLevel.SAFE && !report.isBlockedScheme) {
                                                openSafeExternalUrl(report.normalizedUrl)
                                            } else {
                                                pendingLinkReport = report
                                            }
                                        },
                                        onPhoneClick = { phone ->
                                            pendingPhoneNumber = phone
                                        }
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
                                            Icons.Outlined.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy OTP $otp", fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }

                        val msgTime = remember(msg.timestamp) { formatShortTime(msg.timestamp) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = msgTime,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (alignEnd) {
                                when (msg.deliveryStatus) {
                                    SmsDeliveryStatus.SENDING -> {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = "Sending",
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    SmsDeliveryStatus.SENT -> {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Sent",
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    SmsDeliveryStatus.DELIVERED -> {
                                        Icon(
                                            imageVector = Icons.Outlined.DoneAll,
                                            contentDescription = "Delivered",
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    SmsDeliveryStatus.FAILED -> {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onRetryMessage(msg) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ErrorOutline,
                                                    contentDescription = "Failed",
                                                    modifier = Modifier.size(12.dp),
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                                Text(
                                                    text = "Failed · Retry",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                                Icon(
                                                    imageVector = Icons.Outlined.Refresh,
                                                    contentDescription = "Retry sending",
                                                    modifier = Modifier.size(12.dp),
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                    SmsDeliveryStatus.NONE -> Unit
                                }
                            }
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

            SmsComposerBar(
                draft = draft,
                onDraftChange = { draft = it },
                placeholder = "Text message",
                activeSims = activeSims,
                selectedSimIndex = selectedSimIndex,
                onCycleSim = {
                    if (activeSims.size > 1) {
                        val nextIdx = (selectedSimIndex + 1) % activeSims.size
                        selectedSimIndex = nextIdx
                        activeSims.getOrNull(nextIdx)?.let { onSelectPreferredSim(it.subscriptionId) }
                    }
                },
                canSend = draft.isNotBlank(),
                onSend = {
                    if (draft.isNotBlank()) {
                        onSend(draft.trim(), activeSubId)
                        draft = ""
                        onSaveDraft("")
                    }
                },
                onSchedule = { delayMinutes ->
                    if (draft.isNotBlank()) {
                        onSchedule(draft.trim(), activeSubId, delayMinutes)
                        draft = ""
                        onSaveDraft("")
                    }
                }
            )
        }
    }
}
