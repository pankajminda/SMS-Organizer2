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
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val RECENTLY_UPDATED_WINDOW_MS = 72L * 60L * 60L * 1000L // 3 days
private val CARD_BALANCE_HINT_REGEX = Regex(
    "\\b(debit\\s*card|credit\\s*card|atm\\s*card|card\\s*(?:no\\.?|ending|xx|\\*+))\\b",
    RegexOption.IGNORE_CASE
)

private enum class FinanceFilter(val label: String) {
    ALL("All"),
    UPI("UPI"),
    BILLS("Bills"),
    SHOPPING("Shopping"),
    FOOD("Food"),
    TRAVEL("Travel"),
    CREDITS("Credits"),
    OTHER("Other")
}

private data class AccountBalanceItem(
    val key: String,
    val title: String,
    val balance: Double,
    val currency: String,
    val updatedAt: Long,
    val normalizedAddress: String,
    val isCardOrWallet: Boolean
)

private fun formatBalanceDate(timestampMillis: Long): String {
    val formatter = SimpleDateFormat("dd MMMM yy", Locale.US)
    return "Avbl bal on ${formatter.format(Date(timestampMillis))}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancePassbookTab(
    messages: List<SmsRecord>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenAddress: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(FinanceFilter.ALL) }
    var showBalance by rememberSaveable { mutableStateOf(false) }

    val allNonSpam = remember(messages) {
        messages.filter { it.meta.detectedCategory != SmsCategory.SPAM }
    }

    val allTxns = remember(allNonSpam) {
        allNonSpam
            .filter { it.meta.txnAmount != null && it.meta.txnAmount > 0.0 }
            .sortedByDescending { it.timestamp }
    }

    // Deduplicated latest balance entries grouped into Bank Accounts vs Cards & Wallets
    val allBalanceItems = remember(allNonSpam) {
        val map = LinkedHashMap<String, AccountBalanceItem>()
        allNonSpam
            .filter { it.meta.txnBalance != null }
            .sortedByDescending { it.timestamp }
            .forEach { msg ->
                val bank = msg.meta.txnBankName?.takeIf { it.isNotBlank() } ?: msg.senderName
                val rawMask = msg.meta.txnAccountMask?.takeIf { it.isNotBlank() && it != "••0000" } ?: ""
                val isWallet = bank.contains("wallet", true) ||
                    rawMask.equals("Wallet", true) ||
                    msg.meta.txnMethod.equals("Wallet", true) ||
                    msg.body.contains("wallet", true)
                val isCard = msg.meta.txnMethod?.contains("card", true) == true ||
                    CARD_BALANCE_HINT_REGEX.containsMatchIn(msg.body)
                val displayMask = when {
                    rawMask.isNotBlank() -> rawMask.replace("••", "XX")
                    isWallet -> "Wallet"
                    else -> ""
                }
                val title = if (displayMask.isNotBlank() && !bank.contains(displayMask, ignoreCase = true)) {
                    "$bank $displayMask"
                } else {
                    bank
                }
                val key = "${bank.lowercase(Locale.ROOT)}|${displayMask.lowercase(Locale.ROOT)}|${isCard || isWallet}"
                if (!map.containsKey(key)) {
                    map[key] = AccountBalanceItem(
                        key = key,
                        title = title,
                        balance = msg.meta.txnBalance!!,
                        currency = msg.meta.txnCurrency ?: "₹",
                        updatedAt = msg.timestamp,
                        normalizedAddress = msg.normalizedAddress,
                        isCardOrWallet = isCard || isWallet
                    )
                }
            }
        map.values.toList()
    }

    val bankAccounts = remember(allBalanceItems) {
        allBalanceItems.filter { !it.isCardOrWallet }
    }
    val cardsAndWallets = remember(allBalanceItems) {
        allBalanceItems.filter { it.isCardOrWallet }
    }

    val nowMillis = remember(messages.size) { System.currentTimeMillis() }
    val hasAnyRecentUpdate = remember(allBalanceItems, nowMillis) {
        allBalanceItems.any { nowMillis - it.updatedAt <= RECENTLY_UPDATED_WINDOW_MS }
    }

    val currency = allTxns.firstOrNull()?.meta?.txnCurrency
        ?: allBalanceItems.firstOrNull()?.currency
        ?: "₹"

    val filteredTxns = remember(allTxns, selectedFilter) {
        allTxns.filter { msg -> matchesFinanceFilter(msg, selectedFilter) }
    }
    val selectedCategoryTotal = remember(filteredTxns, selectedFilter, currency) {
        if (selectedFilter == FinanceFilter.ALL) 0.0
        else filteredTxns
            .filter { (it.meta.txnCurrency ?: currency) == currency }
            .sumOf { it.meta.txnAmount ?: 0.0 }
    }

    val creditColor = Color(0xFF188038)
    val debitAccent = Color(0xFFD93025)
    val recentDotColor = Color(0xFFEF6C6C)

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        // 1. SMS Organizer-style Disclaimer + "Show balance" Privacy Toggle Bar
        item(key = "finance-privacy-bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Balance powered from SMS,\nactual may vary",
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Show balance",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = showBalance,
                        onCheckedChange = { showBalance = it },
                        modifier = Modifier
                            .height(28.dp)
                            .scale(0.82f),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            uncheckedTrackColor = MaterialTheme.colorScheme.outlineVariant,
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }
            }
        }

        // 2. Grouped ACCOUNTS Card
        if (bankAccounts.isNotEmpty()) {
            item(key = "accounts-group") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FinanceGroupHeader(
                        icon = Icons.Outlined.AccountBalance,
                        title = "ACCOUNTS",
                        trailingContent = if (hasAnyRecentUpdate) {
                            {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.5.dp)
                                            .background(recentDotColor, CircleShape)
                                    )
                                    Text(
                                        text = "Recently updated",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else null
                    )

                    GroupedWhiteCard {
                        bankAccounts.forEachIndexed { idx, item ->
                            val isRecent = nowMillis - item.updatedAt <= RECENTLY_UPDATED_WINDOW_MS
                            AccountBalanceRow(
                                item = item,
                                showBalance = showBalance,
                                isRecent = isRecent,
                                recentDotColor = recentDotColor,
                                onClick = { onOpenAddress(item.normalizedAddress) }
                            )
                            if (idx < bankAccounts.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Grouped DEBIT CARDS & WALLETS Card
        if (cardsAndWallets.isNotEmpty()) {
            item(key = "cards-group") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FinanceGroupHeader(
                        icon = Icons.Outlined.CreditCard,
                        title = "CARDS & WALLETS",
                        trailingContent = if (bankAccounts.isEmpty() && hasAnyRecentUpdate) {
                            {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.5.dp)
                                            .background(recentDotColor, CircleShape)
                                    )
                                    Text(
                                        text = "Recently updated",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else null
                    )

                    GroupedWhiteCard {
                        cardsAndWallets.forEachIndexed { idx, item ->
                            val isRecent = nowMillis - item.updatedAt <= RECENTLY_UPDATED_WINDOW_MS
                            AccountBalanceRow(
                                item = item,
                                showBalance = showBalance,
                                isRecent = isRecent,
                                recentDotColor = recentDotColor,
                                onClick = { onOpenAddress(item.normalizedAddress) }
                            )
                            if (idx < cardsAndWallets.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. TRANSACTIONS Section Header + Tonal Filter Chips
        item(key = "transactions-header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FinanceGroupHeader(
                    icon = Icons.Outlined.ReceiptLong,
                    title = "TRANSACTIONS",
                    trailingContent = if (selectedFilter != FinanceFilter.ALL) {
                        {
                            Text(
                                text = "$currency${formatMoneyFast(selectedCategoryTotal)}",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else null
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(FinanceFilter.entries) { filter ->
                        val isSelected = selectedFilter == filter
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedFilter = filter },
                            modifier = Modifier.height(30.dp),
                            shape = RoundedCornerShape(15.dp),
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
                                    text = filter.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
        }

        // 5. Grouped White Transactions Card (with hairline internal dividers)
        if (filteredTxns.isEmpty()) {
            item(key = "empty-txns") {
                GroupedWhiteCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 26.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No ${if (selectedFilter == FinanceFilter.ALL) "" else "${selectedFilter.label} "}transactions detected yet.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item(key = "transactions-grouped-card") {
                val visibleTxns = remember(filteredTxns) { filteredTxns.take(120) }
                GroupedWhiteCard {
                    visibleTxns.forEachIndexed { idx, msg ->
                        val m = msg.meta
                        val merchant = m.txnMerchant?.takeIf { it.isNotBlank() } ?: msg.senderName
                        val txnTime = remember(msg.timestamp) { formatShortTime(msg.timestamp) }
                        val isCredit = m.txnType == "CREDIT"
                        val txnCurrency = m.txnCurrency ?: currency

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAddress(msg.normalizedAddress) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ContactAvatar(
                                displayName = merchant,
                                photoUri = null,
                                size = 36.dp,
                                fontSize = 11.5.sp
                            )

                            Spacer(Modifier.width(11.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = merchant,
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitleText = remember(m.txnBankName, m.txnAccountMask, m.txnMethod, m.txnCategory) {
                                    listOfNotNull(
                                        m.txnBankName?.takeIf { it.isNotBlank() },
                                        m.txnAccountMask?.takeIf { it.isNotBlank() && it != "••0000" }?.replace("••", "XX"),
                                        m.txnMethod?.takeIf { it.isNotBlank() && it != "Account" }
                                    ).joinToString(" · ").ifBlank { m.txnCategory ?: "Transaction" }
                                }
                                Text(
                                    text = "$subtitleText · $txnTime",
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(Modifier.width(8.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                val prefix = if (isCredit) "+" else "-"
                                Text(
                                    text = "$prefix$txnCurrency${formatMoneyFast(m.txnAmount ?: 0.0)}",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = if (isCredit) creditColor else debitAccent,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                m.txnBalance?.let { bal ->
                                    Text(
                                        text = if (showBalance) "Bal $txnCurrency${formatMoneyFast(bal)}" else "Bal •••••",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        if (idx < visibleTxns.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 61.dp),
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun FinanceGroupHeader(
    icon: ImageVector,
    title: String,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailingContent?.invoke()
    }
}

@Composable
private fun GroupedWhiteCard(
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun AccountBalanceRow(
    item: AccountBalanceItem,
    showBalance: Boolean,
    isRecent: Boolean,
    recentDotColor: Color,
    onClick: () -> Unit
) {
    val dateLabel = remember(item.updatedAt) { formatBalanceDate(item.updatedAt) }
    val formattedBal = remember(item.balance, item.currency) {
        "${item.currency}${formatMoneyFast(item.balance)}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(start = if (isRecent) 8.dp else 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isRecent) {
            Box(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(6.dp)
                    .background(recentDotColor, CircleShape)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.title,
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = dateLabel,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (showBalance) formattedBal else "•••••",
                fontSize = 14.sp,
                fontFamily = if (showBalance) FontFamily.Monospace else FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = if (showBalance) 0.sp else 1.5.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun matchesFinanceFilter(msg: SmsRecord, filter: FinanceFilter): Boolean {
    val m = msg.meta
    val cat = m.txnCategory ?: ""
    val method = m.txnMethod ?: ""
    return when (filter) {
        FinanceFilter.ALL -> true
        FinanceFilter.UPI -> method.equals("UPI", true) ||
            cat.contains("UPI", true) ||
            msg.body.contains("UPI", true) ||
            msg.body.contains("VPA", true)
        FinanceFilter.BILLS -> cat.contains("Bill", true) ||
            cat.contains("Utilit", true) ||
            cat.contains("Subscription", true)
        FinanceFilter.SHOPPING -> cat.contains("Shopping", true)
        FinanceFilter.FOOD -> cat.contains("Food", true) || cat.contains("Dining", true)
        FinanceFilter.TRAVEL -> cat.contains("Travel", true) || cat.contains("Fuel", true)
        FinanceFilter.CREDITS -> m.txnType == "CREDIT"
        FinanceFilter.OTHER -> cat.isBlank() || cat.equals("Other", true)
    }
}
