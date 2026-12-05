package com.opensmsorganizer.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensmsorganizer.app.data.ContactEntry
import com.opensmsorganizer.app.telephony.ActiveSimInfo
import java.util.Calendar

internal data class SchedulePreset(
    val label: String,
    val delayMinutes: Long
)

internal data class SmsSegmentInfo(
    val charCount: Int,
    val showCounter: Boolean,
    val segments: Int,
    val label: String
)

internal fun calculateSmsSegmentInfo(draft: String): SmsSegmentInfo {
    val charCount = draft.length
    val showCounter = charCount >= 80
    val smsSegments = if (charCount <= 160) 1 else ((charCount - 1) / 153) + 1
    val counterLabel = if (smsSegments == 1) "$charCount / 160" else "$charCount · $smsSegments SMS"
    return SmsSegmentInfo(
        charCount = charCount,
        showCounter = showCounter,
        segments = smsSegments,
        label = counterLabel
    )
}

internal fun buildSchedulePresets(nowMillis: Long = System.currentTimeMillis()): List<SchedulePreset> {
    val tomorrowMorning = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val tomorrowMins = ((tomorrowMorning.timeInMillis - nowMillis) / 60_000L).coerceAtLeast(60L)
    return listOf(
        SchedulePreset("In 30m", 30L),
        SchedulePreset("In 1 hr", 60L),
        SchedulePreset("In 3 hrs", 180L),
        SchedulePreset("Tomorrow 9 AM", tomorrowMins)
    )
}

/**
 * Unified Google Messages-style bottom SMS composer bar shared by
 * New Message (ComposeSmsScreen) and Conversation replies (ConversationScreen).
 */
