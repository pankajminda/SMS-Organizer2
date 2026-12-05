package com.opensmsorganizer.app.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensmsorganizer.app.engine.DetectedSpanKind
import com.opensmsorganizer.app.engine.LinkSafetyAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val SEARCH_SPLIT_REGEX = Regex("\\s+")

private val CONTACT_PHOTO_CACHE by lazy { LruCache<String, ImageBitmap>(96) }

private val SHORT_TIME_FORMATTER: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
}

private val MONEY_INT_FORMATTER: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
    NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        maximumFractionDigits = 0
        minimumFractionDigits = 0
    }
}

private val MONEY_DEC_FORMATTER: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
    NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 0
    }
}

@Composable
internal fun ContactAvatar(
    displayName: String,
    photoUri: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    fontSize: TextUnit = 13.5.sp,
    isSelected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val initials = remember(displayName) { senderInitials(displayName) }
    val avatarColor = remember(displayName) { pickSenderAvatarColor(displayName) }
    var bitmap by remember(photoUri) {
        mutableStateOf(photoUri?.let { CONTACT_PHOTO_CACHE.get(it) })
    }

    LaunchedEffect(photoUri) {
        if (photoUri.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        val cached = CONTACT_PHOTO_CACHE.get(photoUri)
        if (cached != null) {
            bitmap = cached
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(photoUri))?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()
        }
        if (decoded != null) {
            CONTACT_PHOTO_CACHE.put(photoUri, decoded)
            bitmap = decoded
        }
    }

    val clickableMod = if (onClick != null) {
        modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    } else {
        modifier
            .size(size)
            .clip(CircleShape)
    }

    Surface(
        shape = CircleShape,
        color = if (isSelected) MaterialTheme.colorScheme.primary else avatarColor,
        modifier = clickableMod
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            when {
                isSelected -> {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(size * 0.5f)
                    )
                }
                bitmap != null -> {
                    Image(
                        bitmap = bitmap!!,
                        contentDescription = displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                }
                else -> {
                    Text(
                        text = initials,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            fontSize = fontSize,
                            lineHeight = fontSize,
                            fontWeight = FontWeight.Medium,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both
                            )
                        )
                    )
                }
            }
        }
    }
}

@Composable
internal fun UnreadCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val label = if (count > 99) "99+" else "$count"
    val isThreeChars = label.length >= 3
    val diameter = when {
        compact && isThreeChars -> 20.dp
        compact -> 17.dp
        isThreeChars -> 21.dp
        else -> 18.dp
    }
    val textSize = when {
        compact && isThreeChars -> 7.5.sp
        compact -> 9.sp
        isThreeChars -> 8.sp
        else -> 9.5.sp
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(diameter)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            style = TextStyle(
                fontSize = textSize,
                lineHeight = textSize,
                fontWeight = FontWeight.Normal,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            )
        )
    }
}

internal fun buildMatchSnippet(body: String, terms: List<String>): String {
    if (terms.isEmpty() || body.length <= 90) return body
    val earliest = terms
        .mapNotNull { term -> body.indexOf(term, ignoreCase = true).takeIf { it >= 0 } }
        .minOrNull() ?: return body
    if (earliest <= 42) return body
    val start = (earliest - 26).coerceAtLeast(0)
    val wordBoundary = body.indexOf(' ', start)
    val cleanStart = if (wordBoundary in start until earliest) wordBoundary + 1 else start
    return "…" + body.substring(cleanStart)
}

internal fun buildHighlightedText(
    text: String,
    terms: List<String>,
    highlightBg: Color,
    highlightFg: Color
): AnnotatedString {
    if (terms.isEmpty() || text.isEmpty()) return AnnotatedString(text)

    val ranges = mutableListOf<IntRange>()
    for (term in terms) {
        if (term.isBlank()) continue
        var startIndex = 0
        while (startIndex < text.length) {
            val found = text.indexOf(term, startIndex = startIndex, ignoreCase = true)
            if (found < 0) break
            ranges.add(found until (found + term.length))
            startIndex = found + term.length
        }
    }
    if (ranges.isEmpty()) return AnnotatedString(text)

    val sorted = ranges.sortedBy { it.first }
    val merged = mutableListOf<IntRange>()
    for (r in sorted) {
        if (merged.isEmpty() || r.first > merged.last().last + 1) {
            merged.add(r)
        } else {
            val prev = merged.removeAt(merged.lastIndex)
            merged.add(prev.first..maxOf(prev.last, r.last))
        }
    }

    return buildAnnotatedString {
        append(text)
        for (range in merged) {
            addStyle(
                style = SpanStyle(
                    background = highlightBg,
                    color = highlightFg,
                    fontWeight = FontWeight.SemiBold
                ),
                start = range.first,
                end = range.last + 1
            )
        }
    }
}

