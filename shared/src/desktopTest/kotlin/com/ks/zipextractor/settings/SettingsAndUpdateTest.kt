package com.ks.zipextractor.settings

import com.ks.zipextractor.archive.DefaultConflictMode
import com.ks.zipextractor.theme.ThemeModeSetting
import com.ks.zipextractor.update.DevUpdateService
import com.ks.zipextractor.update.GitHubUpdater
import com.ks.zipextractor.update.UpdateStatus
import com.ks.zipextractor.update.readAtMost
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsAndUpdateTest {
    @Test
    fun languageChoiceResolvesSupportedLocalesAndPersists() {
        val store = MemorySettingsStore()
        assertEquals(LanguageChoice.System, store.languageChoice())
        assertEquals("en", resolveLanguage(LanguageChoice.System, listOf("en-US")))
        assertEquals("hi", resolveLanguage(LanguageChoice.System, listOf("hi-IN", "en")))
        assertEquals("en", resolveLanguage(LanguageChoice.System, listOf("fr-FR")))

        store.setLanguageChoice(LanguageChoice.Hindi)
        assertEquals(LanguageChoice.Hindi, store.languageChoice())
        assertEquals("hi", resolveLanguage(store.languageChoice(), listOf("en-US")))
    }

    @Test
    fun themeModeSettingPersistsAndFollowsSystemInSystemMode() {
        val store = MemorySettingsStore()
        val theme = ThemeModeSetting(store)
        assertEquals("system", theme.selected)
        assertTrue(theme.isDark(true))
        assertFalse(theme.isDark(false))

        theme.select("dark")
        assertEquals("dark", theme.selected)
        assertTrue(theme.isDark(false))

        theme.select("light")
        assertEquals("light", theme.selected)
        assertFalse(theme.isDark(true))

        // Reloading from store retains choice
        assertEquals("light", ThemeModeSetting(store).selected)
    }

    @Test
    fun extractionPreferencesPersistWithoutAnyPasswordStorage() {
        val store = MemorySettingsStore()
        assertTrue(store.extractionPreferences().smartExtract)
        assertTrue(store.extractionPreferences().preserveModificationTime)
        assertEquals(DefaultConflictMode.PROMPT, store.extractionPreferences().defaultConflictMode)

        store.setSmartExtract(false)
        store.setPreserveMtime(false)
        store.setDefaultConflictMode(DefaultConflictMode.AUTO_RENAME)

        val reloaded = store.extractionPreferences()
        assertFalse(reloaded.smartExtract)
        assertFalse(reloaded.preserveModificationTime)
        assertEquals(DefaultConflictMode.AUTO_RENAME, reloaded.defaultConflictMode)
    }

    @Test
    fun devUpdateServiceReportsDevBuildAfterCheck() = runTest {
        val service = DevUpdateService("0.1.0-dev+abc1234", scope = this)
        assertTrue(service.isDevBuild)
        assertEquals(UpdateStatus.Idle, service.status.value)
        service.checkNow()
        assertEquals(UpdateStatus.Checking, service.status.value)
        testScheduler.advanceUntilIdle()
        assertEquals(UpdateStatus.DevBuild, service.status.value)
    }

    @Test
    fun githubRepoAndReadAtMostEnforceBounds() {
        assertEquals("kumasumit/ks-zipextractor", GitHubUpdater.REPO)
        val ok = readAtMost(ByteArrayInputStream("hello".toByteArray()), max = 10)
        assertEquals("hello", ok.decodeToString())

        val capped = readAtMost(ByteArrayInputStream("exceeds-limit".toByteArray()), max = 5)
        assertEquals("excee", capped.decodeToString())
    }

    @Test
    fun installedUpdatesCleanerDeletesOldAndCurrentButKeepsNewerAndUnrelated() {
        val dir = createTempDirectory("ks-upd-clean").toFile()
        try {
            val oldInstaller = File(dir, "ks-zipextractor-v0.9.0-macos-arm64.dmg").apply { writeText("dmg") }
            val currentInstaller = File(dir, "ks-zipextractor-v1.0.0-windows-x64.msi").apply { writeText("msi") }
            val newerInstaller = File(dir, "ks-zipextractor-v1.1.0-macos-arm64.dmg").apply { writeText("dmg") }
            val unrelated = File(dir, "notes.txt").apply { writeText("keep") }
            com.ks.zipextractor.desktop.removeInstalledUpdates(dir, "1.0.0")
            assertFalse(oldInstaller.exists())
            assertFalse(currentInstaller.exists())
            assertTrue(newerInstaller.exists())
            assertTrue(unrelated.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
