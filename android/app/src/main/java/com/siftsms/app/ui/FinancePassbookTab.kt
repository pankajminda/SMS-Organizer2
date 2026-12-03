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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siftsms.app.data.SmsCategory
import com.siftsms.app.data.SmsRecord
import java.util.Locale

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

private data class AccountBalanceCardData(
    val key: String,
    val bankOrWallet: String,
    val accountMask: String,
    val balance: Double,
    val currency: String,
    val updatedAt: Long,
    val normalizedAddress: String,
    val isWallet: Boolean
)

@Composable
fun FinancePassbookTab(
    messages: List<SmsRecord>,
    onOpenAddress: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(FinanceFilter.ALL) }

    val allNonSpam = remember(messages) {
        messages.filter { it.meta.detectedCategory != SmsCategory.SPAM }
    }

    val allTxns = remember(allNonSpam) {
        allNonSpam
            .filter { it.meta.txnAmount != null && it.meta.txnAmount > 0.0 }
            .sortedByDescending { it.timestamp }
    }

    // Latest balance card per unique Bank / Wallet + Mask
    val balanceCards = remember(allNonSpam) {
        val map = LinkedHashMap<String, AccountBalanceCardData>()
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
                val displayMask = when {
                    rawMask.isNotBlank() -> rawMask
                    isWallet -> "Wallet"
                    else -> "Account"
                }
                val key = "${bank.lowercase(Locale.ROOT)}|${displayMask.lowercase(Locale.ROOT)}"
                if (!map.containsKey(key)) {
                    map[key] = AccountBalanceCardData(
                        key = key,
                        bankOrWallet = bank,
                        accountMask = displayMask,
                        balance = msg.meta.txnBalance!!,
                        currency = msg.meta.txnCurrency ?: "₹",
                        updatedAt = msg.timestamp,
                        normalizedAddress = msg.normalizedAddress,
                        isWallet = isWallet
                    )
                }
            }
        map.values.toList()
    }

    val currency = allTxns.firstOrNull()?.meta?.txnCurrency
        ?: balanceCards.firstOrNull()?.currency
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

    val creditColor = Color(0xFF059669) // Emerald 600
    val debitAccent = Color(0xFFDC2626) // Red 600

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Latest Bank & Wallet Balance Cards
        if (balanceCards.isNotEmpty()) {
            item(key = "balances-section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Latest Balances (${balanceCards.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(balanceCards, key = { it.key }) { card ->
                            Card(
                                modifier = Modifier
                                    .width(184.dp)
                                    .clickable { onOpenAddress(card.normalizedAddress) },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (card.isWallet) Icons.Outlined.AccountBalanceWallet
                                                    else Icons.Outlined.AccountBalance,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = card.bankOrWallet,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = card.accountMask,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    val formattedBal = remember(card.balance) { formatMoneyFast(card.balance) }
                                    val updatedLabel = remember(card.updatedAt) { "Updated ${formatShortTime(card.updatedAt)}" }
                                    Text(
                                        text = "${card.currency}$formattedBal",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    Text(
                                        text = updatedLabel,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Category Filter Chips (All, UPI, Bills, Shopping, Food, Travel, Credits, Other)
        item(key = "category-filters") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Transactions (${filteredTxns.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (selectedFilter != FinanceFilter.ALL) {
                        Text(
                            text = "$currency${formatMoneyFast(selectedCategoryTotal)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(FinanceFilter.entries) { filter ->
                        val isSelected = selectedFilter == filter
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedFilter = filter },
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

        // 5. Filtered Transactions List
        if (filteredTxns.isEmpty()) {
            item(key = "empty-txns") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No ${if (selectedFilter == FinanceFilter.ALL) "" else "${selectedFilter.label} "}transactions found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredTxns, key = { it.id }) { msg ->
                val m = msg.meta
                val merchant = m.txnMerchant?.takeIf { it.isNotBlank() } ?: msg.senderName
                val txnTime = remember(msg.timestamp) { formatShortTime(msg.timestamp) }
                val isCredit = m.txnType == "CREDIT"
                val txnCurrency = m.txnCurrency ?: currency

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAddress(msg.normalizedAddress) },
                    shape = RoundedCornerShape(13.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ContactAvatar(
                            displayName = merchant,
                            photoUri = null,
                            size = 38.dp,
                            fontSize = 12.sp
                        )

                        Spacer(Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = merchant,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitleText = remember(m.txnBankName, m.txnAccountMask, m.txnMethod, m.txnCategory) {
                                listOfNotNull(
                                    m.txnBankName?.takeIf { it.isNotBlank() },
                                    m.txnAccountMask?.takeIf { it.isNotBlank() && it != "••0000" },
                                    m.txnMethod?.takeIf { it.isNotBlank() && it != "Account" }
                                ).joinToString(" · ").ifBlank { m.txnCategory ?: "Transaction" }
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${m.txnCategory ?: "Other"} · $txnTime",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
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
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (isCredit) creditColor else debitAccent
                            )
                            m.txnBalance?.let { bal ->
                                Text(
                                    text = "Bal $txnCurrency${formatMoneyFast(bal)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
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
