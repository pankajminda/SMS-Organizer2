package com.opensmsorganizer.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensmsorganizer.app.data.ReminderType
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import com.opensmsorganizer.app.data.SmsThreadSummary

private const val STANDARD_OTP_TTL_MS = 20L * 60L * 1000L // 20 minutes
private const val DELIVERY_OTP_TTL_MS = 12L * 60L * 60L * 1000L // 12 hours for courier/parcel PINs
private val DELIVERY_OTP_HINT_REGEX = Regex(
    "\\b(delivery|deliver|parcel|courier|shipment|order\\s+pin|pickup|out\\s+for\\s+delivery|agent|partner)\\b",
    RegexOption.IGNORE_CASE
)

private val QUICK_SEARCH_LINK_REGEX = Regex("(https?://|www\\.)", RegexOption.IGNORE_CASE)

internal enum class QuickSearchFilter(val label: String) {
    OTP("OTPs"),
    LINKS("Links"),
    BILLS("Bills"),
    STARRED("Starred"),
    UNREAD("Unread")
}

internal fun matchesQuickSearchFilter(msg: SmsRecord, filter: QuickSearchFilter): Boolean {
    return when (filter) {
        QuickSearchFilter.OTP -> !msg.meta.otpCode.isNullOrBlank()
        QuickSearchFilter.LINKS -> QUICK_SEARCH_LINK_REGEX.containsMatchIn(msg.body)
        QuickSearchFilter.BILLS -> msg.meta.reminderType == ReminderType.BILL
        QuickSearchFilter.STARRED -> msg.meta.starred
        QuickSearchFilter.UNREAD -> !msg.isOutgoing && !msg.read
    }
}

private data class SearchableThreadItem(
    val thread: SmsThreadSummary,
    val previewBody: String,
    val displayTimestamp: Long,
    val isDraftPreview: Boolean = false
)

