package com.ks.zipextractor.desktop

import com.ks.utility.appupdate.AppUpdate
import com.ks.utility.appupdate.DesktopInstaller.Trust
import com.ks.utility.appupdate.UpdatePlatform
import com.ks.zipextractor.settings.SettingsStore
import com.ks.zipextractor.update.DevUpdateService
import com.ks.zipextractor.update.GitHubUpdater
import com.ks.zipextractor.update.OpenedOn
import com.ks.zipextractor.update.SignedSums
import com.ks.zipextractor.update.UpdateInstaller
import com.ks.zipextractor.update.UpdateRefused
import com.ks.zipextractor.update.UpdateService
import java.io.File
import com.ks.utility.appupdate.DesktopInstaller as Installer

fun desktopAppVersion(): String = System.getProperty("zipextractor.version")?.takeIf { it.isNotBlank() } ?: "0.0.0"

class DesktopInstaller(
    beforeQuit: () -> Unit,
    private val trust: Trust = Trust("com.ks.zipextractor", desktopAppVersion()),
    private val installer: Installer = Installer(DesktopVariant.appName, beforeQuit),
) : UpdateInstaller {
    override fun downloadDir(): File = File(DesktopVariant.cacheDir(), "update")

    override val checksSignature: Boolean get() = true

    override fun open(file: File, signed: SignedSums?): OpenedOn {
        if (signed == null) return opened(installer.open(file))
        return try {
            when (val result = installer.install(file, signed.sums, signed.signature, trust)) {
                Installer.Installation.Installing -> OpenedOn.MacInstalling
                is Installer.Installation.Handed -> opened(result.how)
            }
        } catch (e: Installer.RefusedException) {
            throw UpdateRefused(e)
        }
    }

    private fun opened(how: Installer.Opened) = when (how) {
        Installer.Opened.MAC -> OpenedOn.Mac
        Installer.Opened.WINDOWS -> OpenedOn.Windows
    }
}

fun desktopUpdater(settings: SettingsStore, beforeQuit: () -> Unit): UpdateService? {
    if (DesktopVariant.isDev) return DevUpdateService(desktopAppVersion())
    val platform = UpdatePlatform.current() ?: return null
    val installer = DesktopInstaller(beforeQuit)
    removeInstalledUpdates(installer.downloadDir(), desktopAppVersion())
    return GitHubUpdater(GitHubUpdater.REPO, desktopAppVersion(), platform, settings, installer).also { it.start() }
}

internal fun removeInstalledUpdates(dir: File, version: String): Int =
    AppUpdate.removeInstalledDownloads(dir, version)
