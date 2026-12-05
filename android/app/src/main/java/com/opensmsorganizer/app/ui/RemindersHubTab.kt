package com.opensmsorganizer.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensmsorganizer.app.data.ReminderType
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ReminderFilterTab(val label: String) {
    UPCOMING("Upcoming"),
    BILLS("Bills"),
    ORDERS("Orders"),
    TRAVEL("Travel"),
    PAST("Past")
}

private data class ReminderMetrics(
    val upcomingCount: Int = 0,
    val billsCount: Int = 0,
    val ordersCount: Int = 0,
    val travelCount: Int = 0,
    val pastCount: Int = 0
)

private val whitespaceCollapseRegex = Regex("\\s+")
private val orderDeliveredRegex = Regex("\\b(delivered|completed|picked\\s+up)\\b", RegexOption.IGNORE_CASE)
private val orderReturnRegex = Regex("\\b(return|pickup|refund)\\b", RegexOption.IGNORE_CASE)
private val orderOutRegex = Regex("\\b(out\\s+for\\s+delivery|arriving\\s+today|shipped|dispatched)\\b", RegexOption.IGNORE_CASE)

private fun formatMonthSectionHeader(timestampMillis: Long): String {
    return SimpleDateFormat("MMMM, yyyy", Locale.US)
        .format(Date(timestampMillis))
        .uppercase(Locale.US)
}

private fun formatShortDayMonth(timestampMillis: Long): String {
    return SimpleDateFormat("dd MMM", Locale.US).format(Date(timestampMillis))
}

private fun formatFullDayMonthYear(timestampMillis: Long): String {
    return SimpleDateFormat("dd MMM, yyyy", Locale.US).format(Date(timestampMillis))
}

