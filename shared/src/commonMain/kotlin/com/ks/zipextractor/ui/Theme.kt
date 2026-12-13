package com.ks.zipextractor.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class Metrics(
    val icon: Dp = 20.dp,
    val button: Dp = 36.dp,
    val gap: Dp = 12.dp,
    val safe: PaddingValues = PaddingValues(16.dp),
)

val LocalMetrics = staticCompositionLocalOf { Metrics() }

/** Sapphire-indigo + warm amber accent dark scheme matching KS ZipExtractor's icon. */
val darkColors = darkColorScheme(
    primary = Color(0xFF6BA3FF),
    onPrimary = Color(0xFF071A4A),
    primaryContainer = Color(0xFF1A3A7A),
    onPrimaryContainer = Color(0xFFD8E5FF),
    secondary = Color(0xFFFFC145),
    onSecondary = Color(0xFF332100),
    background = Color(0xFF0F1218),
    onBackground = Color(0xFFECEEF4),
    surface = Color(0xFF161A22),
    onSurface = Color(0xFFECEEF4),
    surfaceVariant = Color(0xFF222733),
    onSurfaceVariant = Color(0xFFA7B0C0),
    surfaceContainer = Color(0xFF1C212C),
    outline = Color(0xFF384050),
    error = Color(0xFFFF8A80),
)

/** Crisp light scheme matching KS ZipExtractor's icon palette. */
val lightColors = lightColorScheme(
    primary = Color(0xFF1E56CC),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0C245C),
    secondary = Color(0xFFB56E00),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF141821),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141821),
    surfaceVariant = Color(0xFFE7ECF5),
    onSurfaceVariant = Color(0xFF475063),
    surfaceContainer = Color(0xFFEEF2F8),
    outline = Color(0xFFB8C1D1),
    error = Color(0xFFB3261E),
)

@Composable
fun ZipExtractorTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMetrics provides Metrics()) {
        MaterialTheme(
            colorScheme = if (dark) darkColors else lightColors,
            content = content,
        )
    }
}
