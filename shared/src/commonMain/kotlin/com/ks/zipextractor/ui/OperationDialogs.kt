package com.ks.zipextractor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.ks.zipextractor.archive.ConflictChoice
import com.ks.zipextractor.archive.ConflictChoiceResult
import com.ks.zipextractor.archive.GatewayError
import com.ks.zipextractor.archive.formatBytes
import com.ks.zipextractor.archive.formatSpeedMbPerSec
import com.ks.zipextractor.resources.Res
import com.ks.zipextractor.resources.common_cancel
import com.ks.zipextractor.resources.common_close
import com.ks.zipextractor.resources.common_open_folder
import com.ks.zipextractor.resources.error_cancelled
import com.ks.zipextractor.resources.error_corrupt_archive
import com.ks.zipextractor.resources.error_entry_limit
import com.ks.zipextractor.resources.error_io
import com.ks.zipextractor.resources.error_native_unavailable
import com.ks.zipextractor.resources.error_not_found
import com.ks.zipextractor.resources.error_quota_exceeded
import com.ks.zipextractor.resources.error_ratio_exceeded
import com.ks.zipextractor.resources.error_security_violation
import com.ks.zipextractor.resources.error_target_exists
import com.ks.zipextractor.resources.error_unsupported_feature
import com.ks.zipextractor.resources.error_unsupported_format
import com.ks.zipextractor.resources.op_bytes_progress
import com.ks.zipextractor.resources.op_create_done_body
import com.ks.zipextractor.resources.op_create_done_title
import com.ks.zipextractor.resources.op_creating_title
import com.ks.zipextractor.resources.op_extract_done_body
import com.ks.zipextractor.resources.op_extract_done_title
import com.ks.zipextractor.resources.op_extract_skipped_conflicts
import com.ks.zipextractor.resources.op_extract_skipped_unsafe
import com.ks.zipextractor.resources.op_extract_smart_note
import com.ks.zipextractor.resources.op_extracting_title
import com.ks.zipextractor.resources.op_files_progress
import com.ks.zipextractor.resources.op_open_archive_tab
import com.ks.zipextractor.resources.op_preparing
import com.ks.zipextractor.resources.op_speed
import com.ks.zipextractor.resources.op_test_done_body
import com.ks.zipextractor.resources.op_test_done_title
import com.ks.zipextractor.resources.op_testing_title
import com.ks.zipextractor.resources.prompt_conflict_apply_all
import com.ks.zipextractor.resources.prompt_conflict_auto_rename
import com.ks.zipextractor.resources.prompt_conflict_body
import com.ks.zipextractor.resources.prompt_conflict_overwrite
import com.ks.zipextractor.resources.prompt_conflict_skip
import com.ks.zipextractor.resources.prompt_conflict_title
import com.ks.zipextractor.resources.prompt_password_body
import com.ks.zipextractor.resources.prompt_password_entry_body
import com.ks.zipextractor.resources.prompt_password_hide
import com.ks.zipextractor.resources.prompt_password_label
import com.ks.zipextractor.resources.prompt_password_show
import com.ks.zipextractor.resources.prompt_password_title
import com.ks.zipextractor.resources.prompt_password_wrong
import com.ks.zipextractor.resources.prompt_ratio_abort
import com.ks.zipextractor.resources.prompt_ratio_body
import com.ks.zipextractor.resources.prompt_ratio_continue
import com.ks.zipextractor.resources.prompt_ratio_title
import com.ks.zipextractor.resources.prompt_unlock
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
fun OperationDialogs(app: ZipExtractorState) {
    when (val op = app.operation) {
        is OperationUiState.Running -> RunningProgressDialog(op, onCancel = app::cancelRunningOperation)
        is OperationUiState.CompletedExtract -> {
            val s = op.summary
            AlertDialog(
                onDismissRequest = app::dismissOperation,
                title = { Text(stringResource(Res.string.op_extract_done_title)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(Res.string.op_extract_done_body, s.extractedFileCount, formatBytes(s.totalBytesWritten), s.targetDirectory))
                        if (s.usedSmartSubfolder) {
                            Text(stringResource(Res.string.op_extract_smart_note, s.targetDirectory), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (s.skippedUnsafeCount > 0) {
                            Text(stringResource(Res.string.op_extract_skipped_unsafe, s.skippedUnsafeCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (s.skippedConflictCount > 0) {
                            Text(stringResource(Res.string.op_extract_skipped_conflicts, s.skippedConflictCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        app.host.openFolderInSystem(s.targetDirectory)
                        app.dismissOperation()
                    }) {
                        Text(stringResource(Res.string.common_open_folder))
                    }
                },
                dismissButton = {
                    TextButton(onClick = app::dismissOperation) { Text(stringResource(Res.string.common_close)) }
                },
            )
        }
        is OperationUiState.CompletedTest -> {
            val s = op.summary
            AlertDialog(
                onDismissRequest = app::dismissOperation,
                title = { Text(stringResource(Res.string.op_test_done_title)) },
                text = {
                    Text(stringResource(Res.string.op_test_done_body, s.entriesVerified, formatBytes(s.totalBytesVerified)))
                },
                confirmButton = {
                    TextButton(onClick = app::dismissOperation) { Text(stringResource(Res.string.common_close)) }
                },
            )
        }
        is OperationUiState.CompletedCreate -> {
            val s = op.summary
            AlertDialog(
                onDismissRequest = app::dismissOperation,
                title = { Text(stringResource(Res.string.op_create_done_title)) },
                text = {
                    Text(stringResource(Res.string.op_create_done_body, s.entryCount, formatBytes(s.archiveSizeBytes), app.gateway.fileNameOf(s.outputPath)))
                },
                confirmButton = {
                    Button(onClick = {
                        app.dismissOperation()
                        app.openArchive(s.outputPath)
                    }) {
                        Text(stringResource(Res.string.op_open_archive_tab))
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            app.gateway.parentOf(s.outputPath)?.let(app.host::openFolderInSystem)
                        }) {
                            Text(stringResource(Res.string.common_open_folder))
                        }
                        TextButton(onClick = app::dismissOperation) { Text(stringResource(Res.string.common_close)) }
                    }
                },
            )
        }
        is OperationUiState.Failed -> {
            AlertDialog(
                onDismissRequest = app::dismissOperation,
                title = { Text(op.targetName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                text = { Text(errorText(op.error, op.targetName)) },
                confirmButton = {
                    TextButton(onClick = app::dismissOperation) { Text(stringResource(Res.string.common_close)) }
                },
            )
        }
        null -> Unit
    }

    app.passwordPrompt?.let { prompt ->
        PasswordPromptDialog(prompt)
    }

    app.conflictPrompt?.let { prompt ->
        ConflictPromptDialog(prompt)
    }

    app.ratioPrompt?.let { prompt ->
        RatioWarningDialog(prompt)
    }

    app.noticeError?.let { (err, name) ->
        AlertDialog(
            onDismissRequest = { app.noticeError = null },
            text = { Text(errorText(err, name)) },
            confirmButton = {
                TextButton(onClick = { app.noticeError = null }) { Text(stringResource(Res.string.common_close)) }
            },
        )
    }
}

@Composable
private fun RunningProgressDialog(op: OperationUiState.Running, onCancel: () -> Unit) {
    var nowMs by remember(op.startedAtMs) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(op.startedAtMs) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(250)
        }
    }
    val p = op.progress
    val elapsed = (nowMs - op.startedAtMs).coerceAtLeast(1L)
    val speed = formatSpeedMbPerSec(p.bytesProcessed, elapsed)
    val title = when (op.kind) {
        OperationKind.EXTRACT -> stringResource(Res.string.op_extracting_title, op.targetName)
        OperationKind.TEST -> stringResource(Res.string.op_testing_title, op.targetName)
        OperationKind.CREATE -> stringResource(Res.string.op_creating_title, op.targetName)
    }
    AlertDialog(
        onDismissRequest = { /* User cancels explicitly via Cancel button. */ },
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val fraction = when {
                    p.totalExpectedBytes > 0L -> (p.bytesProcessed.toFloat() / p.totalExpectedBytes.toFloat()).coerceIn(0f, 1f)
                    p.totalEntries > 0 -> (p.entriesProcessed.toFloat() / p.totalEntries.toFloat()).coerceIn(0f, 1f)
                    else -> null
                }
                if (fraction != null) {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (p.totalEntries > 0) stringResource(Res.string.op_files_progress, p.entriesProcessed, p.totalEntries)
                        else stringResource(Res.string.op_preparing),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        stringResource(Res.string.op_speed, speed),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (p.totalExpectedBytes > 0L) {
                    Text(
                        stringResource(Res.string.op_bytes_progress, formatBytes(p.bytesProcessed), formatBytes(p.totalExpectedBytes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (p.currentEntryPath.isNotBlank()) {
                    Text(
                        p.currentEntryPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onCancel) {
                Text(stringResource(Res.string.common_cancel))
            }
        },
    )
}

@Composable
private fun PasswordPromptDialog(prompt: PasswordPromptState) {
    var password by remember(prompt) { mutableStateOf("") }
    var visible by remember(prompt) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {
            password = ""
            prompt.onCancel()
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(ZipIcons.Lock, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.prompt_password_title))
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (prompt.entryPath.isNullOrBlank()) stringResource(Res.string.prompt_password_body, prompt.archiveName)
                    else stringResource(Res.string.prompt_password_entry_body, prompt.archiveName, prompt.entryPath),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (prompt.isWrongAttempt) {
                    Text(
                        stringResource(Res.string.prompt_password_wrong),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.prompt_password_label)) },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                if (visible) ZipIcons.EyeOff else ZipIcons.Eye,
                                contentDescription = stringResource(if (visible) Res.string.prompt_password_hide else Res.string.prompt_password_show),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chars = password.toCharArray()
                    password = ""
                    prompt.onSubmit(chars)
                },
                enabled = password.isNotEmpty(),
            ) {
                Text(stringResource(Res.string.prompt_unlock))
            }
        },
        dismissButton = {
            TextButton(onClick = {
                password = ""
                prompt.onCancel()
            }) {
                Text(stringResource(Res.string.common_cancel))
            }
        },
    )
}

@Composable
private fun ConflictPromptDialog(prompt: ConflictPromptState) {
    var applyToAll by remember(prompt) { mutableStateOf(false) }
    fun decide(choice: ConflictChoice) {
        prompt.deferred.complete(ConflictChoiceResult(choice, applyToAll))
    }

    AlertDialog(
        onDismissRequest = { decide(ConflictChoice.CANCEL) },
        title = { Text(stringResource(Res.string.prompt_conflict_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(Res.string.prompt_conflict_body, prompt.info.entryName, prompt.info.targetPath))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(applyToAll, role = Role.Checkbox) { applyToAll = it }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = applyToAll, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.prompt_conflict_apply_all), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { decide(ConflictChoice.SKIP) }) {
                    Text(stringResource(Res.string.prompt_conflict_skip))
                }
                OutlinedButton(onClick = { decide(ConflictChoice.AUTO_RENAME) }) {
                    Text(stringResource(Res.string.prompt_conflict_auto_rename))
                }
                Button(onClick = { decide(ConflictChoice.OVERWRITE) }) {
                    Text(stringResource(Res.string.prompt_conflict_overwrite))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { decide(ConflictChoice.CANCEL) }) {
                Text(stringResource(Res.string.common_cancel))
            }
        },
    )
}

@Composable
private fun RatioWarningDialog(prompt: RatioWarningPromptState) {
    AlertDialog(
        onDismissRequest = { prompt.deferred.complete(false) },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(ZipIcons.Warning, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.prompt_ratio_title))
            }
        },
        text = {
            Text(
                stringResource(
                    Res.string.prompt_ratio_body,
                    prompt.info.entryPath,
                    formatBytes(prompt.info.uncompressedBytes),
                    formatBytes(prompt.info.compressedBytes),
                    prompt.info.ratio.roundToInt(),
                ),
            )
        },
        confirmButton = {
            Button(onClick = { prompt.deferred.complete(false) }) {
                Text(stringResource(Res.string.prompt_ratio_abort))
            }
        },
        dismissButton = {
            TextButton(onClick = { prompt.deferred.complete(true) }) {
                Text(stringResource(Res.string.prompt_ratio_continue))
            }
        },
    )
}

