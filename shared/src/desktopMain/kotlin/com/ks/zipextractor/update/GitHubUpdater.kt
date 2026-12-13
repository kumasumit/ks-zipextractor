package com.ks.zipextractor.update

import com.ks.utility.appupdate.AppUpdate
import com.ks.utility.appupdate.GitHubRepo
import com.ks.utility.appupdate.Release
import com.ks.utility.appupdate.ReleaseAsset
import com.ks.utility.appupdate.Sha256
import com.ks.utility.appupdate.UpdateOutcome
import com.ks.utility.appupdate.UpdatePlatform
import com.ks.utility.appupdate.UpdateSignature
import com.ks.zipextractor.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI

interface UpdateInstaller {
    fun downloadDir(): File
    val checksSignature: Boolean get() = false
    fun open(file: File, signed: SignedSums?): OpenedOn
}

class SignedSums(val sums: ByteArray, val signature: String?)

class UpdateRefused(cause: Throwable) : Exception(cause.message, cause)

/**
 * Checks `kumasumit/ks-zipextractor` GitHub releases using `com.ks:utility-app-update`
 * (`releasesApiUrl` + `evaluateReleases`), verifies SHA-256 and Ed25519 signature, and hands
 * installation to [UpdateInstaller].
 */
class GitHubUpdater(
    repo: String,
    override val currentVersion: String,
    private val platform: UpdatePlatform,
    private val settings: SettingsStore,
    private val installer: UpdateInstaller,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : UpdateService {
    private val repo = requireNotNull(GitHubRepo.parse(repo)) { "Not owner/name: $repo" }
    override val isDevBuild = AppUpdate.parseVersion(currentVersion) == null || AppUpdate.isDevVersion(currentVersion)

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    override val status: StateFlow<UpdateStatus> = _status
    private val _auto = MutableStateFlow(settings.getString(AUTO_KEY) != "false")
    override val autoCheck: StateFlow<Boolean> = _auto

    private var found: Found? = null
    private data class Found(val version: String, val asset: ReleaseAsset, val release: Release?)
    private var job: Job? = null

    fun start() {
        scope.launch {
            delay(AppUpdate.STARTUP_DELAY_MS)
            while (isActive) {
                checkIfDue()
                delay(AppUpdate.RECHECK_EVERY_MS)
            }
        }
    }

    private fun checkIfDue() {
        val last = settings.getString(LAST_CHECK_KEY)?.toLongOrNull()
        if (job?.isActive != true && AppUpdate.isCheckDue(_auto.value, currentVersion, last, System.currentTimeMillis())) {
            check(silent = true)
        }
    }

    override fun setAutoCheck(enabled: Boolean) {
        settings.putString(AUTO_KEY, enabled.toString())
        _auto.value = enabled
    }

    override fun checkNow() {
        if (job?.isActive == true) return
        job = scope.launch { check(silent = false) }
    }

    private fun check(silent: Boolean) {
        if (!silent) _status.value = UpdateStatus.Checking
        val body = try {
            fetchLatest()
        } catch (e: IOException) {
            if (!silent) _status.value = UpdateStatus.Failed(UpdateFailure.Check, e.message ?: e.javaClass.simpleName)
            return
        }
        settings.putString(LAST_CHECK_KEY, System.currentTimeMillis().toString())
        when (val outcome = AppUpdate.evaluateReleases(body, repo, currentVersion, platform)) {
            null -> if (!silent) _status.value = UpdateStatus.Failed(UpdateFailure.Unreadable)
            is UpdateOutcome.UpToDate -> if (!silent) _status.value = UpdateStatus.UpToDate(outcome.version)
            is UpdateOutcome.NoInstaller -> if (!silent) _status.value = UpdateStatus.NoInstaller(outcome.version)
            is UpdateOutcome.Available -> {
                found = Found(outcome.version, outcome.asset, AppUpdate.parseReleases(body, repo, platform))
                _status.value = UpdateStatus.Available(outcome.version, outcome.asset.size)
            }
        }
    }

    private fun fetchLatest(): String {
        val connection = URI(repo.releasesApiUrl).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            repo.requestHeaders.forEach { (k, v) -> connection.setRequestProperty(k, v) }
            val code = connection.responseCode
            if (code != 200) throw IOException("HTTP $code")
            return connection.inputStream.use { input -> readAtMost(input, AppUpdate.MAX_RESPONSE_BYTES).decodeToString() }
        } finally {
            connection.disconnect()
        }
    }

    override fun install() {
        val (version, asset, release) = found ?: return
        if (job?.isActive == true) return
        job = scope.launch {
            _status.value = UpdateStatus.Downloading(version)
            val dir = installer.downloadDir().apply { deleteRecursively(); mkdirs() }
            val file = File(dir, asset.name)
            val signed = try {
                downloadChecked(asset, file)
                if (installer.checksSignature && release != null) signedSums(release, dir) else null
            } catch (e: DamagedDownload) {
                file.delete()
                _status.value = UpdateStatus.Failed(UpdateFailure.Damaged)
                return@launch
            } catch (e: IOException) {
                file.delete()
                _status.value = UpdateStatus.Failed(UpdateFailure.Download, e.message ?: e.javaClass.simpleName)
                return@launch
            }
            _status.value = try {
                UpdateStatus.Opened(installer.open(file, signed))
            } catch (e: UpdateRefused) {
                file.delete()
                UpdateStatus.Failed(UpdateFailure.Refused)
            } catch (e: Exception) {
                UpdateStatus.Failed(UpdateFailure.Open, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun downloadChecked(asset: ReleaseAsset, to: File) {
        download(asset.url, to)
        if (!Sha256.matches(Sha256.hex(to), asset.sha256)) throw DamagedDownload()
    }

    private fun signedSums(release: Release, dir: File): SignedSums? {
        fun fetch(name: String): File? = release.find { it == name }?.let { asset -> File(dir, name).also { downloadChecked(asset, it) } }
        val sums = fetch(UpdateSignature.SUMS_NAME) ?: return null
        return SignedSums(sums.readBytes(), fetch(UpdateSignature.SIGNATURE_NAME)?.readText())
    }

    private class DamagedDownload : IOException("The download does not match its checksum")

    private fun download(url: String, to: File) {
        var current = URI(url).toURL()
        repeat(5) {
            val c = current.openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000
                c.readTimeout = 60_000
                c.setRequestProperty("User-Agent", "ks-zipextractor")
                when (val code = c.responseCode) {
                    200 -> {
                        c.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
                        return
                    }
                    301, 302, 303, 307, 308 -> {
                        val next = URI(current.toString()).resolve(c.getHeaderField("Location") ?: throw IOException("HTTP $code"))
                        if (next.scheme != "https") throw IOException("Refused redirect to ${next.scheme}")
                        current = next.toURL()
                    }
                    else -> throw IOException("HTTP $code")
                }
            } finally {
                c.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    companion object {
        const val REPO = "kumasumit/ks-zipextractor"
        private const val AUTO_KEY = "update.auto"
        private const val LAST_CHECK_KEY = "update.lastCheck"
    }
}

internal fun readAtMost(input: InputStream, max: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (out.size() < max) {
        val n = input.read(buffer, 0, minOf(buffer.size, max - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
