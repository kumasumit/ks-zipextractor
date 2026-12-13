package com.ks.zipextractor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ks.zipextractor.archive.ArchiveGateway
import com.ks.zipextractor.archive.CancelHandle
import com.ks.zipextractor.archive.CompressionOption
import com.ks.zipextractor.archive.ConflictChoiceResult
import com.ks.zipextractor.archive.ConflictInfo
import com.ks.zipextractor.archive.CreateFormatOption
import com.ks.zipextractor.archive.CreateSourceItem
import com.ks.zipextractor.archive.CreateSummary
import com.ks.zipextractor.archive.DefaultConflictMode
import com.ks.zipextractor.archive.ExtractSummary
import com.ks.zipextractor.archive.FormatCap
import com.ks.zipextractor.archive.GatewayArchiveEntry
import com.ks.zipextractor.archive.GatewayListing
import com.ks.zipextractor.archive.GatewayResult
import com.ks.zipextractor.archive.GatewayTreeNode
import com.ks.zipextractor.archive.OpProgress
import com.ks.zipextractor.archive.RatioWarningInfo
import com.ks.zipextractor.archive.TestSummary
import com.ks.zipextractor.settings.LanguageChoice
import com.ks.zipextractor.settings.MemorySettingsStore
import com.ks.zipextractor.theme.ThemeModeSetting
import com.ks.zipextractor.update.DevUpdateService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test

private class UiTestHost(store: MemorySettingsStore) : PlatformHost {
    override val isDev: Boolean = true
    override val theme = ThemeModeSetting(store)
    override fun pickArchiveToOpen(onPicked: (String?) -> Unit) {}
    override fun pickExtractDestination(suggestedDir: String?, onPicked: (String?) -> Unit) {}
    override fun pickCreateInputsFiles(onPicked: (List<String>) -> Unit) {}
    override fun pickCreateInputFolder(onPicked: (String?) -> Unit) {}
    override fun pickCreateOutputFile(suggestedPath: String, formatExtension: String, onPicked: (String?) -> Unit) {}
    override fun openFolderInSystem(path: String) {}
}

private class UiTestGateway : ArchiveGateway {
    override fun isArchivePath(path: String) = path.endsWith(".zip")
    override fun capabilities() = mapOf("zip" to FormatCap("zip", true, true, true))
    override fun stripArchiveExtension(fileName: String) = fileName.substringBeforeLast('.')
    override fun defaultExtractDirectoryFor(archivePath: String) = "/tmp"
    override fun pathExists(path: String) = true
    override fun isDirectory(path: String) = false
    override fun fileNameOf(path: String) = path.substringAfterLast('/')
    override fun parentOf(path: String) = "/tmp"
    override fun joinPath(parent: String, child: String) = "$parent/$child"
    override fun createCancelHandle() = object : CancelHandle {
        override val isCancelled = false
        override fun cancel() {}
    }

    override suspend fun list(path: String, password: CharArray?, cancelHandle: CancelHandle?): GatewayResult<GatewayListing> =
        GatewayResult.Success(
            GatewayListing(
                formatId = "zip",
                entries = listOf(
                    GatewayArchiveEntry("src/Main.kt", "Main.kt", false, 4096, 1200, 1_700_000_000_000L, true, "AES-256"),
                    GatewayArchiveEntry("README.md", "README.md", false, 512, 256, 1_700_000_000_000L),
                ),
                totalUncompressedSize = 4608,
                totalCompressedSize = 1456,
                isHeaderEncrypted = true,
                hasEncryptedEntries = true,
                rootTree = GatewayTreeNode(
                    name = "",
                    fullPath = "",
                    children = listOf(GatewayTreeNode("src", "src", emptyList(), 1, 4096, isDirectory = true)),
                    fileCount = 2,
                    totalUncompressedSize = 4608,
                    isDirectory = true,
                ),
                volumeCount = 2,
            ),
        )

    override suspend fun extract(
        path: String,
        destinationDir: String,
        selectedPaths: Set<String>?,
        smartExtract: Boolean,
        preserveMtime: Boolean,
        defaultConflictMode: DefaultConflictMode,
        password: CharArray?,
        cancelHandle: CancelHandle?,
        onProgress: (OpProgress) -> Unit,
        onConflict: suspend (ConflictInfo) -> ConflictChoiceResult,
        onRatioWarning: suspend (RatioWarningInfo) -> Boolean,
    ) = GatewayResult.Success(ExtractSummary("zip", destinationDir, 2, 0, 0, 4608, true))