@Composable
fun errorText(error: GatewayError, targetName: String): String = when (error) {
    is GatewayError.UnsupportedFormat -> stringResource(Res.string.error_unsupported_format, error.name.ifBlank { targetName })
    is GatewayError.NativeLibraryUnavailable -> stringResource(Res.string.error_native_unavailable, error.platform, error.detail)
    is GatewayError.UnsupportedFeature -> stringResource(Res.string.error_unsupported_feature, error.feature)
    is GatewayError.PasswordRequired -> stringResource(Res.string.prompt_password_title)
    is GatewayError.WrongPassword -> stringResource(Res.string.prompt_password_wrong)
    is GatewayError.CorruptArchive -> stringResource(Res.string.error_corrupt_archive, error.detail)
    is GatewayError.SecurityViolation -> stringResource(Res.string.error_security_violation, error.entryPath, error.reason)
    is GatewayError.QuotaExceeded -> stringResource(Res.string.error_quota_exceeded, formatBytes(error.limitBytes), error.entryPath)
    is GatewayError.SuspiciousRatio -> stringResource(Res.string.error_ratio_exceeded, error.ratio.roundToInt(), error.entryPath)
    is GatewayError.EntryLimitExceeded -> stringResource(Res.string.error_entry_limit, error.count, error.limit)
    is GatewayError.TargetExists -> stringResource(Res.string.error_target_exists, error.path)
    GatewayError.Cancelled -> stringResource(Res.string.error_cancelled)
    is GatewayError.IoError -> {
        if (error.detail == "File not found") stringResource(Res.string.error_not_found, targetName)
        else stringResource(Res.string.error_io, error.detail)
    }
}
