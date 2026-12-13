package com.ks.zipextractor.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ks.zipextractor.resources.Res
import com.ks.zipextractor.resources.app_name
import com.ks.zipextractor.resources.common_app_update_auto
import com.ks.zipextractor.resources.common_app_update_auto_hint
import com.ks.zipextractor.resources.common_app_update_available
import com.ks.zipextractor.resources.common_app_update_check_button
import com.ks.zipextractor.resources.common_app_update_check_failed
import com.ks.zipextractor.resources.common_app_update_checking
import com.ks.zipextractor.resources.common_app_update_current
import com.ks.zipextractor.resources.common_app_update_damaged
import com.ks.zipextractor.resources.common_app_update_dev
import com.ks.zipextractor.resources.common_app_update_download_failed
import com.ks.zipextractor.resources.common_app_update_downloading
import com.ks.zipextractor.resources.common_app_update_install_button
import com.ks.zipextractor.resources.common_app_update_install_failed
import com.ks.zipextractor.resources.common_app_update_installing
import com.ks.zipextractor.resources.common_app_update_no_installer
import com.ks.zipextractor.resources.common_app_update_open_failed
import com.ks.zipextractor.resources.common_app_update_opened_mac_closes
import com.ks.zipextractor.resources.common_app_update_opened_windows
import com.ks.zipextractor.resources.common_app_update_refused
import com.ks.zipextractor.resources.common_app_update_section
import com.ks.zipextractor.resources.common_app_update_unreadable
import com.ks.zipextractor.resources.common_app_update_up_to_date
import com.ks.zipextractor.resources.update_dev_build
import com.ks.zipextractor.update.DevUpdateService
import com.ks.zipextractor.update.OpenedOn
import com.ks.zipextractor.update.UpdateFailure
import com.ks.zipextractor.update.UpdateService
import com.ks.zipextractor.update.UpdateStatus
import com.ks.zipextractor.update.formatSize
import org.jetbrains.compose.resources.stringResource

/** KS-Suite App updates section (`ks-utility/specs/app-update.md`). */
@Composable
fun UpdateSection(updates: UpdateService) {
    val status by updates.status.collectAsState()
    val auto by updates.autoCheck.collectAsState()
    val answerInView = remember { BringIntoViewRequester() }
    LaunchedEffect(status) {
        if (status != UpdateStatus.Idle) {
            withFrameNanos { }
            answerInView.bringIntoView()
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.common_app_update_section), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            if (updates.isDevBuild && updates !is DevUpdateService) stringResource(Res.string.common_app_update_dev)
            else stringResource(Res.string.common_app_update_current, updates.currentVersion),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        if (updates !is DevUpdateService) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.common_app_update_auto), Modifier.weight(1f))
                Switch(checked = auto, onCheckedChange = updates::setAutoCheck)
            }
            Text(
                stringResource(Res.string.common_app_update_auto_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = updates::checkNow) {
            Text(stringResource(Res.string.common_app_update_check_button))
        }
        statusText(status)?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().bringIntoViewRequester(answerInView))
        }
        if (status is UpdateStatus.Available) {
            Spacer(Modifier.height(8.dp))
            Button(onClick = updates::install) {
                Text(stringResource(Res.string.common_app_update_install_button, formatSize((status as UpdateStatus.Available).sizeBytes)))
            }
        }
    }
}

@Composable
private fun statusText(status: UpdateStatus): String? = when (status) {
    UpdateStatus.Idle -> null
    UpdateStatus.Checking -> stringResource(Res.string.common_app_update_checking)
    UpdateStatus.DevBuild -> stringResource(Res.string.update_dev_build)
    is UpdateStatus.UpToDate -> stringResource(Res.string.common_app_update_up_to_date, status.version)
    is UpdateStatus.Available -> stringResource(Res.string.common_app_update_available, status.version)
    is UpdateStatus.NoInstaller -> stringResource(Res.string.common_app_update_no_installer, status.version)
    is UpdateStatus.Downloading -> stringResource(Res.string.common_app_update_downloading, status.version)
    is UpdateStatus.Opened -> when (status.on) {
        OpenedOn.Mac -> stringResource(Res.string.common_app_update_opened_mac_closes, stringResource(Res.string.app_name))
        OpenedOn.MacInstalling -> stringResource(Res.string.common_app_update_installing, stringResource(Res.string.app_name))
        OpenedOn.Windows -> stringResource(Res.string.common_app_update_opened_windows)
    }
    is UpdateStatus.Failed -> when (status.failure) {
        UpdateFailure.Check -> stringResource(Res.string.common_app_update_check_failed, status.detail)
        UpdateFailure.Unreadable -> stringResource(Res.string.common_app_update_unreadable)
        UpdateFailure.Download -> stringResource(Res.string.common_app_update_download_failed, status.detail)
        UpdateFailure.Damaged -> stringResource(Res.string.common_app_update_damaged)
        UpdateFailure.Refused -> stringResource(Res.string.common_app_update_refused)
        UpdateFailure.Install -> stringResource(Res.string.common_app_update_install_failed, status.detail)
        UpdateFailure.Open -> stringResource(Res.string.common_app_update_open_failed, status.detail)
    }
}
