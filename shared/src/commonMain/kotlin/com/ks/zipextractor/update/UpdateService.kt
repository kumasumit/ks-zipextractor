package com.ks.zipextractor.update

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class OpenedOn { Mac, MacInstalling, Windows }

enum class UpdateFailure { Check, Unreadable, Download, Damaged, Refused, Install, Open }

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object DevBuild : UpdateStatus
    data class UpToDate(val version: String) : UpdateStatus
    data class Available(val version: String, val sizeBytes: Long) : UpdateStatus
    data class NoInstaller(val version: String) : UpdateStatus
    data class Downloading(val version: String) : UpdateStatus
    data class Opened(val on: OpenedOn) : UpdateStatus
    data class Failed(val failure: UpdateFailure, val detail: String = "") : UpdateStatus
}

interface UpdateService {
    val currentVersion: String
    val isDevBuild: Boolean
    val status: StateFlow<UpdateStatus>
    val autoCheck: StateFlow<Boolean>

    fun setAutoCheck(enabled: Boolean)
    fun checkNow()
    fun install()
}

fun formatSize(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1024 && i < units.lastIndex) {
        v /= 1024
        i++
    }
    val tenths = kotlin.math.round(v * 10).toLong()
    return if (i == 0 || tenths % 10 == 0L) "${tenths / 10} ${units[i]}" else "${tenths / 10}.${tenths % 10} ${units[i]}"
}

/**
 * DEV build update service: presents the Check for updates action without querying GitHub
 * production releases, explaining that DEV builds install manually.
 */
class DevUpdateService(
    override val currentVersion: String,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
) : UpdateService {
    override val isDevBuild = true
    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    override val status: StateFlow<UpdateStatus> = _status
    override val autoCheck: StateFlow<Boolean> = MutableStateFlow(false)

    override fun setAutoCheck(enabled: Boolean) {}

    override fun checkNow() {
        if (_status.value == UpdateStatus.Checking) return
        _status.value = UpdateStatus.Checking
        scope.launch {
            delay(350)
            _status.value = UpdateStatus.DevBuild
        }
    }

    override fun install() {}
}
