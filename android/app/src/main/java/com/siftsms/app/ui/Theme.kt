package com.siftsms.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

// Google Gmail standard Material 3 light color palette
private val GmailLightColorScheme = lightColorScheme(
    primary = Color(0xFF1A73E8),            // Google Blue 600
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),   // Gmail Soft Blue Container
    onPrimaryContainer = Color(0xFF041E49), // Google Deep Blue Ink
    secondary = Color(0xFF0B57D0),          // Google Blue 700
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC2E7FF), // Gmail Accent Blue Tint
    onSecondaryContainer = Color(0xFF001D35),
    tertiary = Color(0xFF188038),           // Google Green 700
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE6F4EA),
    onTertiaryContainer = Color(0xFF0D652D),
    error = Color(0xFFD93025),              // Google Red 600
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFFA50E0E),
    background = Color(0xFFFFFFFF),         // Pure Gmail White Inbox Canvas
    onBackground = Color(0xFF1F1F1F),       // Google Primary Ink
    surface = Color(0xFFF6F8FC),            // Gmail Top/Bottom Bar Cool Tint
    onSurface = Color(0xFF1F1F1F),
    surfaceVariant = Color(0xFFEAF1FB),     // Gmail Search Pill & Soft Surface
    onSurfaceVariant = Color(0xFF5F6368),   // Google Gray 700
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F9FA),
    surfaceContainer = Color(0xFFF1F3F4),   // Google Gray 100
    surfaceContainerHigh = Color(0xFFE8EAED), // Muted Gray for Compose FAB
    surfaceContainerHighest = Color(0xFFDADCE0),
    outline = Color(0xFFBDC1C6),            // Google Gray 400
    outlineVariant = Color(0xFFE0E2E0)      // Gmail Hairline Divider
)

// Google Gmail standard Material 3 dark color palette
private val GmailDarkColorScheme = darkColorScheme(
    primary = Color(0xFF8AB4F8),            // Google Blue 300
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF7CACF8),
    onSecondary = Color(0xFF062E6F),
    secondaryContainer = Color(0xFF004A77),
    onSecondaryContainer = Color(0xFFC2E7FF),
    tertiary = Color(0xFF81C995),           // Google Green 300
    onTertiary = Color(0xFF0D652D),
    tertiaryContainer = Color(0xFF137333),
    onTertiaryContainer = Color(0xFFE6F4EA),
    error = Color(0xFFF28B82),              // Google Red 300
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFCE8E6),
    background = Color(0xFF131314),         // Gmail Dark Neutral Canvas
    onBackground = Color(0xFFE3E3E3),
    surface = Color(0xFF1E1F20),            // Gmail Dark Bar Surface
    onSurface = Color(0xFFE3E3E3),
    surfaceVariant = Color(0xFF282A2C),     // Gmail Dark Search Surface
    onSurfaceVariant = Color(0xFF9AA0A6),   // Google Dark Muted Gray
    surfaceContainerLowest = Color(0xFF0E0E0F),
    surfaceContainerLow = Color(0xFF1B1B1C),
    surfaceContainer = Color(0xFF222325),
    surfaceContainerHigh = Color(0xFF2D2F31), // Muted Dark Gray for Compose FAB
    surfaceContainerHighest = Color(0xFF3C4043),
    outline = Color(0xFF5F6368),
    outlineVariant = Color(0xFF3C4043)
)

// Lighter Gmail-style circular avatar shades with crisp white text readability
private val SenderAvatarPalette = listOf(
    Color(0xFF5C9CE6), // Soft Google Blue
    Color(0xFF4DB6AC), // Soft Teal
    Color(0xFF7986CB), // Soft Indigo
    Color(0xFFE57373), // Soft Coral Red
    Color(0xFFEB984E), // Soft Warm Amber
    Color(0xFF9575CD), // Soft Purple
    Color(0xFF52B788), // Soft Emerald Green
    Color(0xFF78909C), // Soft Blue Gray
    Color(0xFFF06292)  // Soft Rose Pink
)

fun pickSenderAvatarColor(seed: String): Color {
    var hash = 0
    for (ch in seed) {
        hash = (hash * 31 + ch.code)
    }
    return SenderAvatarPalette[abs(hash) % SenderAvatarPalette.size]
}

@Composable
fun SmsOrganizer2Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) GmailDarkColorScheme else GmailLightColorScheme,
        content = content
    )
}
