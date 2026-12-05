package com.opensmsorganizer.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensmsorganizer.app.data.SmsRecord
import java.util.Locale

private val PARTIAL_COPY_URL_REGEX = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
private val PARTIAL_COPY_AMOUNT_REGEX = Regex("(?:Rs\\.?|INR|₹|\\$)\\s?[\\d,]+(?:\\.\\d{1,2})?", RegexOption.IGNORE_CASE)
private val PARTIAL_COPY_PNR_REGEX = Regex("(?:PNR|AWB|Tracking|Order|Ref|Txn|UTR|Booking)\\s*(?:No\\.?|ID|#|:|-)?\\s*[:#-]?\\s*([A-Z0-9-]{5,18})", RegexOption.IGNORE_CASE)
private val PARTIAL_COPY_NUMBER_REGEX = Regex("\\b(?:\\+?\\d{10,13}|\\d{4,10})\\b")

internal fun extractCopyableSnippets(msg: SmsRecord): List<Pair<String, String>> {
    val snippets = mutableListOf<Pair<String, String>>()
    val seen = HashSet<String>()

    fun addSnippet(label: String, rawValue: String?) {
        val value = rawValue?.trim()?.trimEnd('.', ',', ';', ')', ']') ?: return
        if (value.isBlank() || seen.contains(value.lowercase(Locale.ROOT))) return
        seen.add(value.lowercase(Locale.ROOT))
        snippets.add(label to value)
    }

    addSnippet("OTP", msg.meta.otpCode)
    addSnippet("Ref / PNR", msg.meta.reminderRefCode)
    addSnippet("Code", msg.meta.offerCode)

    PARTIAL_COPY_PNR_REGEX.findAll(msg.body).take(2).forEach { match ->
        val token = match.groupValues.getOrNull(1)
        if (!token.isNullOrBlank() && token.any { it.isDigit() }) {
            addSnippet("ID", token)
        }
    }

    PARTIAL_COPY_AMOUNT_REGEX.findAll(msg.body).take(2).forEach { match ->
        addSnippet("Amount", match.value)
    }

    PARTIAL_COPY_URL_REGEX.findAll(msg.body).take(2).forEach { match ->
        addSnippet("Link", match.value)
    }

    PARTIAL_COPY_NUMBER_REGEX.findAll(msg.body).take(4).forEach { match ->
        val num = match.value
        if (num.length >= 10) {
            addSnippet("Number", num)
        } else {
            addSnippet("Code", num)
        }
    }

    return snippets.take(8)
}

@Composable
internal fun PartialCopySmsDialog(
    msg: SmsRecord,
    onDismiss: () -> Unit,
    onCopySnippet: (String, String) -> Unit
) {
    var textFieldValue by remember(msg.id) { mutableStateOf(TextFieldValue(msg.body)) }
    val quickSnippets = remember(msg.id, msg.body) { extractCopyableSnippets(msg) }

    val selection = textFieldValue.selection
    val hasSelection = !selection.collapsed &&
        selection.min >= 0 &&
        selection.max <= textFieldValue.text.length &&
        selection.max > selection.min
    val selectedText = if (hasSelection) {
        textFieldValue.text.substring(selection.min, selection.max).trim()
    } else {
        ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SelectAll,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Select & Copy Part", fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Long-press and drag inside the message below to highlight just the part you need, or tap a detected item.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = { updated ->
                        textFieldValue = updated.copy(text = msg.body)
                    },
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 7,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )
                )

                if (selectedText.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Selected (${selectedText.length} chars)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = selectedText,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (quickSnippets.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Quick copy detected parts",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(quickSnippets) { (label, value) ->
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable {
                                        onCopySnippet(value, "$label copied")
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = value,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Copy $label",
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedText.isNotEmpty()) {
                        onCopySnippet(selectedText, "Selected text")
                    } else {
                        onCopySnippet(msg.body, "Message")
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (selectedText.isNotEmpty()) "Copy Selected" else "Copy All")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
