package com.ks.zipextractor.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PackagingConfigTest {
    private fun repoRoot(): File {
        var dir = File(System.getProperty("user.dir")).absoluteFile
        repeat(4) {
            if (File(dir, "ks-suite.json").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        error("Could not locate repository root from ${System.getProperty("user.dir")}")
    }

    @Test
    fun windowsDevUpgradeScriptAndGradleDependenciesArePresent() {
        val root = repoRoot()
        assertTrue(File(root, "scripts/msi-dev-upgrade.ps1").isFile)
        val winGradle = File(root, "desktop/windows/build.gradle.kts").readText()
        assertTrue(winGradle.contains("packageReleaseMsi"))
        assertTrue(winGradle.contains("createReleaseDistributable"))
        // Separate upgradeUuid between DEV and PROD
        val upgradeLine = winGradle.lines().first { it.contains("upgradeUuid") }
        val uuids = Regex("""[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}""")
            .findAll(upgradeLine)
            .map { it.value }
            .toList()
        assertTrue(uuids.size >= 2, "Expected both DEV and PROD upgradeUuid")
        assertNotEquals(uuids[0], uuids[1])
        // File associations only registered in PROD builds
        assertTrue(winGradle.contains("if (!dev)"))
    }

    @Test
    fun macPlistRegistersArchiveTypesAsAlternateOnly() {
        val root = repoRoot()
        val plist = File(root, "desktop/mac/packaging/document-types.plist").readText()
        assertTrue(plist.contains("<string>Alternate</string>"))
        assertFalse(plist.contains("<string>Owner</string>"))
        assertFalse(plist.contains("<string>Default</string>"))

        val macGradle = File(root, "desktop/mac/build.gradle.kts").readText()
        assertTrue(macGradle.contains("com.ks.zipextractor.dev"))
        assertTrue(macGradle.contains("com.ks.zipextractor"))
    }
}
