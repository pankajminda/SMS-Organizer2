package com.opensmsorganizer.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.opensmsorganizer.app.data.SmsRecord

internal data class TrainDetails(
    val trainNumber: String?,
    val fromStation: String?,
    val toStation: String?,
    val depTime: String?,
    val journeyDate: String?,
    val travelClass: String?,
    val pnr: String?,
    val coachSeats: Map<String, List<String>>
)

internal data class FlightDetails(
    val flightCode: String?,
    val fromCode: String?,
    val toCode: String?,
    val depTime: String?,
    val arrTime: String?,
    val travelDate: String?,
    val terminal: String?,
    val pnr: String?
)

private val TRAIN_NO_REGEX = Regex("(?:Trn|Train(?:\\s+No\\.?)?)[:\\s#-]*(\\d{4,6})\\b", RegexOption.IGNORE_CASE)
private val TRAIN_ROUTE_REGEX = Regex("\\b(?:Frm|From)\\s+([A-Z]{2,5})\\s+to\\s+([A-Z]{2,5})\\b", RegexOption.IGNORE_CASE)
private val TRAIN_DEP_REGEX = Regex("Dep\\.?\\s*Time[-:\\s]*(\\d{1,2}:\\d{2})(?:\\s*Hrs\\.?)?", RegexOption.IGNORE_CASE)
private val TRAIN_DATE_REGEX = Regex("(?:Dt|Date)[:\\s-]*(\\d{1,2}[-/\\s](?:\\d{1,2}|Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)(?:[-/\\s]\\d{2,4})?)", RegexOption.IGNORE_CASE)
private val TRAIN_CLASS_REGEX = Regex("\\bCls[:\\s-]*([A-Z0-9]{2,4})\\b", RegexOption.IGNORE_CASE)
private val TRAIN_PNR_REGEX = Regex("\\bPNR[-:\\s#]*(\\d{8,12}|[A-Z0-9]{6,10})\\b", RegexOption.IGNORE_CASE)
private val TRAIN_PASSENGER_SEAT_REGEX = Regex("\\bP\\d+[-\\s]+([A-Z]{1,2}\\d+)[,\\s/]+(\\d{1,3})\\b", RegexOption.IGNORE_CASE)
private val TRAIN_COACH_SEAT_ALT_REGEX = Regex("\\b([A-Z]\\d+)\\s*/\\s*(\\d{1,3})\\b")

private val FLIGHT_CODE_REGEX = Regex("\\b([A-Z0-9]{2}\\s?-?\\d{2,4})\\b")
private val FLIGHT_ROUTE_REGEX = Regex("\\b([A-Z]{3})\\s*(?:to|->|-|–)\\s*([A-Z]{3})\\b")
private val FLIGHT_TIME_REGEX = Regex("\\b(\\d{1,2}:\\d{2}(?:\\s*(?:AM|PM))?)\\b", RegexOption.IGNORE_CASE)
private val FLIGHT_TERMINAL_REGEX = Regex("\\b(Terminal\\s*[A-Z0-9]+|T\\d+\\b|Gate\\s*[A-Z0-9]+)", RegexOption.IGNORE_CASE)

internal fun parseTrainDetails(body: String, fallbackPnr: String?, fallbackDate: String?): TrainDetails {
    val trainNo = TRAIN_NO_REGEX.find(body)?.groupValues?.getOrNull(1)
    val route = TRAIN_ROUTE_REGEX.find(body)
    val depTime = TRAIN_DEP_REGEX.find(body)?.groupValues?.getOrNull(1)
    val date = TRAIN_DATE_REGEX.find(body)?.groupValues?.getOrNull(1) ?: fallbackDate
    val cls = TRAIN_CLASS_REGEX.find(body)?.groupValues?.getOrNull(1)?.uppercase()
    val pnr = TRAIN_PNR_REGEX.find(body)?.groupValues?.getOrNull(1)
        ?: fallbackPnr?.removePrefix("PNR ")?.trim()

    val coachMap = linkedMapOf<String, MutableList<String>>()
    for (m in TRAIN_PASSENGER_SEAT_REGEX.findAll(body)) {
        val coach = m.groupValues[1].uppercase()
        val seat = m.groupValues[2]
        coachMap.getOrPut(coach) { mutableListOf() }.add(seat)
    }
    if (coachMap.isEmpty()) {
        for (m in TRAIN_COACH_SEAT_ALT_REGEX.findAll(body)) {
            val coach = m.groupValues[1].uppercase()
            val seat = m.groupValues[2]
            coachMap.getOrPut(coach) { mutableListOf() }.add(seat)
        }
    }

    return TrainDetails(
        trainNumber = trainNo,
        fromStation = route?.groupValues?.getOrNull(1)?.uppercase(),
        toStation = route?.groupValues?.getOrNull(2)?.uppercase(),
        depTime = depTime,
        journeyDate = date,
        travelClass = cls,
        pnr = pnr,
        coachSeats = coachMap
    )
}

