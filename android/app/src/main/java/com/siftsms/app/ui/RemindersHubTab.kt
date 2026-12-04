package com.siftsms.app.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siftsms.app.data.ReminderType
import com.siftsms.app.data.SmsCategory
import com.siftsms.app.data.SmsRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private enum class ReminderFilterTab(val label: String) {
    UPCOMING("Upcoming"),
    BILLS("Bills"),
    TRAVEL("Travel"),
    DELIVERIES("Deliveries"),
    COMPLETED("Completed")
}

private data class ReminderMetrics(
    val activeTravelAndDeliveries: Int = 0,
    val completedCount: Int = 0,
    val upcomingCount: Int = 0,
    val billsCount: Int = 0,
    val travelCount: Int = 0,
    val deliveryCount: Int = 0
)

private val whitespaceCollapseRegex = Regex("\\s+")

private fun computeRelativeCountdown(dueDateStr: String?): String? {
    if (dueDateStr.isNullOrBlank()) return null
    val lower = dueDateStr.trim().lowercase()
    if (lower == "today" || lower == "tomorrow" || lower == "upcoming" || lower == "due soon" || lower == "in transit") {
        return null
    }
    val formats = listOf("dd-MMM-yyyy", "dd-MMM-yy", "dd MMM yyyy", "dd MMM", "dd/MM/yyyy", "dd-MM-yy", "dd-MM-yyyy")
    val nowCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    for (pattern in formats) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(dueDateStr.trim())
        }.getOrNull() ?: continue
        val target = Calendar.getInstance().apply {
            time = parsed
            if (!pattern.contains("y")) set(Calendar.YEAR, nowCal.get(Calendar.YEAR))
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val diffDays = ((target.timeInMillis - nowCal.timeInMillis) / 86_400_000L).toInt()
        return when {
            diffDays == 0 -> "Today"
            diffDays == 1 -> "Tomorrow"
            diffDays in 2..30 -> "In $diffDays days"
            diffDays in -7..-1 -> "${-diffDays}d ago"
            else -> null
        }
    }
    return null
}

