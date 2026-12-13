package com.ks.zipextractor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ks.zipextractor.archive.CompressionOption
import com.ks.zipextractor.archive.CreateFormatOption
import com.ks.zipextractor.resources.Res
import com.ks.zipextractor.resources.common_cancel
import com.ks.zipextractor.resources.common_remove
import com.ks.zipextractor.resources.create_action
import com.ks.zipextractor.resources.create_add_files
import com.ks.zipextractor.resources.create_add_folder
import com.ks.zipextractor.resources.create_browse_output
import com.ks.zipextractor.resources.create_compression_label
import com.ks.zipextractor.resources.create_encrypt_headers
import com.ks.zipextractor.resources.create_encryption_label
import com.ks.zipextractor.resources.create_encryption_seven_z_hint
import com.ks.zipextractor.resources.create_encryption_unavailable
import com.ks.zipextractor.resources.create_encryption_zip_hint
import com.ks.zipextractor.resources.create_format_label
import com.ks.zipextractor.resources.create_inputs_label
import com.ks.zipextractor.resources.create_level_best
import com.ks.zipextractor.resources.create_level_fast
import com.ks.zipextractor.resources.create_level_normal
import com.ks.zipextractor.resources.create_no_inputs
import com.ks.zipextractor.resources.create_output_label
import com.ks.zipextractor.resources.create_title
import com.ks.zipextractor.resources.prompt_password_hide
import com.ks.zipextractor.resources.prompt_password_label
import com.ks.zipextractor.resources.prompt_password_show
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateArchiveDialog(app: ZipExtractorState, dlg: CreateDialogState) {
    var showPassword by remember(dlg) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = app::dismissCreateDialog,
        title = { Text(stringResource(Res.string.create_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(Res.string.create_inputs_label), style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(onClick = app::addCreateFiles) {
                        Text(stringResource(Res.string.create_add_files))
                    }
                    OutlinedButton(onClick = app::addCreateFolder) {
                        Text(stringResource(Res.string.create_add_folder))
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                ) {
                    Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (dlg.inputs.isEmpty()) {
                            Text(
                                stringResource(Res.string.create_no_inputs),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(6.dp),
                            )
                        } else {
                            dlg.inputs.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (item.isDirectory) ZipIcons.Folder else ZipIcons.FileDoc,
                                        null,
                                        Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        item.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { dlg.inputs.removeAt(idx) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(ZipIcons.Close, stringResource(Res.string.common_remove), Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Text(stringResource(Res.string.create_format_label), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CreateFormatOption.entries.forEach { option ->
                        FilterChip(
                            selected = dlg.format == option,
                            onClick = { app.updateCreateFormat(dlg, option) },
                            label = { Text(option.extension) },
                        )
                    }
                }

                Text(stringResource(Res.string.create_compression_label), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        CompressionOption.FAST to Res.string.create_level_fast,
                        CompressionOption.NORMAL to Res.string.create_level_normal,
                        CompressionOption.BEST to Res.string.create_level_best,
                    ).forEach { (lvl, labelRes) ->
                        FilterChip(
                            selected = dlg.compression == lvl,
                            onClick = { dlg.compression = lvl },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }

                Text(stringResource(Res.string.create_encryption_label), style = MaterialTheme.typography.titleSmall)
                if (dlg.format.supportsEncryption) {
                    OutlinedTextField(
                        value = dlg.password,
                        onValueChange = { dlg.password = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(Res.string.prompt_password_label)) },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) ZipIcons.EyeOff else ZipIcons.Eye,
                                    stringResource(if (showPassword) Res.string.prompt_password_hide else Res.string.prompt_password_show),
                                    Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                    Text(
                        stringResource(if (dlg.format == CreateFormatOption.ZIP) Res.string.create_encryption_zip_hint else Res.string.create_encryption_seven_z_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (dlg.format == CreateFormatOption.SEVEN_Z && dlg.password.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(dlg.encryptHeaders, role = Role.Checkbox) { dlg.encryptHeaders = it }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = dlg.encryptHeaders, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.create_encrypt_headers), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    Text(
                        stringResource(Res.string.create_encryption_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(stringResource(Res.string.create_output_label), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = dlg.outputPath,
                    onValueChange = {
                        dlg.outputPath = it
                        dlg.outputManuallyEdited = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedButton(onClick = { app.browseCreateOutput(dlg) }) {
                    Text(stringResource(Res.string.create_browse_output))
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = app::submitCreateArchive,
                enabled = dlg.inputs.isNotEmpty() && dlg.outputPath.isNotBlank(),
            ) {
                Text(stringResource(Res.string.create_action), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = app::dismissCreateDialog) {
                Text(stringResource(Res.string.common_cancel))
            }
        },
    )
}