@Composable
private fun CompactSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    hasActiveQuickFilters: Boolean,
    showQuickFilters: Boolean,
    onToggleQuickFiltersBar: () -> Unit,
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
                imageVector = Icons.Outlined.Search,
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
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear search",
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onToggleQuickFiltersBar,
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FilterList,
                    contentDescription = "Search filters",
                    modifier = Modifier.size(16.dp),
                    tint = if (hasActiveQuickFilters || showQuickFilters) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CompactUnreadToggle(
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "unreadTrackColor"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 16.dp else 2.dp,
        label = "unreadThumbOffset"
    )

    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(19.dp))
            .clickable(role = Role.Switch, onClick = onToggle)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Unread",
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            color = if (checked) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(20.dp)
                .clip(CircleShape)
                .background(trackColor),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun InboxTab(
    threads: List<SmsThreadSummary>,
    allMessages: List<SmsRecord>,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    unreadOnly: Boolean,
    onToggleUnreadOnly: () -> Unit,
    activeQuickFilters: Set<QuickSearchFilter>,
    onToggleQuickFilter: (QuickSearchFilter) -> Unit,
    listState: LazyListState,
    isLoading: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    selectedAddresses: Set<String>,
    onToggleSelect: (SmsThreadSummary) -> Unit,
    onToggleRead: (SmsThreadSummary) -> Unit,
    onToggleArchive: (SmsThreadSummary) -> Unit,
    onOpenThread: (SmsThreadSummary) -> Unit,
    onCopyOtp: (String) -> Unit
) {
    val filters = remember { listOf("ALL", "PERSONAL", "TRANSACTIONS", "PROMOTIONS", "STARRED", "ARCHIVED", "SPAM") }
    var showQuickFiltersRow by remember { mutableStateOf(false) }
    val searchTerms = remember(query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) emptyList()
        else trimmed.split(SEARCH_SPLIT_REGEX).filter { it.isNotBlank() }
    }
    val hasSearchOrQuickFilter = searchTerms.isNotEmpty() || activeQuickFilters.isNotEmpty()
    val messagesByThread = remember(allMessages, hasSearchOrQuickFilter) {
        if (!hasSearchOrQuickFilter) emptyMap() else allMessages.groupBy { it.normalizedAddress }
    }

    val filtered = remember(threads, messagesByThread, selectedFilter, unreadOnly, searchTerms, activeQuickFilters) {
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

            if (!hasSearchOrQuickFilter) {
                val hasDraft = t.draftText.isNotBlank()
                return@mapNotNull SearchableThreadItem(
                    thread = t,
                    previewBody = if (hasDraft) t.draftText else t.lastMessage.body,
                    displayTimestamp = t.lastMessage.timestamp,
                    isDraftPreview = hasDraft
                )
            }

            val threadMsgs = (messagesByThread[t.normalizedAddress] ?: listOf(t.lastMessage))
                .sortedByDescending { it.timestamp }

            val filterQualified = if (activeQuickFilters.isEmpty()) {
                threadMsgs
            } else {
                threadMsgs.filter { msg ->
                    activeQuickFilters.all { qf -> matchesQuickSearchFilter(msg, qf) }
                }
            }
            if (activeQuickFilters.isNotEmpty() && filterQualified.isEmpty()) {
                return@mapNotNull null
            }

            if (searchTerms.isEmpty()) {
                val top = filterQualified.first()
                return@mapNotNull SearchableThreadItem(
                    thread = t,
                    previewBody = top.body,
                    displayTimestamp = top.timestamp
                )
            }

            val matchedMsg = filterQualified.firstOrNull { msg ->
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
                val top = filterQualified.first()
                SearchableThreadItem(
                    thread = t,
                    previewBody = top.body,
                    displayTimestamp = top.timestamp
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
                hasActiveQuickFilters = activeQuickFilters.isNotEmpty(),
                showQuickFilters = showQuickFiltersRow,
                onToggleQuickFiltersBar = { showQuickFiltersRow = !showQuickFiltersRow },
                modifier = Modifier.weight(1f)
            )
            CompactUnreadToggle(
                checked = unreadOnly,
                onToggle = onToggleUnreadOnly
            )
        }

        if (showQuickFiltersRow || query.isNotEmpty() || activeQuickFilters.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(QuickSearchFilter.entries) { qf ->
                    val active = qf in activeQuickFilters
                    FilterChip(
                        selected = active,
                        onClick = { onToggleQuickFilter(qf) },
                        modifier = Modifier.height(29.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = active,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = Color.Transparent
                        ),
                        label = {
                            Text(
                                text = qf.label,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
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
                    onClick = { onSelectFilter(f) },
                    modifier = Modifier.height(31.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        containerColor = MaterialTheme.colorScheme.background,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = Color.Transparent
                    ),
                    label = {
                        Text(
                            text = f.lowercase().replaceFirstChar { it.uppercase() },
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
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
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                items(filtered, key = { it.thread.normalizedAddress }) { item ->
                    val thread = item.thread
                    val currentThread by rememberUpdatedState(thread)
                    val isSelected = thread.normalizedAddress in selectedAddresses
                    val formattedTime = remember(item.displayTimestamp) {
                        formatShortTime(item.displayTimestamp)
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
                        enableDismissFromStartToEnd = !isSelectionMode,
                        enableDismissFromEndToStart = !isSelectionMode,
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
                                                imageVector = if (thread.unreadCount > 0) Icons.Outlined.MarkEmailRead
                                                else Icons.Outlined.MarkEmailUnread,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Text(
                                                text = if (thread.unreadCount > 0) "Mark Read" else "Mark Unread",
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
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
                                                fontWeight = FontWeight.Medium
                                            )
                                            Icon(
                                                imageVector = if (thread.archived) Icons.Outlined.Unarchive
                                                else Icons.Outlined.Archive,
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
                                ContactAvatar(
                                    displayName = thread.displayName,
                                    photoUri = thread.photoUri,
                                    isSelected = isSelected,
                                    size = 40.dp,
                                    modifier = Modifier.padding(top = 2.dp),
                                    onClick = { onToggleSelect(thread) }
                                )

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
                                                fontWeight = if (thread.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                                                color = if (thread.unreadCount > 0) MaterialTheme.colorScheme.onSurface
                                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (thread.pinned) {
                                                Spacer(Modifier.width(5.dp))
                                                Icon(
                                                    Icons.Outlined.PushPin,
                                                    contentDescription = "Pinned",
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            if (thread.muted) {
                                                Spacer(Modifier.width(4.dp))
                                                Icon(
                                                    Icons.Outlined.NotificationsOff,
                                                    contentDescription = "Muted",
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = formattedTime,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Normal,
                                            color = if (thread.unreadCount > 0) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(Modifier.height(2.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (item.isDraftPreview) {
                                            Text(
                                                text = "Draft: ",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.error,
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = highlightedBody,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Normal,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (thread.unreadCount > 0) {
                                            Spacer(Modifier.width(8.dp))
                                            UnreadCountBadge(count = thread.unreadCount)
                                        }
                                    }

                                    val latestMsg = thread.lastMessage
                                    val latestOtp = latestMsg.meta.otpCode
                                    val isDeliveryOtp = latestOtp != null && (
                                        latestMsg.meta.reminderType == ReminderType.DELIVERY ||
                                            DELIVERY_OTP_HINT_REGEX.containsMatchIn(latestMsg.body)
                                        )
                                    val otpTtlMs = if (isDeliveryOtp) DELIVERY_OTP_TTL_MS else STANDARD_OTP_TTL_MS
                                    val otpAgeMs = System.currentTimeMillis() - latestMsg.timestamp
                                    if (latestOtp != null && otpAgeMs >= -5L * 60L * 1000L && otpAgeMs <= otpTtlMs) {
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
                                                    Icons.Outlined.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = "Copy OTP $latestOtp",
                                                    fontSize = 12.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Medium,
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
}