internal fun parseFlightDetails(body: String, fallbackPnr: String?, fallbackDate: String?): FlightDetails {
    val route = FLIGHT_ROUTE_REGEX.find(body)
    val times = FLIGHT_TIME_REGEX.findAll(body).map { it.groupValues[1] }.toList()
    val pnr = TRAIN_PNR_REGEX.find(body)?.groupValues?.getOrNull(1)
        ?: fallbackPnr?.removePrefix("PNR ")?.trim()
    val flightCode = FLIGHT_CODE_REGEX.find(body)?.groupValues?.getOrNull(1)
    val terminal = FLIGHT_TERMINAL_REGEX.find(body)?.groupValues?.getOrNull(1)

    return FlightDetails(
        flightCode = flightCode,
        fromCode = route?.groupValues?.getOrNull(1),
        toCode = route?.groupValues?.getOrNull(2),
        depTime = times.getOrNull(0),
        arrTime = times.getOrNull(1),
        travelDate = fallbackDate,
        terminal = terminal,
        pnr = pnr
    )
}

@Composable
internal fun TrainJourneyDetailDialog(
    msg: SmsRecord,
    onDismiss: () -> Unit,
    onCopyRef: (String) -> Unit,
    onOpenSms: () -> Unit,
    onToggleComplete: () -> Unit
) {
    val context = LocalContext.current
    val details = remember(msg.id) {
        parseTrainDetails(msg.body, msg.meta.reminderRefCode, msg.meta.reminderDueDate)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Train,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = if (details.fromStation != null && details.toStation != null) {
                                    "${details.fromStation} - ${details.toStation}"
                                } else {
                                    msg.meta.reminderTitle ?: "Train Journey"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = listOfNotNull(
                                    details.trainNumber?.let { "Train $it" },
                                    details.travelClass?.let { "Class $it" },
                                    details.journeyDate
                                ).joinToString(" · ").ifBlank { msg.senderName },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.primary)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = details.depTime ?: "--:--",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = details.fromStation ?: "Origin",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Icon(
                        imageVector = Icons.Filled.Train,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(26.dp)
                    )

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = details.journeyDate ?: "Scheduled",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = details.toStation ?: "Destination",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!details.pnr.isNullOrBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "PNR number",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = details.pnr,
                                fontSize = 17.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        OutlinedButton(
                            onClick = { onCopyRef(details.pnr) },
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Copy PNR", fontSize = 12.sp)
                        }
                    }
                }

                if (details.coachSeats.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Coach & seat(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(details.coachSeats.entries.toList()) { (coach, seats) ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = coach,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = seats.joinToString(", "),
                                            fontSize = 14.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!details.trainNumber.isNullOrBlank()) {
                    Button(
                        onClick = {
                            val url = "https://www.google.com/search?q=train+${details.trainNumber}+live+running+status"
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Check Live Running Status (${details.trainNumber})")
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = msg.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(onClick = onOpenSms, shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Filled.Forum, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View SMS")
                    }
                    OutlinedButton(onClick = onToggleComplete, shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (msg.meta.reminderCompleted) "Mark Active" else "Mark Done")
                    }
                }
            }
        }
    }
}

@Composable
internal fun FlightJourneyDetailDialog(
    msg: SmsRecord,
    onDismiss: () -> Unit,
    onCopyRef: (String) -> Unit,
    onOpenSms: () -> Unit,
    onToggleComplete: () -> Unit
) {
    val context = LocalContext.current
    val details = remember(msg.id) {
        parseFlightDetails(msg.body, msg.meta.reminderRefCode, msg.meta.reminderDueDate)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Flight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = if (details.fromCode != null && details.toCode != null) {
                                    "${details.fromCode} - ${details.toCode}"
                                } else {
                                    msg.meta.reminderTitle ?: "Flight"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = listOfNotNull(
                                    details.flightCode?.let { "Flight $it" },
                                    msg.senderName
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.primary)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = details.depTime ?: "--:--",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (details.fromCode != null) {
                                Text(
                                    text = details.fromCode,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = details.travelDate ?: "Upcoming",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        details.terminal?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Filled.Flight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(26.dp)
                    )

                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (details.toCode != null) {
                                Text(
                                    text = details.toCode,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }
                            Text(
                                text = details.arrTime ?: "--:--",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = details.travelDate ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!details.pnr.isNullOrBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("PNR", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = details.pnr,
                                fontSize = 17.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = { onCopyRef(details.pnr) },
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Copy PNR", fontSize = 12.sp)
                        }
                    }
                }

                if (!details.flightCode.isNullOrBlank()) {
                    Button(
                        onClick = {
                            val url = "https://www.google.com/search?q=flight+${Uri.encode(details.flightCode)}+status+web+check+in"
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Web Check-in & Flight Status")
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = msg.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(onClick = onOpenSms, shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Filled.Forum, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View SMS")
                    }
                    OutlinedButton(onClick = onToggleComplete, shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (msg.meta.reminderCompleted) "Mark Active" else "Mark Done")
                    }
                }
            }
        }
    }
}
