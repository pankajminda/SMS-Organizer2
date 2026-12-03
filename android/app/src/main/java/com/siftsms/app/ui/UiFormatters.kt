package com.siftsms.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val SEARCH_SPLIT_REGEX = Regex("\\s+")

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
                    fontWeight = FontWeight.Bold
                ),
                start = range.first,
                end = range.last + 1
            )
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