private fun inferDeliveryStatus(msg: SmsRecord): String {
    if (msg.meta.reminderCompleted || orderDeliveredRegex.containsMatchIn(msg.body)) return "Delivered"
    if (orderReturnRegex.containsMatchIn(msg.body)) return "Return Pickup Scheduled"
    if (orderOutRegex.containsMatchIn(msg.body)) return "Out for Delivery"
    return msg.meta.reminderDueDate?.takeIf { it.isNotBlank() }?.let { "Arriving $it" } ?: "In Transit"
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
        var upcoming = 0
        var bills = 0
        var orders = 0
        var travel = 0
        var past = 0
        for (msg in allReminders) {
            val m = msg.meta
            if (m.reminderCompleted) {
                past++
            } else {
                upcoming++
                when (m.reminderType) {
                    ReminderType.BILL -> bills++
                    ReminderType.DELIVERY -> orders++
                    ReminderType.FLIGHT, ReminderType.TRAIN -> travel++
                    else -> Unit
                }
            }
        }
        ReminderMetrics(
            upcomingCount = upcoming,
            billsCount = bills,
            ordersCount = orders,
            travelCount = travel,
            pastCount = past
        )
    }

    val filtered = remember(allReminders, selectedTab) {
        allReminders.filter { msg ->
            val m = msg.meta
            when (selectedTab) {
                ReminderFilterTab.PAST -> m.reminderCompleted
                ReminderFilterTab.UPCOMING -> !m.reminderCompleted
                ReminderFilterTab.BILLS -> !m.reminderCompleted && m.reminderType == ReminderType.BILL
                ReminderFilterTab.ORDERS -> !m.reminderCompleted && m.reminderType == ReminderType.DELIVERY
                ReminderFilterTab.TRAVEL -> !m.reminderCompleted &&
                    (m.reminderType == ReminderType.FLIGHT || m.reminderType == ReminderType.TRAIN)
            }
        }
    }

    val groupedByMonth = remember(filtered) {
        val map = LinkedHashMap<String, MutableList<SmsRecord>>()
        filtered.forEach { msg ->
            val header = formatMonthSectionHeader(msg.timestamp)
            map.getOrPut(header) { mutableListOf() }.add(msg)
        }
        map.entries.map { it.key to it.value.toList() }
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
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Tonal Filter Pills (Upcoming, Bills, Orders, Travel, Past)
        item(key = "reminders-filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ReminderFilterTab.entries) { tab ->
                    val isSelected = selectedTab == tab
                    val count = when (tab) {
                        ReminderFilterTab.UPCOMING -> metrics.upcomingCount
                        ReminderFilterTab.BILLS -> metrics.billsCount
                        ReminderFilterTab.ORDERS -> metrics.ordersCount
                        ReminderFilterTab.TRAVEL -> metrics.travelCount
                        ReminderFilterTab.PAST -> metrics.pastCount
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedTab = tab },
                        modifier = Modifier.height(31.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                            selectedBorderColor = Color.Transparent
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
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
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
                            text = if (selectedTab == ReminderFilterTab.PAST) {
                                "No past reminders yet"
                            } else {
                                "You do not have any upcoming reminders"
                            },
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Powered by SMS updates. Upcoming bills, orders, flights, and train PNRs stay strictly on your device.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            groupedByMonth.forEach { (monthHeader, monthItems) ->
                item(key = "month-$monthHeader") {
                    Text(
                        text = monthHeader,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 1.dp)
                    )
                }

                items(monthItems, key = { it.id }) { msg ->
                    if (msg.meta.reminderType == ReminderType.DELIVERY) {
                        OrderSplitCard(
                            msg = msg,
                            onOpenSms = { onOpenAddress(msg.normalizedAddress) }
                        )
                    } else {
                        BillOrTravelSplitCard(
                            msg = msg,
                            defaultCurrency = currency,
                            onCardClick = {
                                if (msg.meta.reminderType == ReminderType.TRAIN || msg.meta.reminderType == ReminderType.FLIGHT) {
                                    activeDetailReminder = msg
                                } else {
                                    onOpenAddress(msg.normalizedAddress)
                                }
                            },
                            onOpenSms = { onOpenAddress(msg.normalizedAddress) },
                            onToggleComplete = { onToggleComplete(msg) },
                            onCopyRef = onCopyRef
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderSplitCard(
    msg: SmsRecord,
    onOpenSms: () -> Unit
) {
    val m = msg.meta
    val brandTitle = remember(msg.id, msg.senderName, m.reminderTitle) {
        msg.senderName.takeIf { it.isNotBlank() } ?: m.reminderTitle ?: "Order Update"
    }
    val itemSummary = remember(msg.id, m.reminderRefCode, m.reminderTitle, msg.body) {
        when {
            !m.reminderRefCode.isNullOrBlank() -> "Order #${m.reminderRefCode}"
            !m.reminderTitle.isNullOrBlank() && !m.reminderTitle.equals(brandTitle, ignoreCase = true) -> m.reminderTitle
            else -> msg.body.replace(whitespaceCollapseRegex, " ").trim()
        }
    }
    val statusText = remember(msg.id, m.reminderCompleted, m.reminderDueDate, msg.body) {
        inferDeliveryStatus(msg)
    }
    val updatedLabel = remember(msg.timestamp) {
        "Last updated on ${formatShortDayMonth(msg.timestamp)}"
    }
    val bagAmber = Color(0xFFE69B19)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onOpenSms() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Brand Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ShoppingBag,
                    contentDescription = null,
                    tint = bagAmber,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = brandTitle,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            // Split Order Body: Order # + Track pill on left, Status + Date + Chevron on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = itemSummary,
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier
                            .height(27.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenSms() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Track",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = statusText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (statusText == "Delivered") MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = updatedLabel,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(Modifier.width(4.dp))

                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun BillOrTravelSplitCard(
    msg: SmsRecord,
    defaultCurrency: String,
    onCardClick: () -> Unit,
    onOpenSms: () -> Unit,
    onToggleComplete: () -> Unit,
    onCopyRef: (String) -> Unit
) {
    val m = msg.meta
    val type = m.reminderType ?: ReminderType.BILL
    val completed = m.reminderCompleted
    var showOverflow by remember { mutableStateOf(false) }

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
            else -> m.reminderTitle ?: msg.senderName
        }
    }

    val cardSubtitle = remember(msg.id, msg.senderName, m.txnAccountMask, trainInfo, flightInfo) {
        when {
            type == ReminderType.TRAIN && trainInfo?.trainNumber != null ->
                "Train ${trainInfo.trainNumber}" + (trainInfo.travelClass?.let { " · $it" } ?: "")
            type == ReminderType.FLIGHT && flightInfo?.flightCode != null ->
                "Flight ${flightInfo.flightCode}"
            !m.txnAccountMask.isNullOrBlank() && m.txnAccountMask != "••0000" ->
                m.txnAccountMask.replace("••", "XX")
            else -> msg.senderName
        }
    }

    val pnrOrRef = trainInfo?.pnr ?: flightInfo?.pnr ?: m.reminderRefCode?.takeIf { it.isNotBlank() }
    val hasBillAmount = type == ReminderType.BILL && m.reminderAmount != null && m.reminderAmount > 0.0
    val dueDateText = remember(m.reminderDueDate, msg.timestamp) {
        m.reminderDueDate?.takeIf { it.isNotBlank() } ?: formatFullDayMonthYear(msg.timestamp)
    }

    val leadingIcon: ImageVector = when (type) {
        ReminderType.BILL -> Icons.Outlined.CreditCard
        ReminderType.FLIGHT -> Icons.Outlined.Flight
        ReminderType.TRAIN -> Icons.Outlined.Train
        else -> Icons.Outlined.Event
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCardClick() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Summary Zone: icon + Title/Subtitle on left, Amount + Date on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = cardTitle,
                            fontSize = 14.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Medium,
                            textDecoration = if (completed) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = cardSubtitle,
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (hasBillAmount) {
                        Text(
                            text = "${m.txnCurrency ?: defaultCurrency} ${formatMoneyFast(m.reminderAmount!!)}",
                            fontSize = 14.5.sp,
                            lineHeight = 19.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = dueDateText,
                        fontSize = if (hasBillAmount) 12.sp else 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (hasBillAmount) FontWeight.Normal else FontWeight.Medium,
                        color = if (hasBillAmount) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            // Bottom Action Footer Strip: Tonal Action Pill on left + Overflow menu on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val isTravelWithPnr = (type == ReminderType.TRAIN || type == ReminderType.FLIGHT) && !pnrOrRef.isNullOrBlank()
                val pillLabel = when {
                    completed -> if (type == ReminderType.BILL) "Paid" else "Done"
                    isTravelWithPnr -> "Copy PNR $pnrOrRef"
                    type == ReminderType.BILL -> "Mark paid"
                    type == ReminderType.FLIGHT -> "Check-in"
                    type == ReminderType.TRAIN -> "Track train"
                    else -> "View SMS"
                }
                val pillBg = if (completed) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                }
                val pillFg = if (completed) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = pillBg,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            when {
                                completed -> onToggleComplete()
                                isTravelWithPnr -> onCopyRef(pnrOrRef!!)
                                type == ReminderType.BILL -> onToggleComplete()
                                type == ReminderType.FLIGHT || type == ReminderType.TRAIN -> onCardClick()
                                else -> onOpenSms()
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (completed) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = pillFg,
                                modifier = Modifier.size(13.dp)
                            )
                        } else if (isTravelWithPnr) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = pillFg,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = pillLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = if (isTravelWithPnr && !completed) FontFamily.Monospace else FontFamily.Default,
                            color = pillFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { showOverflow = true },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Reminder options",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflow,
                        onDismissRequest = { showOverflow = false }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (completed) "Move to Upcoming"
                                    else if (type == ReminderType.BILL) "Mark as Paid"
                                    else "Mark as Done"
                                )
                            },
                            onClick = {
                                showOverflow = false
                                onToggleComplete()
                            }
                        )
                        if (!pnrOrRef.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text("Copy PNR / Ref") },
                                onClick = {
                                    showOverflow = false
                                    onCopyRef(pnrOrRef)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("View original SMS") },
                            onClick = {
                                showOverflow = false
                                onOpenSms()
                            }
                        )
                    }
                }
            }
        }
    }
}
