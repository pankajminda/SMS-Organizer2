package com.siftsms.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Material 3 Blue primary palette (Google/Android Material Blue #1A73E8)
private val MaterialBlueLightScheme = lightColorScheme(
    primary = Color(0xFF1A73E8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF4A607A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7E3F8),
    onSecondaryContainer = Color(0xFF0B1D33),
    tertiary = Color(0xFF0B57D0),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE8F0FE),
    onTertiaryContainer = Color(0xFF041E49),
    background = Color(0xFFF8FAFD),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEDF2FA),
    onSurfaceVariant = Color(0xFF475569)
)

private val MaterialBlueDarkScheme = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFB4C8E8),
    onSecondary = Color(0xFF1D324B),
    secondaryContainer = Color(0xFF1B3459),
    onSecondaryContainer = Color(0xFFD7E3F8),
    tertiary = Color(0xFFA8C7FA),
    onTertiary = Color(0xFF062E6F),
    tertiaryContainer = Color(0xFF16325C),
    onTertiaryContainer = Color(0xFFD3E3FD),
    background = Color(0xFF0B111A),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111824),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1B2638),
    onSurfaceVariant = Color(0xFFCBD5E1)
)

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
