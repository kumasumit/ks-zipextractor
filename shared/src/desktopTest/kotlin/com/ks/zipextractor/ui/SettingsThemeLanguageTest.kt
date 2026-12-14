package com.ks.zipextractor.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.ks.zipextractor.archive.ArchiveGateway
import com.ks.zipextractor.settings.LanguageChoice
import com.ks.zipextractor.settings.MemorySettingsStore
import com.ks.zipextractor.theme.ThemeModeSetting
import com.ks.zipextractor.update.DevUpdateService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class SettingsHost(store: MemorySettingsStore) : PlatformHost {
    override val theme = ThemeModeSetting(store)
    override fun pickArchiveToOpen(onPicked: (String?) -> Unit) {}
    override fun pickExtractDestination(suggestedDir: String?, onPicked: (String?) -> Unit) {}
    override fun pickCreateInputsFiles(onPicked: (List<String>) -> Unit) {}
    override fun pickCreateInputFolder(onPicked: (String?) -> Unit) {}
    override fun pickCreateOutputFile(suggestedPath: String, formatExtension: String, onPicked: (String?) -> Unit) {}
    override fun openFolderInSystem(path: String) {}
}

/** A gateway the Settings dialog never calls: home screen needs only "no recents". */
internal val noGatewayForTests: ArchiveGateway = Proxy.newProxyInstance(
    ArchiveGateway::class.java.classLoader,
    arrayOf(ArchiveGateway::class.java),
) { _, method, _ ->
    when (method.returnType) {
        Boolean::class.javaPrimitiveType -> false
        String::class.java -> ""
        else -> null
    }
} as ArchiveGateway

/** Opens a Settings drop-down and picks one value, as a mouse user would. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.pick(key: String, id: String) {
    onNodeWithTag(settingChoiceTag(key)).performScrollTo().performClick()
    waitForIdle()
    onNodeWithTag(settingOptionTag(key, id)).performClick()
    waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
class SettingsThemeLanguageTest {
    private fun state(store: MemorySettingsStore = MemorySettingsStore()) = ZipExtractorState(
        gateway = noGatewayForTests,
        host = SettingsHost(store),
        settings = store,
        systemLanguages = listOf("en-IN"),
        updates = DevUpdateService("1.1.0-dev+test"),
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    // issue: ZE-001
    @Test
    fun settingsOpenedFromCheckForUpdatesShowsAScrollbarAndStillHasLanguageAndTheme() {
        for (size in listOf(480 to 360, 1080 to 700)) {
            runDesktopComposeUiTest(width = size.first, height = size.second) {
                val app = state().also {
                    it.showSettings = true
                    it.showUpdatesInSettings = true
                }
                setContent { ZipExtractorApp(app) }
                waitForIdle()
                onNodeWithTag(SETTINGS_SCROLLBAR_TAG).assertExists()
                onNodeWithTag(SETTINGS_LANGUAGE_TAG).performScrollTo().assertIsDisplayed()
                onNodeWithTag(SETTINGS_APPEARANCE_TAG).performScrollTo().assertIsDisplayed()
                onNodeWithTag(settingChoiceTag("theme")).performScrollTo().assertIsDisplayed()
                onNodeWithTag(settingChoiceTag("language")).performScrollTo().assertIsDisplayed()
            }
        }
    }

    @Test
    fun themeChoiceAppliesAtOnceAndIsRemembered() {
        val store = MemorySettingsStore()
        runDesktopComposeUiTest(width = 1080, height = 700) {
            val app = state(store).also { it.showSettings = true }
            setContent { ZipExtractorApp(app) }
            waitForIdle()
            assertEquals("system", app.host.theme.selected)
            onNodeWithTag(settingChoiceTag("theme")).performScrollTo().assertTextContains("System default", substring = true)
            pick("theme", "dark")
            assertEquals("dark", app.host.theme.selected)
            assertTrue(app.host.theme.isDark(systemIsDark = false))
            onNodeWithTag(settingChoiceTag("theme")).assertTextContains("Dark")
            pick("theme", "light")
            assertFalse(app.host.theme.isDark(systemIsDark = true))
            onNodeWithTag(settingChoiceTag("theme")).assertTextContains("Light")
        }
        // A new start (same store) remembers the choice.
        assertEquals("light", ThemeModeSetting(store).selected)
    }

    @Test
    fun languageChoiceSwitchesTheSettingsTextAtOnceAndIsRemembered() {
        val store = MemorySettingsStore()
        runDesktopComposeUiTest(width = 1080, height = 700) {
            val app = state(store).also { it.showSettings = true }
            setContent { ProvideLanguage(app.language) { ZipExtractorApp(app) } }
            waitForIdle()
            assertEquals("en", app.language)
            onNodeWithTag(settingChoiceTag("language")).performScrollTo().assertTextContains("(English)", substring = true)
            pick("language", "Hindi")
            assertEquals("hi", app.language)
            onNodeWithTag(settingChoiceTag("language")).assertTextContains("हिंदी")
            assertTrue(onAllNodesWithText("सेटिंग्स").fetchSemanticsNodes().isNotEmpty())
            assertTrue(onAllNodesWithText("Settings").fetchSemanticsNodes().isEmpty())
        }
        val again = state(store)
        assertEquals(LanguageChoice.Hindi, again.languageChoice)
        assertEquals("hi", again.language)
    }
}
