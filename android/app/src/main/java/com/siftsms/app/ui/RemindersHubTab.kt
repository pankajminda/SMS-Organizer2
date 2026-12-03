package com.siftsms.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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

private enum class ReminderFilterTab(val label: String) {
    UPCOMING("Upcoming"),
    BILLS("Bills"),
    TRAVEL("Travel"),
    DELIVERIES("Deliveries"),
    COMPLETED("Completed")
}

private data class ReminderMetrics(
    val pendingBillsTotal: Double = 0.0,
    val activeTravelAndDeliveries: Int = 0,
    val completedCount: Int = 0,
    val upcomingCount: Int = 0,
    val billsCount: Int = 0,
    val travelCount: Int = 0,
    val deliveryCount: Int = 0
)

@Composable
fun RemindersHubTab(
    messages: List<SmsRecord>,
    onToggleComplete: (SmsRecord) -> Unit,
    onCopyRef: (String) -> Unit,
    onOpenAddress: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(ReminderFilterTab.UPCOMING) }

    val allReminders = remember(messages) {
        messages
            .filter { it.meta.reminderType != null && it.meta.detectedCategory != SmsCategory.SPAM }
            .sortedByDescending { it.timestamp }
    }

    val metrics = remember(allReminders) {
        var billsTotal = 0.0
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
                    ReminderType.BILL -> {
                        bills++
                        billsTotal += m.reminderAmount ?: 0.0
                    }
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
            pendingBillsTotal = billsTotal,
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Compact 3-Metric Summary Strip
        item(key = "reminders-kpi") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReminderStatCard(
                    label = "Bills Due",
                    value = "$currency${formatMoneyFast(metrics.pendingBillsTotal)}",
                    valueColor = Color(0xFFB45309),
                    modifier = Modifier.weight(1.2f)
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
                    modifier = Modifier.weight(0.85f)
                )
            }
        }

        // 2. Category Filter Chips
        item(key = "reminders-filters") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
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

        // 3. Empty State or Polished Reminder Cards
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
                                    imageVector = Icons.Filled.CheckCircle,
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
                ReminderCardItem(
                    msg = msg,
                    defaultCurrency = currency,
                    onToggleComplete = { onToggleComplete(msg) },
                    onCopyRef = onCopyRef,
                    onOpenSms = { onOpenAddress(msg.normalizedAddress) }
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
private fun ReminderCardItem(
    msg: SmsRecord,
    defaultCurrency: String,
    onToggleComplete: () -> Unit,
    onCopyRef: (String) -> Unit,
    onOpenSms: () -> Unit
) {
    val m = msg.meta
    val type = m.reminderType ?: ReminderType.BILL
    val completed = m.reminderCompleted
    val visual = remember(type, completed) { reminderVisualStyle(type, completed) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Subtle category color accent bar
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(visual.accentColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: Icon tile + Title/Sender + Optional Amount
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = visual.tintBg,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = visual.icon,
                                contentDescription = null,
                                tint = visual.accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    val formattedTime = remember(msg.timestamp) { formatShortTime(msg.timestamp) }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = m.reminderTitle ?: "Reminder",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (completed) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${msg.senderName} · $formattedTime",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    m.reminderAmount?.takeIf { it > 0.0 }?.let { amt ->
                        Text(
                            text = "${m.txnCurrency ?: defaultCurrency}${formatMoneyFast(amt)}",
                            fontSize = 16.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Clean metadata pill bar (Due date + PNR/Order Ref)
                val dueLabel = m.reminderDueDate?.takeIf { it.isNotBlank() }
                val refCode = m.reminderRefCode?.takeIf { it.isNotBlank() }
                if (dueLabel != null || refCode != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = visual.accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            if (dueLabel != null) {
                                Text(
                                    text = dueLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = visual.accentColor
                                )
                            }
                            if (dueLabel != null && refCode != null) {
                                Text(
                                    text = "·",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (refCode != null) {
                                Text(
                                    text = refCode,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 2-line SMS context preview
                Text(
                    text = msg.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (refCode != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onCopyRef(refCode) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Copy Ref",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenSms() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Forum,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "View SMS",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Primary Completion CTA
                    val doneGreen = Color(0xFF059669)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (completed) doneGreen.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleComplete() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = if (completed) doneGreen else MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = when {
                                    completed -> "Completed"
                                    type == ReminderType.BILL -> "Mark Paid"
                                    else -> "Mark Done"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (completed) doneGreen else MaterialTheme.colorScheme.onPrimary
                            )
                        }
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
            icon = Icons.Filled.CheckCircle,
            accentColor = Color(0xFF059669),
            tintBg = Color(0xFF059669).copy(alpha = 0.13f)
        )
    }
    return when (type) {
        ReminderType.FLIGHT -> ReminderVisualStyle(
            icon = Icons.Filled.Flight,
            accentColor = Color(0xFF2563EB),
            tintBg = Color(0xFF2563EB).copy(alpha = 0.12f)
        )
        ReminderType.TRAIN -> ReminderVisualStyle(
            icon = Icons.Filled.Train,
            accentColor = Color(0xFF4338CA),
            tintBg = Color(0xFF4338CA).copy(alpha = 0.12f)
        )
        ReminderType.DELIVERY -> ReminderVisualStyle(
            icon = Icons.Filled.LocalShipping,
            accentColor = Color(0xFF0284C7),
            tintBg = Color(0xFF0284C7).copy(alpha = 0.12f)
        )
        ReminderType.BILL -> ReminderVisualStyle(
            icon = Icons.Filled.ReceiptLong,
            accentColor = Color(0xFFD97706),
            tintBg = Color(0xFFD97706).copy(alpha = 0.13f)
        )
        ReminderType.APPOINTMENT -> ReminderVisualStyle(
            icon = Icons.Filled.Event,
            accentColor = Color(0xFF0F766E),
            tintBg = Color(0xFF0F766E).copy(alpha = 0.12f)
        )
    }
}
