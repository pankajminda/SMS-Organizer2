package com.siftsms.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

// Crisp Material Blue + Cool Slate palette matching the SMS Organizer2 preview
private val MaterialBlueLightScheme = lightColorScheme(
    primary = Color(0xFF2563EB),            // Vibrant Material/Tailwind Blue 600
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),   // Soft Sky-Blue 100
    onPrimaryContainer = Color(0xFF1E3A8A), // Deep Royal Blue 900
    secondary = Color(0xFF3B82F6),          // Blue 500
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEFF6FF), // Ice Blue 50
    onSecondaryContainer = Color(0xFF1D4ED8),
    tertiary = Color(0xFF0284C7),           // Sky 600
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE0F2FE),
    onTertiaryContainer = Color(0xFF0C4A6E),
    background = Color(0xFFF8FAFC),         // Crisp Slate 50
    onBackground = Color(0xFF0F172A),       // Slate 900
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEEF4FC),     // Soft Cool Blue-Tint Surface
    onSurfaceVariant = Color(0xFF475569),   // Slate 600
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F8FF),
    surfaceContainer = Color(0xFFEDF4FF),
    surfaceContainerHigh = Color(0xFFE2EEFF),
    surfaceContainerHighest = Color(0xFFD7E6FE),
    outline = Color(0xFFCBD5E1),            // Slate 300
    outlineVariant = Color(0xFFE2E8F0)      // Slate 200
)

private val MaterialBlueDarkScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),            // Luminous Blue 400
    onPrimary = Color(0xFF0B1F44),
    primaryContainer = Color(0xFF1E3A6E),   // Rich Deep Blue Container
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF93C5FD),
    onSecondary = Color(0xFF0F2547),
    secondaryContainer = Color(0xFF172B4D),
    onSecondaryContainer = Color(0xFFBFDBFE),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF082F49),
    tertiaryContainer = Color(0xFF0C4A6E),
    onTertiaryContainer = Color(0xFFE0F2FE),
    background = Color(0xFF0B1117),         // Deep Slate-Blue Night
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0F161E),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF182436),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF090E14),
    surfaceContainerLow = Color(0xFF111A26),
    surfaceContainer = Color(0xFF152030),
    surfaceContainerHigh = Color(0xFF1C2A3E),
    surfaceContainerHighest = Color(0xFF23344D),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E293B)
)

private val SenderAvatarPalette = listOf(
    Color(0xFF2563EB), // Blue 600
    Color(0xFF0369A1), // Sky 700
    Color(0xFF4338CA), // Indigo 700
    Color(0xFF047857), // Emerald 700
    Color(0xFFB45309), // Amber 700
    Color(0xFFBE123C), // Rose 700
    Color(0xFF334155)  // Slate 700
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
        colorScheme = if (darkTheme) MaterialBlueDarkScheme else MaterialBlueLightScheme,
        content = content
    )
}
