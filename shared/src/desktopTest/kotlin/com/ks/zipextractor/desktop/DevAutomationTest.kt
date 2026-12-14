package com.ks.zipextractor.desktop

import com.ks.zipextractor.archive.RealArchiveGateway
import com.ks.zipextractor.settings.MemorySettingsStore
import com.ks.zipextractor.theme.ThemeModeSetting
import com.ks.zipextractor.ui.PlatformHost
import com.ks.zipextractor.ui.ZipExtractorState
import com.ks.zipextractor.update.DevUpdateService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class AutoHost(store: MemorySettingsStore) : PlatformHost {
    override val isDev = true
    override val theme = ThemeModeSetting(store)
    override fun pickArchiveToOpen(onPicked: (String?) -> Unit) = error("automation never opens a picker")
    override fun pickExtractDestination(suggestedDir: String?, onPicked: (String?) -> Unit) = error("automation never opens a picker")
    override fun pickCreateInputsFiles(onPicked: (List<String>) -> Unit) = error("automation never opens a picker")
    override fun pickCreateInputFolder(onPicked: (String?) -> Unit) = error("automation never opens a picker")
    override fun pickCreateOutputFile(suggestedPath: String, formatExtension: String, onPicked: (String?) -> Unit) = error("automation never opens a picker")
    override fun openFolderInSystem(path: String) {}
}

class DevAutomationTest {
    private fun waitUntil(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "timed out waiting for $what" }
            Thread.sleep(50)
        }
    }

    private fun app(store: MemorySettingsStore = MemorySettingsStore()) = ZipExtractorState(
        gateway = RealArchiveGateway(),
        host = AutoHost(store),
        settings = store,
        systemLanguages = listOf("en"),
        updates = DevUpdateService("1.1.0-dev+test"),
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    @Test
    fun hookIsOffInProdAndOnlyReadsTheFolderInDev() {
        val env: (String) -> String? = { if (it == "ZIPEXTRACTOR_AUTOMATION_DIR") "/tmp/auto" else null }
        assertNull(DevAutomation.dir(isDev = false, env = env))
        assertEquals(File("/tmp/auto"), DevAutomation.dir(isDev = true, env = env))
        assertNull(DevAutomation.dir(isDev = true, env = { null }))
    }

    @Test
    fun themeLanguageAndSettingsCommandsUseTheAppsOwnActions() {
        val store = MemorySettingsStore()
        val app = app(store)
        assertEquals("ok", DevAutomation.run(app, "theme|dark"))
        assertEquals("dark", app.host.theme.selected)
        assertEquals("ok", DevAutomation.run(app, "language|hi"))
        assertEquals("hi", app.language)
        assertEquals("ok", DevAutomation.run(app, "settings|open"))
        assertTrue(app.showSettings)
        assertEquals("ok", DevAutomation.run(app, "choice|theme"))
        assertEquals("theme", app.settingsOpenChoice)
        assertTrue("\"settingsChoice\":\"theme\"" in DevAutomation.state(app, emptyList(), 1080, 700, isDarkNow = true))
        assertEquals("ok", DevAutomation.run(app, "choice|none"))
        assertEquals(null, app.settingsOpenChoice)
        assertTrue(DevAutomation.run(app, "theme|purple").startsWith("error"))
        assertTrue(DevAutomation.run(app, "rm -rf /").startsWith("error"))
        assertTrue(DevAutomation.run(app, "ratio|abort").startsWith("error"), "no question waits")
        val json = DevAutomation.state(app, listOf("फ़ाइल"), 1080, 700, isDarkNow = true)
        assertTrue("\"language\":\"hi\"" in json, json)
        assertTrue("\"theme\":\"dark\"" in json, json)
        assertTrue("\"dark\":true" in json, json)
        assertTrue("\"menus\":[\"फ़ाइल\"]" in json, json)
        // The choices are stored like a click stores them.
        assertEquals("dark", ThemeModeSetting(store).selected)
    }

    @Test
    fun openExtractAndCreateRunWithoutAnyPicker() {
        val temp = createTempDirectory("ks-ze-auto").toFile()
        try {
            val zip = File(temp, "in.zip")
            ZipOutputStream(zip.outputStream()).use { z ->
                z.putNextEntry(ZipEntry("hello.txt")); z.write("hi".toByteArray()); z.closeEntry()
            }
            val app = app()
            assertEquals("ok", DevAutomation.run(app, "open|${zip.absolutePath}"))
            waitUntil("listing") { app.activeTab?.listing != null }
            assertEquals(1, app.activeTab?.listing?.entries?.size)
            val out = File(temp, "out")
            assertEquals("ok", DevAutomation.run(app, "extract-to|${out.absolutePath}"))
            waitUntil("extract") { DevAutomation.isIdle(app) && DevAutomation.hasPromptOrResult(app) }
            assertTrue("\"operation\":\"extracted\"" in DevAutomation.state(app, emptyList(), 1, 1, false))
            assertEquals("hi", out.walkTopDown().first { it.name == "hello.txt" }.readText())
            assertEquals("ok", DevAutomation.run(app, "dismiss"))

            val made = File(temp, "made.7z")
            assertEquals("ok", DevAutomation.run(app, "create|7z|${made.absolutePath}|pw-test|${out.absolutePath}"))
            waitUntil("create") { DevAutomation.isIdle(app) && DevAutomation.hasPromptOrResult(app) }
            assertTrue(made.length() > 0)
            assertTrue("\"operation\":\"created\"" in DevAutomation.state(app, emptyList(), 1, 1, false))
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun aCommandFileIsTakenBeforeItRunsSoQuitNeverRepeatsAtTheNextStart() {
        val dir = createTempDirectory("ks-ze-claim").toFile()
        try {
            val cmd = File(dir, "0001.cmd").apply { writeText("theme|dark\nquit\n") }
            assertEquals(listOf(cmd), DevAutomation.pending(dir))
            assertEquals(listOf("theme|dark", "quit"), DevAutomation.claim(cmd))
            assertTrue(DevAutomation.pending(dir).isEmpty(), "a restarted app must not see the quit again")
            assertNull(DevAutomation.claim(cmd))
            assertEquals(File(dir, "0001.result"), DevAutomation.resultFile(cmd))
        } finally {
            dir.deleteRecursively()
        }
    }
}
