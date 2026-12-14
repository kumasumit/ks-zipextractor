package com.ks.zipextractor.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.util.Locale

@Composable
actual fun ProvideLanguage(language: String, content: @Composable () -> Unit) {
    remember(language) { Locale.setDefault(Locale.forLanguageTag(language)) }
    key(language) { content() }
}

actual fun formatEpochMillis(epochMs: Long, language: String): String {
    val locale = Locale.forLanguageTag(language)
    val formatter = DateTimeFormatter
        .ofLocalizedDateTime(FormatStyle.SHORT)
        .withLocale(locale)
        .withDecimalStyle(DecimalStyle.of(Locale.ROOT))
        .withZone(ZoneId.systemDefault())
    return formatter.format(Instant.ofEpochMilli(epochMs))
}

@Composable
actual fun VerticalScrollIndicator(state: ScrollState, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.onSurface
    val style = LocalScrollbarStyle.current.copy(
        thickness = 8.dp,
        unhoverColor = color.copy(alpha = 0.35f),
        hoverColor = color.copy(alpha = 0.6f),
    )
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier, style = style)
}