internal fun buildInteractiveMessageText(
    text: String,
    terms: List<String>,
    highlightBg: Color,
    highlightFg: Color,
    linkColor: Color,
    suspiciousLinkColor: Color,
    unsafeRawUrls: Set<String>,
    onUrlClick: (String) -> Unit,
    onPhoneClick: (String) -> Unit
): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    val interactiveSpans = LinkSafetyAnalyzer.extractInteractiveSpans(text)
    if (interactiveSpans.isEmpty()) {
        return buildHighlightedText(text, terms, highlightBg, highlightFg)
    }

    val highlightRanges = mutableListOf<IntRange>()
    for (term in terms) {
        if (term.isBlank()) continue
        var startIndex = 0
        while (startIndex < text.length) {
            val found = text.indexOf(term, startIndex = startIndex, ignoreCase = true)
            if (found < 0) break
            highlightRanges.add(found until (found + term.length))
            startIndex = found + term.length
        }
    }
    val mergedHighlights = mutableListOf<IntRange>()
    for (r in highlightRanges.sortedBy { it.first }) {
        if (mergedHighlights.isEmpty() || r.first > mergedHighlights.last().last + 1) {
            mergedHighlights.add(r)
        } else {
            val prev = mergedHighlights.removeAt(mergedHighlights.lastIndex)
            mergedHighlights.add(prev.first..maxOf(prev.last, r.last))
        }
    }

    return buildAnnotatedString {
        append(text)
        for (range in mergedHighlights) {
            addStyle(
                style = SpanStyle(
                    background = highlightBg,
                    color = highlightFg,
                    fontWeight = FontWeight.SemiBold
                ),
                start = range.first,
                end = range.last + 1
            )
        }
        for (span in interactiveSpans) {
            when (span.kind) {
                DetectedSpanKind.URL -> {
                    val isUnsafe = span.displayText in unsafeRawUrls || span.normalizedTarget in unsafeRawUrls
                    addLink(
                        clickable = LinkAnnotation.Clickable(
                            tag = "URL",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = if (isUnsafe) suspiciousLinkColor else linkColor,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium
                                )
                            ),
                            linkInteractionListener = LinkInteractionListener {
                                onUrlClick(span.displayText)
                            }
                        ),
                        start = span.start,
                        end = span.end
                    )
                }
                DetectedSpanKind.PHONE -> {
                    addLink(
                        clickable = LinkAnnotation.Clickable(
                            tag = "PHONE",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline
                                )
                            ),
                            linkInteractionListener = LinkInteractionListener {
                                onPhoneClick(span.normalizedTarget)
                            }
                        ),
                        start = span.start,
                        end = span.end
                    )
                }
            }
        }
    }
}

internal fun senderInitials(name: String): String {
    var firstWordFirst: Char? = null
    var firstWordSecond: Char? = null
    var secondWordFirst: Char? = null
    var inWord = false
    var wordCount = 0

    for (ch in name) {
        val isAlnum = (ch in 'A'..'Z') || (ch in 'a'..'z') || (ch in '0'..'9')
        if (isAlnum) {
            if (!inWord) {
                inWord = true
                wordCount++
                if (wordCount == 1) {
                    firstWordFirst = ch.uppercaseChar()
                } else if (wordCount == 2) {
                    secondWordFirst = ch.uppercaseChar()
                    break
                }
            } else if (wordCount == 1 && firstWordSecond == null) {
                firstWordSecond = ch.uppercaseChar()
            }
        } else if (ch.isWhitespace()) {
            inWord = false
        }
    }

    return when {
        firstWordFirst != null && secondWordFirst != null -> "$firstWordFirst$secondWordFirst"
        firstWordFirst != null && firstWordSecond != null -> "$firstWordFirst$firstWordSecond"
        firstWordFirst != null -> "$firstWordFirst"
        else -> "#"
    }
}

internal fun formatShortTime(timestamp: Long): String {
    val sdf = SHORT_TIME_FORMATTER.get() ?: SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

internal fun formatMoneyFast(amount: Double): String {
    val isWhole = amount % 1.0 == 0.0
    val nf = if (isWhole) MONEY_INT_FORMATTER.get() else MONEY_DEC_FORMATTER.get()
    return (nf ?: NumberFormat.getNumberInstance(Locale.getDefault())).format(amount)
}
