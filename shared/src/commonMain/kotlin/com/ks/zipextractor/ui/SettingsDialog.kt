package com.ks.zipextractor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ks.zipextractor.archive.DefaultConflictMode
import com.ks.zipextractor.resources.Res
import com.ks.zipextractor.resources.common_close
import com.ks.zipextractor.resources.common_language
import com.ks.zipextractor.resources.common_language_english
import com.ks.zipextractor.resources.common_language_hindi
import com.ks.zipextractor.resources.common_language_system
import com.ks.zipextractor.resources.common_settings
import com.ks.zipextractor.resources.common_theme_dark
import com.ks.zipextractor.resources.common_theme_light
import com.ks.zipextractor.resources.common_theme_system
import com.ks.zipextractor.resources.common_theme_title
import com.ks.zipextractor.resources.settings_appearance
import com.ks.zipextractor.resources.settings_conflict_auto_rename
import com.ks.zipextractor.resources.settings_conflict_default
import com.ks.zipextractor.resources.settings_conflict_overwrite
import com.ks.zipextractor.resources.settings_conflict_prompt
import com.ks.zipextractor.resources.settings_conflict_skip
import com.ks.zipextractor.resources.settings_extraction
import com.ks.zipextractor.resources.settings_preserve_mtime
import com.ks.zipextractor.resources.settings_preserve_mtime_hint
import com.ks.zipextractor.resources.settings_smart_extract
import com.ks.zipextractor.resources.settings_smart_extract_hint
import com.ks.zipextractor.settings.LanguageChoice
import com.ks.zipextractor.settings.ThemeSetting
import org.jetbrains.compose.resources.stringResource

const val SETTINGS_SCROLL_TAG = "settings-scroll"
const val SETTINGS_SCROLLBAR_TAG = "settings-scrollbar"
const val SETTINGS_LANGUAGE_TAG = "settings-language"
const val SETTINGS_APPEARANCE_TAG = "settings-appearance"

@Composable
fun SettingsDialog(app: ZipExtractorState) {
    val updatesInView = remember { BringIntoViewRequester() }
    var highlightUpdates by remember { mutableStateOf(false) }

    LaunchedEffect(app.showUpdatesInSettings) {
        if (app.showUpdatesInSettings) {
            highlightUpdates = true
            withFrameNanos { }
            updatesInView.bringIntoView()
            app.showUpdatesInSettings = false
        }
    }

    AlertDialog(
        onDismissRequest = { app.showSettings = false },
        title = { Text(stringResource(Res.string.common_settings)) },
        text = {
            // issue: ZE-001 - a visible scrollbar, so sections above or below the fold (Language,
            // Appearance -> Theme when opened from Check for updates) never look missing.
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxWidth()) {
            Column(Modifier.testTag(SETTINGS_SCROLL_TAG).verticalScroll(scroll).padding(end = 14.dp)) {
                Text(
                    stringResource(Res.string.common_language),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(bottom = 8.dp).testTag(SETTINGS_LANGUAGE_TAG),
                )
                LanguageChoice.entries.forEach { choice ->
                    val label = when (choice) {
                        LanguageChoice.System -> Res.string.common_language_system
                        LanguageChoice.English -> Res.string.common_language_english
                        LanguageChoice.Hindi -> Res.string.common_language_hindi
                    }
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(app.languageChoice == choice, role = Role.RadioButton) { app.chooseLanguage(choice) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = app.languageChoice == choice, onClick = null)
                        Text(stringResource(label), Modifier.padding(start = 12.dp))
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 14.dp))
                AppearanceSection(app.host.theme)

                HorizontalDivider(Modifier.padding(vertical = 14.dp))
                ExtractionDefaultsSection(app)

                app.updates?.let { updates ->
                    HorizontalDivider(Modifier.padding(vertical = 14.dp))
                    Box(
                        Modifier.fillMaxWidth()
                            .bringIntoViewRequester(updatesInView)
                            .then(
                                if (highlightUpdates) {
                                    Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f), MaterialTheme.shapes.small).padding(8.dp)
                                } else {
                                    Modifier
                                },
                            ),
                    ) { UpdateSection(updates) }
                }
            }
            VerticalScrollIndicator(scroll, Modifier.align(Alignment.CenterEnd).matchParentSize().wrapContentWidth(Alignment.End).testTag(SETTINGS_SCROLLBAR_TAG))
            }
        },
        confirmButton = {
            TextButton(onClick = { app.showSettings = false }) { Text(stringResource(Res.string.common_close)) }
        },
    )
}

/** Settings -> Appearance -> Theme: System default, Light and Dark. */
@Composable
private fun AppearanceSection(theme: ThemeSetting) {
    if (theme.choices.isEmpty()) return
    Text(
        stringResource(Res.string.settings_appearance),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 6.dp).testTag(SETTINGS_APPEARANCE_TAG),
    )
    Text(
        stringResource(Res.string.common_theme_title),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
    theme.choices.forEach { id ->
        val label = when (id) {
            "light" -> Res.string.common_theme_light
            "dark" -> Res.string.common_theme_dark
            else -> Res.string.common_theme_system
        }
        Row(
            Modifier.fillMaxWidth()
                .selectable(theme.selected == id, role = Role.RadioButton) { theme.select(id) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = theme.selected == id, onClick = null)
            Text(stringResource(label), Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun ExtractionDefaultsSection(app: ZipExtractorState) {
    val prefs = app.extractionPrefs
    Text(
        stringResource(Res.string.settings_extraction),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    SettingSwitchRow(
        title = stringResource(Res.string.settings_smart_extract),
        subtitle = stringResource(Res.string.settings_smart_extract_hint),
        checked = prefs.smartExtract,
        onToggle = app::setSmartExtractDefault,
    )
    SettingSwitchRow(
        title = stringResource(Res.string.settings_preserve_mtime),
        subtitle = stringResource(Res.string.settings_preserve_mtime_hint),
        checked = prefs.preserveModificationTime,
        onToggle = app::setPreserveMtimeDefault,
    )
    Text(
        stringResource(Res.string.settings_conflict_default),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
    DefaultConflictMode.entries.forEach { mode ->
        val label = when (mode) {
            DefaultConflictMode.PROMPT -> Res.string.settings_conflict_prompt
            DefaultConflictMode.AUTO_RENAME -> Res.string.settings_conflict_auto_rename
            DefaultConflictMode.OVERWRITE -> Res.string.settings_conflict_overwrite
            DefaultConflictMode.SKIP -> Res.string.settings_conflict_skip
        }
        Row(
            Modifier.fillMaxWidth()
                .selectable(prefs.defaultConflictMode == mode, role = Role.RadioButton) { app.setDefaultConflictMode(mode) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = prefs.defaultConflictMode == mode, onClick = null)
            Text(stringResource(label), Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun SettingSwitchRow(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(checked, role = Role.Switch) { onToggle(it) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
