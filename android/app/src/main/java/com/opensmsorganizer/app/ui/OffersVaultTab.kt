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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensmsorganizer.app.data.SmsCategory
import com.opensmsorganizer.app.data.SmsRecord
import kotlinx.coroutines.delay
import java.util.Locale

private val offerWhitespaceRegex = Regex("\\s+")
private val offerAcronymWords = setOf("UPI", "EMI", "INR", "RS", "BOGO", "VIP", "CASHBACK", "FREE")

private fun formatOfferHeadline(raw: String): String {
    val trimmed = raw.replace(offerWhitespaceRegex, " ").trim()
    if (trimmed.isEmpty()) return "Special Offer"
    val letters = trimmed.filter { it.isLetter() }
    val isMostlyAllCaps = letters.length >= 6 && letters.all { it.isUpperCase() }
    if (!isMostlyAllCaps) return trimmed
    return trimmed
        .split(' ')
        .mapIndexed { idx, word ->
            val clean = word.uppercase(Locale.US)
            when {
                clean in offerAcronymWords && clean.length <= 4 -> clean
                idx == 0 -> word.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
                else -> word.lowercase(Locale.US)
            }
        }
        .joinToString(" ")
}

@Composable
fun OffersVaultTab(
    messages: List<SmsRecord>,
    onCopyCode: (String) -> Unit,
    onDismiss: (SmsRecord) -> Unit,
    onOpenAddress: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var withCodeOnly by remember { mutableStateOf(false) }
    var copiedOfferId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(copiedOfferId) {
        if (copiedOfferId != null) {
            delay(1800)
            copiedOfferId = null
        }
    }

    val allActiveOffers = remember(messages) {
        messages
            .filter {
                it.meta.offerBrand != null &&
                    !it.meta.offerDismissed &&
                    it.meta.detectedCategory == SmsCategory.PROMOTIONS &&
                    it.meta.reminderType == null
            }
            .sortedByDescending { it.timestamp }
    }

    val codeCount = remember(allActiveOffers) {
        allActiveOffers.count { !it.meta.offerCode.isNullOrBlank() }
    }

    val filteredOffers = remember(allActiveOffers, searchQuery, withCodeOnly) {
        val q = searchQuery.trim()
        allActiveOffers.filter { msg ->
            val m = msg.meta
            if (withCodeOnly && m.offerCode.isNullOrBlank()) return@filter false
            if (q.isEmpty()) return@filter true
            (m.offerBrand?.contains(q, ignoreCase = true) == true) ||
                (m.offerDiscount?.contains(q, ignoreCase = true) == true) ||
                (m.offerCode?.contains(q, ignoreCase = true) == true) ||
                msg.body.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Pure-white search pill + tonal "Codes" filter toggle on soft cool canvas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(19.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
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
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search brand or coupon code",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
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
                }
            }

            Surface(
                shape = RoundedCornerShape(19.dp),
                color = if (withCodeOnly) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(
                    0.75.dp,
                    if (withCodeOnly) Color.Transparent
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                ),
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .clickable { withCodeOnly = !withCodeOnly }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (withCodeOnly) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        text = "Codes",
                        fontSize = 12.sp,
                        fontWeight = if (withCodeOnly) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (withCodeOnly) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 0.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (allActiveOffers.isNotEmpty()) {
                item(key = "offers-summary") {
                    val dealWord = if (allActiveOffers.size == 1) "deal" else "deals"
                    val summaryText = buildString {
                        append("${allActiveOffers.size} active $dealWord")
                        if (codeCount > 0) {
                            append(" · $codeCount with code")
                        }
                    }
                    Text(
                        text = summaryText,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
                    )
                }
            }

            if (filteredOffers.isEmpty()) {
                item(key = "offers-empty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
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
                                        imageVector = Icons.Outlined.LocalOffer,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (searchQuery.isNotBlank() || withCodeOnly) "No matching offers" else "No active offers yet",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Coupon codes and brand deals detected from promotional SMS will appear here automatically.",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(filteredOffers, key = { it.id }) { msg ->
                    OfferSplitCard(
                        msg = msg,
                        isCopied = copiedOfferId == msg.id,
                        onCopyCode = { code ->
                            copiedOfferId = msg.id
                            onCopyCode(code)
                        },
                        onOpenSms = { onOpenAddress(msg.normalizedAddress) },
                        onDismiss = { onDismiss(msg) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OfferSplitCard(
    msg: SmsRecord,
    isCopied: Boolean,
    onCopyCode: (String) -> Unit,
    onOpenSms: () -> Unit,
    onDismiss: () -> Unit
) {
    val m = msg.meta
    val brand = m.offerBrand?.takeIf { it.isNotBlank() } ?: msg.senderName
    val discount = remember(msg.id, m.offerDiscount) {
        formatOfferHeadline(m.offerDiscount?.takeIf { it.isNotBlank() } ?: "Special Offer")
    }
    val expiry = m.offerExpires?.takeIf { it.isNotBlank() }
    val code = m.offerCode?.takeIf { it.isNotBlank() }
    val avatarColor = remember(brand) { pickSenderAvatarColor(brand) }
    val initials = remember(brand) { senderInitials(brand) }
    val formattedTime = remember(msg.timestamp) { formatShortTime(msg.timestamp) }
    val cleanBody = remember(msg.id, msg.body) {
        msg.body.replace(offerWhitespaceRegex, " ").trim()
    }
    var expanded by remember(msg.id) { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Brand Header Strip (matches Reminders Order card header)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = avatarColor,
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initials,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                Spacer(Modifier.width(9.dp))

                Text(
                    text = brand,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                Text(
                    text = expiry ?: formattedTime,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss offer",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            // Split Card Body: Deal headline + preview + tonal Copy pill & View SMS
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = discount,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = cleanBody,
                    fontSize = 12.5.sp,
                    lineHeight = 17.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { expanded = !expanded }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (code != null) {
                        val pillBg = if (isCopied) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        }
                        val pillFg = if (isCopied) {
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
                                .clickable { onCopyCode(code) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = pillFg,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isCopied) "$code · Copied" else "$code · Copy",
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pillFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Text(
                            text = msg.address,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenSms() }
                            .padding(start = 6.dp, end = 2.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "View SMS",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