@Composable
internal fun SmsComposerBar(
    draft: String,
    onDraftChange: (String) -> Unit,
    placeholder: String,
    activeSims: List<ActiveSimInfo>,
    selectedSimIndex: Int,
    onCycleSim: () -> Unit,
    canSend: Boolean,
    onSend: () -> Unit,
    onSchedule: (delayMinutes: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    var isMultiline by remember { mutableStateOf(false) }
    var showScheduleTray by remember { mutableStateOf(false) }
    var armedSchedule by remember { mutableStateOf<SchedulePreset?>(null) }
    val schedulePresets = remember(showScheduleTray) { buildSchedulePresets() }
    val multiline = isMultiline && draft.isNotEmpty()

    val currentSim = activeSims.getOrNull(selectedSimIndex)
    val simShortLabel = currentSim?.let { "SIM ${it.slotIndex}" } ?: "SIM 1"
    val canSwitchSim = activeSims.size > 1

    val segmentInfo = calculateSmsSegmentInfo(draft)
    val showCounter = segmentInfo.showCounter
    val counterLabel = segmentInfo.label

    val noFontPaddingStyle = remember { PlatformTextStyle(includeFontPadding = false) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Armed schedule confirmation strip
            AnimatedVisibility(
                visible = armedSchedule != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                armedSchedule?.let { chosen ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Scheduled · ${chosen.label}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { armedSchedule = null },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear schedule",
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Expandable quick schedule picker tray
            AnimatedVisibility(
                visible = showScheduleTray,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Schedule delivery",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Dismiss",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showScheduleTray = false }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(schedulePresets, key = { it.label }) { preset ->
                            val isSelected = armedSchedule?.label == preset.label
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = if (isSelected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                                } else null,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        armedSchedule = if (isSelected) null else preset
                                        showScheduleTray = false
                                    }
                            ) {
                                Text(
                                    text = preset.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Compact, vertically centered composer row: tonal input capsule + circular Send CTA
            val rowVerticalAlignment = if (multiline) Alignment.Bottom else Alignment.CenterVertically
            val inputTextStyle = TextStyle(
                fontSize = 14.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                platformStyle = noFontPaddingStyle
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = rowVerticalAlignment,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = if (isFocused) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    } else {
                        BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 40.dp)
                            .padding(start = 5.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = rowVerticalAlignment
                    ) {
                        // Compact SIM switcher pill aligned to capsule centerline
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                0.75.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .padding(bottom = if (multiline) 3.dp else 0.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = canSwitchSim) { onCycleSim() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SimCard,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = simShortLabel,
                                    style = TextStyle(
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        platformStyle = noFontPaddingStyle
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Borderless auto-growing SMS text input with matched placeholder baseline
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = inputTextStyle.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = onDraftChange,
                                maxLines = 5,
                                textStyle = inputTextStyle,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                onTextLayout = { layoutResult ->
                                    isMultiline = layoutResult.lineCount > 1
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { isFocused = it.isFocused }
                            )
                        }

                        // Inline Schedule Send toggle
                        val scheduleActive = showScheduleTray || armedSchedule != null
                        IconButton(
                            onClick = { showScheduleTray = !showScheduleTray },
                            modifier = Modifier
                                .padding(bottom = if (multiline) 1.dp else 0.dp)
                                .size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = "Schedule SMS",
                                modifier = Modifier.size(18.dp),
                                tint = if (scheduleActive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Compact circular primary Send / Schedule CTA button matching 40dp capsule height
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (showCounter) {
                        Text(
                            text = counterLabel,
                            style = TextStyle(
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                platformStyle = noFontPaddingStyle
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (canSend) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        shadowElevation = if (canSend) 1.5.dp else 0.dp,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canSend) {
                                val chosen = armedSchedule
                                if (chosen != null) {
                                    onSchedule(chosen.delayMinutes)
                                    armedSchedule = null
                                    showScheduleTray = false
                                } else {
                                    onSend()
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (armedSchedule != null) Icons.Outlined.Schedule
                                else Icons.AutoMirrored.Filled.Send,
                                contentDescription = if (armedSchedule != null) "Schedule SMS" else "Send SMS",
                                modifier = Modifier
                                    .padding(start = if (armedSchedule == null) 1.5.dp else 0.dp)
                                    .size(18.dp),
                                tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ComposeSmsScreen(
    contacts: List<ContactEntry>,
    activeSims: List<ActiveSimInfo>,
    onBack: () -> Unit,
    onSendNew: (address: String, body: String, subscriptionId: Int) -> Unit,
    onScheduleNew: (address: String, body: String, subscriptionId: Int, delayMinutes: Long) -> Unit
) {
    var recipientInput by remember { mutableStateOf("") }
    var selectedContact by remember { mutableStateOf<ContactEntry?>(null) }
    var draft by remember { mutableStateOf("") }
    var selectedSimIndex by remember { mutableIntStateOf(0) }

    val currentSim = activeSims.getOrNull(selectedSimIndex)
    val activeSubId = currentSim?.subscriptionId ?: -1
    val simSubtitle = currentSim?.let { sim ->
        val carrier = sim.carrierName.ifBlank { sim.displayName }.takeIf { it.isNotBlank() }
        if (carrier != null) "SIM ${sim.slotIndex} · $carrier" else "SIM ${sim.slotIndex}"
    } ?: "SIM 1"

    val targetAddress = selectedContact?.phoneNumber ?: recipientInput.trim()
    val hasValidRecipient = targetAddress.any { it.isDigit() } && targetAddress.length >= 3
    val canSend = hasValidRecipient && draft.isNotBlank()

    val filteredContacts = remember(contacts, recipientInput, selectedContact) {
        if (selectedContact != null) {
            emptyList()
        } else {
            val q = recipientInput.trim()
            val matches = if (q.isEmpty()) {
                contacts
            } else {
                val digitsOnly = q.filter { it.isDigit() }
                contacts.filter { c ->
                    c.name.contains(q, ignoreCase = true) ||
                        c.phoneNumber.contains(q, ignoreCase = true) ||
                        (digitsOnly.length >= 2 && c.phoneNumber.filter { it.isDigit() }.contains(digitsOnly))
                }
            }
            matches.take(150)
        }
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
                            .height(46.dp)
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
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "New message",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Clean Gmail-style "To" recipient strip
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "To",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp)
                    )

                    if (selectedContact != null) {
                        val chosen = selectedContact!!
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(
                                0.8.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 5.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ContactAvatar(
                                    displayName = chosen.name,
                                    photoUri = chosen.photoUri,
                                    size = 24.dp,
                                    fontSize = 10.sp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = chosen.name,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = {
                                        selectedContact = null
                                        recipientInput = ""
                                    },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove recipient",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (recipientInput.isEmpty()) {
                                Text(
                                    text = "Name or phone number",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = recipientInput,
                                onValueChange = { recipientInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (recipientInput.isNotEmpty()) {
                            IconButton(
                                onClick = { recipientInput = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear recipient",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Contact picker list or selected recipient ready canvas
            if (selectedContact != null) {
                val chosen = selectedContact!!
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ContactAvatar(
                            displayName = chosen.name,
                            photoUri = chosen.photoUri,
                            size = 64.dp,
                            fontSize = 20.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = chosen.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (chosen.phoneNumber != chosen.name) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = chosen.phoneNumber,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Text message · $simSubtitle",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    if (hasValidRecipient) {
                        item(key = "direct-number") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedContact = ContactEntry(
                                            name = recipientInput.trim(),
                                            phoneNumber = recipientInput.trim()
                                        )
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Send to ${recipientInput.trim()}",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Start conversation with this number",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 66.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        }
                    }

                    if (filteredContacts.isEmpty()) {
                        item(key = "no-contacts") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (contacts.isEmpty()) {
                                        "Enter a phone number above to start a conversation."
                                    } else {
                                        "No saved contacts matched \"$recipientInput\"."
                                    },
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        item(key = "contacts-header") {
                            Text(
                                text = "Contacts",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        items(filteredContacts, key = { "${it.name}|${it.phoneNumber}" }) { contact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedContact = contact }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ContactAvatar(
                                    displayName = contact.name,
                                    photoUri = contact.photoUri,
                                    size = 38.dp,
                                    fontSize = 13.sp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.name,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = contact.phoneNumber,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 66.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }

            // Redesigned Unified Bottom SMS Composer Bar
            SmsComposerBar(
                draft = draft,
                onDraftChange = { draft = it },
                placeholder = selectedContact?.let { "Message ${it.name}" } ?: "Text message",
                activeSims = activeSims,
                selectedSimIndex = selectedSimIndex,
                onCycleSim = {
                    if (activeSims.size > 1) {
                        selectedSimIndex = (selectedSimIndex + 1) % activeSims.size
                    }
                },
                canSend = canSend,
                onSend = {
                    if (canSend) {
                        onSendNew(targetAddress, draft.trim(), activeSubId)
                    }
                },
                onSchedule = { delayMinutes ->
                    if (canSend) {
                        onScheduleNew(targetAddress, draft.trim(), activeSubId, delayMinutes)
                    }
                }
            )
        }
    }
}
