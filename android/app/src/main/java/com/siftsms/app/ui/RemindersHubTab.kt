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
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "reminders-kpi") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReminderStatCard(
                    label = "Bills Due",
                    value = "${metrics.billsCount}",
                    valueColor = Color(0xFFB45309),
                    modifier = Modifier.weight(1f)
                )
                ReminderStatCard(
                    label = "Travel & Pkg",
                    value = "${metrics.activeTravelAndDeliveries}",
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                ReminderStatCard(
                    label = "Done",
                    value = "${metrics.completedCount}",
                    valueColor = Color(0xFF059669),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "reminders-filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        modifier = Modifier.height(32.dp),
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
                                text = if (count > 0) "${tab.label} ($count)" else tab.label,
                                fontSize = 12.sp,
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
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Text(
                            text = "All caught up",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (selectedTab == ReminderFilterTab.COMPLETED) {
                                "Reminders you mark as paid or done will appear here."
                            } else {
                                "Upcoming bills, flights, train PNRs, and package deliveries extracted from your SMS will show up here automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun ReminderStatCard(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = value,
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
                "${trainInfo.fromStation} - ${trainInfo.toStation}"
            type == ReminderType.FLIGHT && flightInfo?.fromCode != null && flightInfo.toCode != null ->
                "${flightInfo.fromCode} - ${flightInfo.toCode}"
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onCardClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = null,
                        tint = visual.accentColor,
                        modifier = Modifier.padding(top = 2.dp).size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = cardTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (completed) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = cardSubtitle,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val hasBillAmount = type == ReminderType.BILL && m.reminderAmount != null && m.reminderAmount > 0.0
                    Text(
                        text = if (hasBillAmount) {
                            "${m.txnCurrency ?: defaultCurrency}${formatMoneyFast(m.reminderAmount!!)}"
                        } else {
                            dueLabel
                        },
                        fontSize = 14.sp,
                        fontFamily = if (hasBillAmount) FontFamily.Monospace else FontFamily.Default,
                        fontWeight = if (hasBillAmount) FontWeight.Medium else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    val rightSub = when {
                        hasBillAmount -> countdown?.let { "$dueLabel · $it" } ?: dueLabel
                        countdown != null -> countdown
                        else -> formatShortTime(msg.timestamp)
                    }
                    Text(
                        text = rightSub,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if ((type == ReminderType.TRAIN || type == ReminderType.FLIGHT) && !pnrOrRef.isNullOrBlank()) {
                        Text(
                            text = "PNR",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onCopyRef(pnrOrRef) }
                        ) {
                            Text(
                                text = pnrOrRef,
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy PNR",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    } else {
                        Text(
                            text = msg.address,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = msg.body.replace('\n', ' '),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val ctaLabel = when {
                    completed -> "Done"
                    type == ReminderType.BILL -> "Mark Paid"
                    type == ReminderType.FLIGHT -> "Check-in"
                    type == ReminderType.TRAIN -> "Track Train"
                    else -> "View SMS"
                }
                val doneGreen = Color(0xFF059669)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (completed) doneGreen.copy(alpha = 0.12f) else Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (completed) doneGreen else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            if (completed) onToggleComplete() else onPrimaryCta()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (completed) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = doneGreen,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = ctaLabel,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (completed) doneGreen else MaterialTheme.colorScheme.primary,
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
            accentColor = Color(0xFF059669),
            tintBg = Color(0xFF059669).copy(alpha = 0.13f)
        )
    }
    return when (type) {
        ReminderType.FLIGHT -> ReminderVisualStyle(
            icon = Icons.Outlined.Flight,
            accentColor = Color(0xFF2563EB),
            tintBg = Color(0xFF2563EB).copy(alpha = 0.12f)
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
