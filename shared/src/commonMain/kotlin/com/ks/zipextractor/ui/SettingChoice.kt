package com.ks.zipextractor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One value of a Settings drop-down: its stored id and the text shown for it. */
data class SettingOption(val id: String, val label: String)

fun settingChoiceTag(key: String) = "settings-choice-$key"
fun settingOptionTag(key: String, id: String) = "settings-choice-$key-$id"

/**
 * A Settings row for a choice of values (suite rule "Settings choices", 2026-12-14): the label on the
 * left, a drop-down on the right showing the current value. The open list checks the chosen value.
 * Mouse and keyboard: Enter, Space or Down opens it, Up and Down move, Enter picks, Escape closes.
 * A choice applies at once through [onSelect]. On a narrow dialog the drop-down moves under the label.
 */
@Composable
fun SettingChoiceRow(
    key: String,
    label: String,
    options: List<SettingOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    hint: String? = null,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val stacked = maxWidth < 360.dp
        val labelBlock = @Composable { modifier: Modifier ->
            Column(modifier) {
                Text(label)
                if (hint != null) {
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                labelBlock(Modifier.fillMaxWidth())
                SettingDropdown(key, label, options, selectedId, onSelect, expanded, onExpandedChange, Modifier.fillMaxWidth())
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                labelBlock(Modifier.weight(1f).padding(end = 12.dp))
                SettingDropdown(key, label, options, selectedId, onSelect, expanded, onExpandedChange, Modifier.widthIn(min = 160.dp, max = 290.dp))
            }
        }
    }
}

@Composable
private fun SettingDropdown(
    key: String,
    label: String,
    options: List<SettingOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val current = options.firstOrNull { it.id == selectedId } ?: options.first()
    val selectedFocus = remember { FocusRequester() }
    Box(modifier) {
        OutlinedButton(
            onClick = { onExpandedChange(true) },
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(settingChoiceTag(key))
                .semantics {
                    role = Role.DropdownList
                    contentDescription = label
                    stateDescription = current.label
                }
                .onPreviewKeyEvent {
                    if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown && !expanded) {
                        onExpandedChange(true)
                        true
                    } else {
                        false
                    }
                },
        ) {
            Text(
                current.label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Icon(ZipIcons.ChevronDown, null, Modifier.size(16.dp))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            modifier = Modifier.onPreviewKeyEvent {
                // Escape closes the list only, without a change and without closing Settings.
                if (it.key == Key.Escape) {
                    if (it.type == KeyEventType.KeyDown) onExpandedChange(false)
                    true
                } else {
                    false
                }
            },
        ) {
            options.forEach { option ->
                val chosen = option.id == current.id
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        onExpandedChange(false)
                        if (!chosen) onSelect(option.id)
                    },
                    leadingIcon = {
                        Box(Modifier.size(18.dp)) {
                            if (chosen) Icon(ZipIcons.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    modifier = Modifier
                        .testTag(settingOptionTag(key, option.id))
                        .semantics { if (chosen) stateDescription = "selected" }
                        .then(if (chosen) Modifier.focusRequester(selectedFocus) else Modifier),
                )
            }
        }
        if (expanded) {
            LaunchedEffect(Unit) { runCatching { selectedFocus.requestFocus() } }
        }
    }
}