@Composable
fun RemindersHubTab(
    messages: List<SmsRecord>,
    onToggleComplete: (SmsRecord) -> Unit,
    onCopyRef: (String) -> Unit,
    onOpenAddress: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(ReminderFilterTab.UPCOMING) }
    var activeDetailReminder by remember { mutableStateOf<SmsRecord?>(null) }

    val allReminders = remember(messages) {
        messages
            .filter { it.meta.reminderType != null && it.meta.detectedCategory != SmsCategory.SPAM }
            .sortedByDescending { it.timestamp }
    }

    val metrics = remember(allReminders) {
        var travelAndDeliv = 0
        var completed = 0
        var upcoming = 0
        var bills = 0
        var travel = 0
        var deliveries = 0
        for (msg in allReminders) {
            val m = msg.meta
            if (m.reminderCompleted) {
                completed++
            } else {
                upcoming++
                when (m.reminderType) {
                    ReminderType.BILL -> bills++
                    ReminderType.FLIGHT, ReminderType.TRAIN -> {
                        travel++
                        travelAndDeliv++
                    }
                    ReminderType.DELIVERY -> {
                        deliveries++
                        travelAndDeliv++
                    }
                    else -> Unit
                }
            }
        }
        ReminderMetrics(
            activeTravelAndDeliveries = travelAndDeliv,
            completedCount = completed,
            upcomingCount = upcoming,
            billsCount = bills,
            travelCount = travel,
            deliveryCount = deliveries
        )
    }

    val filtered = remember(allReminders, selectedTab) {
        allReminders.filter { msg ->
            val m = msg.meta
            when (selectedTab) {
                ReminderFilterTab.COMPLETED -> m.reminderCompleted
                ReminderFilterTab.UPCOMING -> !m.reminderCompleted
                ReminderFilterTab.BILLS -> !m.reminderCompleted && m.reminderType == ReminderType.BILL
                ReminderFilterTab.TRAVEL -> !m.reminderCompleted &&
                    (m.reminderType == ReminderType.FLIGHT || m.reminderType == ReminderType.TRAIN)
                ReminderFilterTab.DELIVERIES -> !m.reminderCompleted && m.reminderType == ReminderType.DELIVERY
            }
        }
    }

    val currency = allReminders.firstOrNull()?.meta?.txnCurrency ?: "₹"

    activeDetailReminder?.let { detailMsg ->
        when (detailMsg.meta.reminderType) {
            ReminderType.TRAIN -> TrainJourneyDetailDialog(
                msg = detailMsg,
                onDismiss = { activeDetailReminder = null },
                onCopyRef = onCopyRef,
                onOpenSms = {
                    activeDetailReminder = null
                    onOpenAddress(detailMsg.normalizedAddress)
                },
                onToggleComplete = {
                    onToggleComplete(detailMsg)
                    activeDetailReminder = null
                }
            )
            ReminderType.FLIGHT -> FlightJourneyDetailDialog(
                msg = detailMsg,
                onDismiss = { activeDetailReminder = null },
                onCopyRef = onCopyRef,
                onOpenSms = {
                    activeDetailReminder = null
                    onOpenAddress(detailMsg.normalizedAddress)
                },
                onToggleComplete = {
                    onToggleComplete(detailMsg)
                    activeDetailReminder = null
                }
            )
            else -> {
                activeDetailReminder = null
                onOpenAddress(detailMsg.normalizedAddress)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item(key = "reminders-kpi") {
            ReminderSummaryStrip(
                billsDue = metrics.billsCount,
                travelAndPkg = metrics.activeTravelAndDeliveries,
                completed = metrics.completedCount
            )
        }

        item(key = "reminders-filters") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 1.dp)
            ) {
                items(ReminderFilterTab.entries) { tab ->
                    val isSelected = selectedTab == tab
                    val count = when (tab) {
                        ReminderFilterTab.UPCOMING -> metrics.upcomingCount
                        ReminderFilterTab.BILLS -> metrics.billsCount
                        ReminderFilterTab.TRAVEL -> metrics.travelCount
                        ReminderFilterTab.DELIVERIES -> metrics.deliveryCount
                        ReminderFilterTab.COMPLETED -> metrics.completedCount
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedTab = tab },
                        modifier = Modifier.height(30.dp),
                        shape = RoundedCornerShape(9.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        ),
                        label = {
                            Text(
                                text = if (count > 0) "${tab.label} ($count)" else tab.label,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "reminders-empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "All caught up",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (selectedTab == ReminderFilterTab.COMPLETED) {
                                "Reminders you mark as paid or done will appear here."
                            } else {
                                "Upcoming bills, flights, train PNRs, and package deliveries detected from SMS appear here automatically."
                            },
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { msg ->
                SmartReminderCard(
                    msg = msg,
                    defaultCurrency = currency,
                    onCardClick = {
                        if (msg.meta.reminderType == ReminderType.TRAIN || msg.meta.reminderType == ReminderType.FLIGHT) {
                            activeDetailReminder = msg
                        } else {
                            onOpenAddress(msg.normalizedAddress)
                        }
                    },
                    onPrimaryCta = {
                        when (msg.meta.reminderType) {
                            ReminderType.TRAIN, ReminderType.FLIGHT -> activeDetailReminder = msg
                            ReminderType.BILL -> onToggleComplete(msg)
                            else -> onOpenAddress(msg.normalizedAddress)
                        }
                    },
                    onToggleComplete = { onToggleComplete(msg) },
                    onCopyRef = onCopyRef
                )
            }
        }
    }
}

@Composable
private fun ReminderSummaryStrip(
    billsDue: Int,
    travelAndPkg: Int,
    completed: Int
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReminderSummaryCell(
                label = "Bills Due",
                value = "$billsDue",
                valueColor = if (billsDue > 0) Color(0xFFB45309) else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            VerticalDivider(
                modifier = Modifier.height(26.dp),
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
            )
            ReminderSummaryCell(
                label = "Travel & Pkg",
                value = "$travelAndPkg",
                valueColor = if (travelAndPkg > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            VerticalDivider(
                modifier = Modifier.height(26.dp),
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
            )
            ReminderSummaryCell(
                label = "Done",
                value = "$completed",
                valueColor = if (completed > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ReminderSummaryCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = value,
            fontSize = 15.5.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1
        )
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SmartReminderCard(
    msg: SmsRecord,
    defaultCurrency: String,
    onCardClick: () -> Unit,
    onPrimaryCta: () -> Unit,
    onToggleComplete: () -> Unit,
    onCopyRef: (String) -> Unit
) {
    val m = msg.meta
    val type = m.reminderType ?: ReminderType.BILL
    val completed = m.reminderCompleted
    val visual = remember(type, completed) { reminderVisualStyle(type, completed) }

    val trainInfo = remember(msg.id) {
        if (type == ReminderType.TRAIN) parseTrainDetails(msg.body, m.reminderRefCode, m.reminderDueDate) else null
    }
    val flightInfo = remember(msg.id) {
        if (type == ReminderType.FLIGHT) parseFlightDetails(msg.body, m.reminderRefCode, m.reminderDueDate) else null
    }

    val cardTitle = remember(msg.id, m.reminderTitle, trainInfo, flightInfo) {
        when {
            type == ReminderType.TRAIN && trainInfo?.fromStation != null && trainInfo.toStation != null ->
                "${trainInfo.fromStation} → ${trainInfo.toStation}"
            type == ReminderType.FLIGHT && flightInfo?.fromCode != null && flightInfo.toCode != null ->
                "${flightInfo.fromCode} → ${flightInfo.toCode}"
            else -> m.reminderTitle ?: "Reminder"
        }
    }

    val cardSubtitle = remember(msg.id, msg.senderName, trainInfo, flightInfo) {
        when {
            type == ReminderType.TRAIN && trainInfo?.trainNumber != null ->
                "Train ${trainInfo.trainNumber}" + (trainInfo.travelClass?.let { " · $it" } ?: "")
            type == ReminderType.FLIGHT && flightInfo?.flightCode != null ->
                "Flight ${flightInfo.flightCode}"
            else -> msg.senderName
        }
    }

    val dueLabel = m.reminderDueDate?.takeIf { it.isNotBlank() } ?: formatShortTime(msg.timestamp)
    val countdown = remember(dueLabel) { computeRelativeCountdown(dueLabel) }
    val pnrOrRef = trainInfo?.pnr ?: flightInfo?.pnr ?: m.reminderRefCode?.takeIf { it.isNotBlank() }
    val cleanPreview = remember(msg.id, msg.body) {
        msg.body.replace(whitespaceCollapseRegex, " ").trim()
    }
    val formattedTime = remember(msg.timestamp) { formatShortTime(msg.timestamp) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCardClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: tinted circular icon badge + title/subtitle + right-aligned amount/date
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = visual.tintBg,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = visual.icon,
                                contentDescription = null,
                                tint = visual.accentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = cardTitle,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = if (completed) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = cardSubtitle,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    val hasBillAmount = type == ReminderType.BILL && m.reminderAmount != null && m.reminderAmount > 0.0
                    Text(
                        text = if (hasBillAmount) {
                            "${m.txnCurrency ?: defaultCurrency}${formatMoneyFast(m.reminderAmount!!)}"
                        } else {
                            dueLabel
                        },
                        fontSize = if (hasBillAmount) 14.sp else 12.5.sp,
                        lineHeight = 18.sp,
                        fontFamily = if (hasBillAmount) FontFamily.Monospace else FontFamily.Default,
                        fontWeight = FontWeight.SemiBold,
                        color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    val rightSub = when {
                        hasBillAmount -> countdown?.let { "$dueLabel · $it" } ?: dueLabel
                        countdown != null -> countdown
                        else -> formattedTime
                    }
                    val isUrgentCountdown = !completed && (countdown == "Today" || countdown == "Tomorrow" || countdown?.endsWith("ago") == true)
                    Text(
                        text = rightSub,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (isUrgentCountdown) FontWeight.Medium else FontWeight.Normal,
                        color = if (isUrgentCountdown) Color(0xFFB45309)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Full-width content row: either scannable PNR strip for travel, or 2-line SMS preview
            if ((type == ReminderType.TRAIN || type == ReminderType.FLIGHT) && !pnrOrRef.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onCopyRef(pnrOrRef) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "PNR",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = pnrOrRef,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy PNR",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Copy",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = cleanPreview,
                    fontSize = 12.5.sp,
                    lineHeight = 17.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Footer row: quiet sender metadata + compact tonal action button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${msg.address} · $formattedTime",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                )

                val ctaLabel = when {
                    completed -> "Done"
                    type == ReminderType.BILL -> "Mark paid"
                    type == ReminderType.FLIGHT -> "Check-in"
                    type == ReminderType.TRAIN -> "Track train"
                    else -> "View SMS"
                }
                val ctaContainer = if (completed) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                }
                val ctaContent = if (completed) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }

                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = ctaContainer,
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .clickable {
                            if (completed) onToggleComplete() else onPrimaryCta()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (completed) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = ctaContent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = ctaLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = ctaContent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private data class ReminderVisualStyle(
    val icon: ImageVector,
    val accentColor: Color,
    val tintBg: Color
)

private fun reminderVisualStyle(type: ReminderType, completed: Boolean): ReminderVisualStyle {
    if (completed) {
        return ReminderVisualStyle(
            icon = Icons.Outlined.CheckCircle,
            accentColor = Color(0xFF188038),
            tintBg = Color(0xFF188038).copy(alpha = 0.12f)
        )
    }
    return when (type) {
        ReminderType.FLIGHT -> ReminderVisualStyle(
            icon = Icons.Outlined.Flight,
            accentColor = Color(0xFF1A73E8),
            tintBg = Color(0xFF1A73E8).copy(alpha = 0.12f)
        )
        ReminderType.TRAIN -> ReminderVisualStyle(
            icon = Icons.Outlined.Train,
            accentColor = Color(0xFF4338CA),
            tintBg = Color(0xFF4338CA).copy(alpha = 0.12f)
        )
        ReminderType.DELIVERY -> ReminderVisualStyle(
            icon = Icons.Outlined.LocalShipping,
            accentColor = Color(0xFF0284C7),
            tintBg = Color(0xFF0284C7).copy(alpha = 0.12f)
        )
        ReminderType.BILL -> ReminderVisualStyle(
            icon = Icons.Outlined.NotificationsNone,
            accentColor = Color(0xFFD97706),
            tintBg = Color(0xFFD97706).copy(alpha = 0.13f)
        )
        ReminderType.APPOINTMENT -> ReminderVisualStyle(
            icon = Icons.Outlined.Event,
            accentColor = Color(0xFF0F766E),
            tintBg = Color(0xFF0F766E).copy(alpha = 0.12f)
        )
    }
}
