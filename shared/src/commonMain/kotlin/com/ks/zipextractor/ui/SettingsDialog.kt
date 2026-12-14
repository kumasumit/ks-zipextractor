package com.ks.zipextractor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.ks.zipextractor.resources.settings_off
import com.ks.zipextractor.resources.settings_on
import com.ks.zipextractor.resources.settings_preserve_mtime
import com.ks.zipextractor.resources.settings_preserve_mtime_hint
import com.ks.zipextractor.resources.settings_smart_extract
import com.ks.zipextractor.resources.settings_smart_extract_hint
import com.ks.zipextractor.settings.LanguageChoice
import org.jetbrains.compose.resources.stringResource

const val SETTINGS_SCROLL_TAG = "settings-scroll"
const val SETTINGS_SCROLLBAR_TAG = "settings-scrollbar"
const val SETTINGS_LANGUAGE_TAG = "settings-language"
const val SETTINGS_APPEARANCE_TAG = "settings-appearance"

@Composable
fun SettingsDialog(app: ZipExtractorState) {
    val updatesInView = remember { BringIntoViewRequester() }
    var highlightUpdates by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { app.settingsOpenChoice = null } }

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
                AppearanceSection(app)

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

/** System default and System language show what they resolve to now, e.g. "System default (Dark)". */
private fun systemValue(label: String, resolved: String) = "$label ($resolved)"

/** Settings -> Appearance: Language and Theme, each a drop-down showing its current value. */
@Composable
private fun AppearanceSection(app: ZipExtractorState) {
    val theme = app.host.theme
    Text(
        stringResource(Res.string.settings_appearance),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 4.dp).testTag(SETTINGS_APPEARANCE_TAG),
    )
    val english = stringResource(Res.string.common_language_english)
    val hindi = stringResource(Res.string.common_language_hindi)
    val systemLanguage = app.systemLanguage
    Box(Modifier.testTag(SETTINGS_LANGUAGE_TAG)) {
        SettingChoiceRow(
            key = "language",
            expanded = app.settingsOpenChoice == "language",
            onExpandedChange = { app.settingsOpenChoice = if (it) "language" else null },
            label = stringResource(Res.string.common_language),
            options = LanguageChoice.entries.map { choice ->
                SettingOption(
                    choice.name,
                    when (choice) {
                        LanguageChoice.System -> systemValue(
                            stringResource(Res.string.common_language_system),
                            if (systemLanguage == "hi") hindi else english,
                        )
                        LanguageChoice.English -> english
                        LanguageChoice.Hindi -> hindi
                    },
                )
            },
            selectedId = app.languageChoice.name,
            onSelect = { id -> app.chooseLanguage(LanguageChoice.valueOf(id)) },
        )
    }
    if (theme.choices.isEmpty()) return
    val light = stringResource(Res.string.common_theme_light)
    val dark = stringResource(Res.string.common_theme_dark)
    val systemDark = isSystemInDarkTheme()
    SettingChoiceRow(
        key = "theme",
            expanded = app.settingsOpenChoice == "theme",
            onExpandedChange = { app.settingsOpenChoice = if (it) "theme" else null },
        label = stringResource(Res.string.common_theme_title),
        options = theme.choices.map { id ->
            SettingOption(
                id,
                when (id) {
                    "light" -> light
                    "dark" -> dark
                    else -> systemValue(stringResource(Res.string.common_theme_system), if (systemDark) dark else light)
                },
            )
        },
        selectedId = theme.selected,
        onSelect = theme::select,
    )
}

@Composable
private fun ExtractionDefaultsSection(app: ZipExtractorState) {
    val prefs = app.extractionPrefs
    Text(
        stringResource(Res.string.settings_extraction),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 4.dp),
    )
    val onOff = listOf(
        SettingOption("on", stringResource(Res.string.settings_on)),
        SettingOption("off", stringResource(Res.string.settings_off)),
    )
    SettingChoiceRow(
        key = "smart-extract",
            expanded = app.settingsOpenChoice == "smart-extract",
            onExpandedChange = { app.settingsOpenChoice = if (it) "smart-extract" else null },
        label = stringResource(Res.string.settings_smart_extract),
        hint = stringResource(Res.string.settings_smart_extract_hint),
        options = onOff,
        selectedId = if (prefs.smartExtract) "on" else "off",
        onSelect = { app.setSmartExtractDefault(it == "on") },
    )
    SettingChoiceRow(
        key = "preserve-mtime",
            expanded = app.settingsOpenChoice == "preserve-mtime",
            onExpandedChange = { app.settingsOpenChoice = if (it) "preserve-mtime" else null },
        label = stringResource(Res.string.settings_preserve_mtime),
        hint = stringResource(Res.string.settings_preserve_mtime_hint),
        options = onOff,
        selectedId = if (prefs.preserveModificationTime) "on" else "off",
        onSelect = { app.setPreserveMtimeDefault(it == "on") },
    )
    SettingChoiceRow(
        key = "conflict",
            expanded = app.settingsOpenChoice == "conflict",
            onExpandedChange = { app.settingsOpenChoice = if (it) "conflict" else null },
        label = stringResource(Res.string.settings_conflict_default),
        options = DefaultConflictMode.entries.map { mode ->
            SettingOption(
                mode.saved,
                stringResource(
                    when (mode) {
                        DefaultConflictMode.PROMPT -> Res.string.settings_conflict_prompt
                        DefaultConflictMode.AUTO_RENAME -> Res.string.settings_conflict_auto_rename
                        DefaultConflictMode.OVERWRITE -> Res.string.settings_conflict_overwrite
                        DefaultConflictMode.SKIP -> Res.string.settings_conflict_skip
                    },
                ),
            )
        },
        selectedId = prefs.defaultConflictMode.saved,
        onSelect = { id -> app.setDefaultConflictMode(DefaultConflictMode.entries.first { it.saved == id }) },
    )
}