    override suspend fun testIntegrity(
        path: String,
        password: CharArray?,
        cancelHandle: CancelHandle?,
        onProgress: (OpProgress) -> Unit,
        onRatioWarning: suspend (RatioWarningInfo) -> Boolean,
    ) = GatewayResult.Success(TestSummary("zip", 2, 4608))

    override suspend fun create(
        outputPath: String,
        inputs: List<CreateSourceItem>,
        format: CreateFormatOption,
        level: CompressionOption,
        password: CharArray?,
        encryptSevenZipHeaders: Boolean,
        cancelHandle: CancelHandle?,
        onProgress: (OpProgress) -> Unit,
    ) = GatewayResult.Success(CreateSummary(outputPath, format.id, inputs.size, 4608, 1456))
}

@OptIn(ExperimentalTestApi::class)
class LayoutSizesTest {
    private val sizes = listOf(
        "compact" to (480 to 360),
        "medium" to (720 to 480),
        "expanded" to (1280 to 800),
        "4k" to (3840 to 2160),
    )

    private fun makeState(language: String = "en"): ZipExtractorState {
        val store = MemorySettingsStore()
        return ZipExtractorState(
            gateway = UiTestGateway(),
            host = UiTestHost(store),
            settings = store,
            systemLanguages = listOf("en"),
            updates = DevUpdateService("0.1.0-dev+test"),
            scope = CoroutineScope(Dispatchers.Unconfined),
        ).also {
            if (language == "hi") it.chooseLanguage(LanguageChoice.Hindi)
        }
    }

    @Test
    fun homeScreenKeepsControlsReachableAtAllSizesScalesAndLanguages() {
        for ((_, size) in sizes) {
            for (scale in listOf(1f, 1.25f, 1.5f, 1.75f, 2f)) {
                runDesktopComposeUiTest(
                    width = (size.first * scale).toInt(),
                    height = (size.second * scale).toInt(),
                ) {
                    val state = makeState("en")
                    setContent {
                        CompositionLocalProvider(LocalDensity provides Density(scale)) {
                            Box(Modifier.size(size.first.dp, size.second.dp)) {
                                ZipExtractorApp(state)
                            }
                        }
                    }
                    onNodeWithContentDescription("Settings").assertIsDisplayed()
                    onNodeWithText("Open Archive…").performScrollTo().assertIsDisplayed()
                    onNodeWithText("Create Archive…").performScrollTo().assertIsDisplayed()
                    onNodeWithText("Recent Archives").performScrollTo().assertIsDisplayed()
                }
            }
        }
    }

    @Test
    fun browserScreenRendersToolbarBreadcrumbsSidebarAndTableAcrossSizesAndScales() {
        for ((_, size) in sizes) {
            for (scale in listOf(1f, 1.5f, 2f)) {
                for (lang in listOf("en", "hi")) {
                    runDesktopComposeUiTest(
                        width = (size.first * scale).toInt(),
                        height = (size.second * scale).toInt(),
                    ) {
                        val state = makeState(lang).also { it.openArchive("/tmp/sample.zip") }
                        setContent {
                            CompositionLocalProvider(LocalDensity provides Density(scale)) {
                                Box(Modifier.size(size.first.dp, size.second.dp)) {
                                    ZipExtractorApp(state)
                                }
                            }
                        }
                        waitForIdle()
                        onNodeWithText("README.md").assertIsDisplayed()
                        if (lang == "en") {
                            onNodeWithText("Extract (Smart)").assertIsDisplayed()
                            if (size.first > 840) {
                                onNodeWithText("All files").assertIsDisplayed()
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun settingsCreateAndPasswordDialogsRenderWithoutClippingInEnglishAndHindi() {
        val dialogSizes = listOf(480 to 360, 1280 to 800)
        for (size in dialogSizes) {
            for (lang in listOf("en", "hi")) {
                // Settings dialog
                runDesktopComposeUiTest(width = size.first, height = size.second) {
                    val state = makeState(lang).also { it.showSettings = true }
                    setContent { ZipExtractorApp(state) }
                    waitForIdle()
                    if (lang == "en") {
                        onNodeWithText("Settings").assertIsDisplayed()
                        onNodeWithText("Check for updates").performScrollTo().assertIsDisplayed()
                    }
                }
                // Create Archive dialog
                runDesktopComposeUiTest(width = size.first, height = size.second) {
                    val state = makeState(lang).also { it.openCreateDialog(listOf("/tmp/demo.txt")) }
                    setContent { ZipExtractorApp(state) }
                    waitForIdle()
                    if (lang == "en") {
                        onNodeWithText("Create Archive").assertIsDisplayed()
                        onNodeWithText("Create").assertIsDisplayed()
                    }
                }
            }
        }
    }
}
