package com.ks.zipextractor.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.ks.zipextractor.archive.ArchiveGateway
import com.ks.zipextractor.archive.DefaultConflictMode
import com.ks.zipextractor.settings.MemorySettingsStore
import com.ks.zipextractor.update.DevUpdateService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Suite rule "Settings choices" (owner, 2026-12-14): every choice on the Settings page is a drop-down. */
@OptIn(ExperimentalTestApi::class)
class SettingsDropdownTest {
    private val keys = listOf("language", "theme", "smart-extract", "preserve-mtime", "conflict")

    private val noGateway: ArchiveGateway = Proxy.newProxyInstance(
        ArchiveGateway::class.java.classLoader,
        arrayOf(ArchiveGateway::class.java),
    ) { _, method, _ ->
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            String::class.java -> ""
            else -> null
        }
    } as ArchiveGateway

    private fun state(store: MemorySettingsStore, languages: List<String> = listOf("en-IN")) = ZipExtractorState(
        gateway = noGateway,
        host = SettingsHost(store),
        settings = store,
        systemLanguages = languages,
        updates = DevUpdateService("1.1.0-dev+test"),
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    @Test
    fun everyChoiceIsADropDownShowingItsValueWithNoRadioButtonsOrSwitchesLeft() {
        runDesktopComposeUiTest(width = 1080, height = 700) {
            val app = state(MemorySettingsStore()).also { it.showSettings = true }
            setContent { ProvideLanguage(app.language) { ZipExtractorApp(app) } }
            waitForIdle()
            keys.forEach { onNodeWithTag(settingChoiceTag(it)).performScrollTo().assertIsDisplayed() }
            onNodeWithTag(settingChoiceTag("language")).assertTextContains("Same as the system (English)")
            onNodeWithTag(settingChoiceTag("theme")).assertTextContains("System default", substring = true)
            onNodeWithTag(settingChoiceTag("smart-extract")).assertTextContains("On")
            onNodeWithTag(settingChoiceTag("conflict")).assertTextContains("Ask every time")
            for (role in listOf(Role.RadioButton, Role.Switch, Role.Checkbox)) {
                val left = onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, role)).fetchSemanticsNodes()
                assertTrue(left.isEmpty(), "$role still on the Settings page")
            }
        }
    }

    @Test
    fun theOpenListChecksTheChosenValueAndKeyboardOpensPicksAndCloses() {
        val store = MemorySettingsStore()
        runDesktopComposeUiTest(width = 1080, height = 700) {
            val app = state(store).also { it.showSettings = true }
            setContent { ZipExtractorApp(app) }
            waitForIdle()
            val anchor = onNodeWithTag(settingChoiceTag("conflict")).performScrollTo()
            anchor.performSemanticsAction(SemanticsActions.RequestFocus)
            anchor.performKeyInput { pressKey(Key.DirectionDown) }
            waitForIdle()
            onNodeWithTag(settingOptionTag("conflict", "prompt"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "selected"))
            onNodeWithTag(settingOptionTag("conflict", "skip"))
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
            // The chosen value has the focus; Down twice moves to Overwrite, Enter picks it.
            onNodeWithTag(settingOptionTag("conflict", "prompt")).assertIsFocused()
            onNodeWithTag(settingOptionTag("conflict", "prompt")).performKeyInput {
                pressKey(Key.DirectionDown)
                pressKey(Key.DirectionDown)
            }
            waitForIdle()
            onNodeWithTag(settingOptionTag("conflict", "overwrite")).assertIsFocused().performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
            assertTrue(onAllNodesWithTag(settingOptionTag("conflict", "skip")).fetchSemanticsNodes().isEmpty(), "list closes after a pick")
            assertEquals(DefaultConflictMode.OVERWRITE, app.extractionPrefs.defaultConflictMode)
            onNodeWithTag(settingChoiceTag("conflict")).assertTextContains("Overwrite")

            val theme = onNodeWithTag(settingChoiceTag("theme")).performScrollTo()
            theme.performSemanticsAction(SemanticsActions.RequestFocus)
            theme.performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
            onNodeWithTag(settingOptionTag("theme", "dark")).performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            assertTrue(onAllNodesWithTag(settingOptionTag("theme", "dark")).fetchSemanticsNodes().isEmpty(), "Escape closes")
            assertEquals("system", app.host.theme.selected, "Escape changes nothing")
            assertTrue(app.showSettings, "Escape on the list leaves Settings open")

            pick("smart-extract", "off")
            pick("preserve-mtime", "off")
            assertFalse(app.extractionPrefs.smartExtract)
        }
        val again = state(store)
        assertEquals(DefaultConflictMode.OVERWRITE, again.extractionPrefs.defaultConflictMode)
        assertFalse(again.extractionPrefs.smartExtract)
        assertFalse(again.extractionPrefs.preserveModificationTime)
    }

    @Test
    fun hindiShowsHindiValuesAndSystemLanguageResolvesToHindi() {
        runDesktopComposeUiTest(width = 1080, height = 700) {
            val app = state(MemorySettingsStore(), languages = listOf("hi-IN")).also { it.showSettings = true }
            setContent { ProvideLanguage(app.language) { ZipExtractorApp(app) } }
            waitForIdle()
            assertEquals("hi", app.language)
            onNodeWithTag(settingChoiceTag("language")).performScrollTo().assertTextContains("(हिंदी)", substring = true)
            onNodeWithTag(settingChoiceTag("smart-extract")).performScrollTo().assertTextContains("चालू")
            pick("smart-extract", "off")
            onNodeWithTag(settingChoiceTag("smart-extract")).assertTextContains("बंद")
        }
    }

    @Test
    fun atTheSmallestWindowEveryDropDownFitsAndOpens() {
        for ((w, h) in listOf(480 to 360, 600 to 450)) {
            runDesktopComposeUiTest(width = w, height = h) {
                val app = state(MemorySettingsStore()).also { it.showSettings = true }
                setContent { ZipExtractorApp(app) }
                waitForIdle()
                keys.forEach { key ->
                    val node = onNodeWithTag(settingChoiceTag(key)).performScrollTo().assertIsDisplayed()
                    val b = node.fetchSemanticsNode().boundsInRoot
                    assertTrue(b.left >= 0f && b.right <= w && b.width > 60f, "$key cut off at ${w}x$h: $b")
                }
                pick("theme", "dark")
                assertEquals("dark", app.host.theme.selected)
            }
        }
    }
}
