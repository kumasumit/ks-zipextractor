package com.ks.zipextractor.state

import com.ks.zipextractor.archive.ArchiveGateway
import com.ks.zipextractor.archive.CancelHandle
import com.ks.zipextractor.archive.CompressionOption
import com.ks.zipextractor.archive.ConflictChoice
import com.ks.zipextractor.archive.ConflictChoiceResult
import com.ks.zipextractor.archive.ConflictInfo
import com.ks.zipextractor.archive.CreateFormatOption
import com.ks.zipextractor.archive.CreateSourceItem
import com.ks.zipextractor.archive.CreateSummary
import com.ks.zipextractor.archive.DefaultConflictMode
import com.ks.zipextractor.archive.ExtractSummary
import com.ks.zipextractor.archive.FormatCap
import com.ks.zipextractor.archive.GatewayArchiveEntry
import com.ks.zipextractor.archive.GatewayError
import com.ks.zipextractor.archive.GatewayListing
import com.ks.zipextractor.archive.GatewayResult
import com.ks.zipextractor.archive.GatewayTreeNode
import com.ks.zipextractor.archive.OpProgress
import com.ks.zipextractor.archive.RatioWarningInfo
import com.ks.zipextractor.archive.TestSummary
import com.ks.zipextractor.settings.MemorySettingsStore
import com.ks.zipextractor.ui.OperationUiState
import com.ks.zipextractor.ui.PlatformHost
import com.ks.zipextractor.ui.SortColumn
import com.ks.zipextractor.ui.ZipExtractorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private object FakeHost : PlatformHost {
    override fun pickArchiveToOpen(onPicked: (String?) -> Unit) {}
    override fun pickExtractDestination(suggestedDir: String?, onPicked: (String?) -> Unit) {}
    override fun pickCreateInputsFiles(onPicked: (List<String>) -> Unit) {}
    override fun pickCreateInputFolder(onPicked: (String?) -> Unit) {}
    override fun pickCreateOutputFile(suggestedPath: String, formatExtension: String, onPicked: (String?) -> Unit) {}
    override fun openFolderInSystem(path: String) {}
}

private class FakeCancel : CancelHandle {
    override var isCancelled: Boolean = false
    override fun cancel() { isCancelled = true }
}

private class FakeGateway : ArchiveGateway {
    val existing = mutableSetOf("/tmp/a.zip", "/tmp/b.7z", "/tmp/secret.7z", "/tmp/folder", "/tmp/note.txt")
    val dirPaths = mutableSetOf("/tmp/folder")
    var requiredPassword: String? = "s3cr3t!"
    var conflictCalls = 0
    var triggerConflicts: Int = 0
    var triggerRatioWarning: Boolean = false
    var ratioContinueSeen: Boolean? = null

    private fun sampleListing(path: String): GatewayListing = GatewayListing(
        formatId = if (path.endsWith(".7z")) "7z" else "zip",
        entries = listOf(
            GatewayArchiveEntry("docs/zebra.txt", "zebra.txt", false, 200, 100, 1000L),
            GatewayArchiveEntry("docs/alpha.txt", "alpha.txt", false, 1000, 200, 3000L, isEncrypted = true, encryptionLabel = "AES-256"),
            GatewayArchiveEntry("root.md", "root.md", false, 50, 40, 2000L),
        ),
        totalUncompressedSize = 1250,
        totalCompressedSize = 340,
        isHeaderEncrypted = path.endsWith("secret.7z"),
        hasEncryptedEntries = true,
        rootTree = GatewayTreeNode(
            name = "",
            fullPath = "",
            children = listOf(GatewayTreeNode("docs", "docs", emptyList(), 2, 1200, isDirectory = true)),
            fileCount = 3,
            totalUncompressedSize = 1250,
            isDirectory = true,
        ),
    )

    override fun isArchivePath(path: String) = path.endsWith(".zip") || path.endsWith(".7z")
    override fun capabilities() = mapOf("zip" to FormatCap("zip", true, true, true))
    override fun stripArchiveExtension(fileName: String) = fileName.substringBeforeLast('.')
    override fun defaultExtractDirectoryFor(archivePath: String) = archivePath.substringBeforeLast('/')
    override fun pathExists(path: String) = path in existing
    override fun isDirectory(path: String) = path in dirPaths
    override fun fileNameOf(path: String) = path.substringAfterLast('/')
    override fun parentOf(path: String) = path.substringBeforeLast('/').takeIf { it.isNotEmpty() }
    override fun joinPath(parent: String, child: String) = "$parent/$child"
    override fun createCancelHandle() = FakeCancel()

    override suspend fun list(path: String, password: CharArray?, cancelHandle: CancelHandle?): GatewayResult<GatewayListing> {
        if (path.endsWith("secret.7z")) {
            val pw = password?.concatToString()
            if (pw == null) return GatewayResult.Failure(GatewayError.PasswordRequired(headerEncrypted = true))
            if (pw != requiredPassword) return GatewayResult.Failure(GatewayError.WrongPassword())
        }
        return GatewayResult.Success(sampleListing(path))
    }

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
    ): GatewayResult<ExtractSummary> {
        if (triggerRatioWarning) {
            val cont = onRatioWarning(RatioWarningInfo("bomb.bin", 10_000_000, 1024, 9765.0))
            ratioContinueSeen = cont
            if (!cont) return GatewayResult.Failure(GatewayError.SuspiciousRatio("bomb.bin", 9765.0))
        }
        repeat(triggerConflicts) { idx ->
            conflictCalls++
            onConflict(ConflictInfo("file$idx.txt", "docs/file$idx.txt", "$destinationDir/file$idx.txt"))
        }
        onProgress(OpProgress(2, 2, 1250, 1250, "docs/alpha.txt"))
        return GatewayResult.Success(ExtractSummary("zip", destinationDir, 2, 0, 0, 1250, smartExtract))
    }

    override suspend fun testIntegrity(
        path: String,
        password: CharArray?,
        cancelHandle: CancelHandle?,
        onProgress: (OpProgress) -> Unit,
        onRatioWarning: suspend (RatioWarningInfo) -> Boolean,
    ): GatewayResult<TestSummary> = GatewayResult.Success(TestSummary("zip", 3, 1250))

    override suspend fun create(
        outputPath: String,
        inputs: List<CreateSourceItem>,
        format: CreateFormatOption,
        level: CompressionOption,
        password: CharArray?,
        encryptSevenZipHeaders: Boolean,
        cancelHandle: CancelHandle?,
        onProgress: (OpProgress) -> Unit,
    ): GatewayResult<CreateSummary> = GatewayResult.Success(CreateSummary(outputPath, format.id, inputs.size, 1000, 400))
}

class TabAndStateTest {
    private fun makeApp(gateway: FakeGateway = FakeGateway(), store: MemorySettingsStore = MemorySettingsStore()): ZipExtractorState =
        ZipExtractorState(gateway, FakeHost, store, listOf("en"), scope = CoroutineScope(Dispatchers.Unconfined))

    @Test
    fun multiTabOpenFocusCloseAndRecentsWorkCorrectly() {
        val gateway = FakeGateway()
        val store = MemorySettingsStore()
        val app = makeApp(gateway, store)

        app.openArchive("/tmp/a.zip")
        app.openArchive("/tmp/b.7z")
        assertEquals(2, app.tabs.size)
        assertEquals("b.7z", app.activeTab?.displayName)

        // Opening existing tab switches focus without duplicating
        app.openArchive("/tmp/a.zip")
        assertEquals(2, app.tabs.size)
        assertEquals("a.zip", app.activeTab?.displayName)

        // Missing-file detection in recents
        gateway.existing.remove("/tmp/b.7z")
        app.refreshRecents()
        val missing = app.recentArchives.first { it.path == "/tmp/b.7z" }
        assertFalse(missing.exists)

        app.removeRecent("/tmp/b.7z")
        assertEquals(1, app.recentArchives.size)
        app.clearRecents()
        assertTrue(app.recentArchives.isEmpty())

        app.closeTab(app.tabs.first().id)
        assertEquals(1, app.tabs.size)
        assertEquals("b.7z", app.activeTab?.displayName)
        app.selectHome()
        assertNull(app.activeTabId)
    }

    @Test
    fun passwordPromptNeverPersistsToSettingsAndZeroesOnTabClose() {
        val gateway = FakeGateway()
        val store = MemorySettingsStore()
        val app = makeApp(gateway, store)

        app.openArchive("/tmp/secret.7z")
        val prompt = assertNotNull(app.passwordPrompt)
        assertFalse(prompt.isWrongAttempt)

        prompt.onSubmit("wrong".toCharArray())
        val retryPrompt = assertNotNull(app.passwordPrompt)
        assertTrue(retryPrompt.isWrongAttempt)

        retryPrompt.onSubmit("s3cr3t!".toCharArray())
        assertNull(app.passwordPrompt)
        val tab = assertNotNull(app.activeTab)
        assertNotNull(tab.listing)
        assertEquals("s3cr3t!", tab.passwordCopyOrNull()?.concatToString())

        // Zero password persistence guarantee
        assertFalse(store.snapshot().values.any { it.contains("s3cr3t") })

        app.closeTab(tab.id)
        assertNull(tab.passwordCopyOrNull())
    }

    @Test
    fun browserFilteringSortingAndMultiSelection() {
        val app = makeApp()
        app.openArchive("/tmp/a.zip")
        val tab = assertNotNull(app.activeTab)

        // Root shows synthesized `docs` folder first, then `root.md`
        val rootRows = tab.visibleRows()
        assertEquals(listOf("docs", "root.md"), rootRows.map { it.name })

        tab.currentFolder = "docs"
        assertEquals(listOf("alpha.txt", "zebra.txt"), tab.visibleRows().map { it.name })

        // Sort by SIZE starts descending (largest first: alpha 1000, zebra 200), then toggles ascending
        tab.toggleSort(SortColumn.SIZE)
        assertEquals(listOf("alpha.txt", "zebra.txt"), tab.visibleRows().map { it.name })
        tab.toggleSort(SortColumn.SIZE)
        assertEquals(listOf("zebra.txt", "alpha.txt"), tab.visibleRows().map { it.name })

        // Live filter searches recursively across paths
        tab.filterQuery = "root"
        assertEquals(listOf("root.md"), tab.visibleRows().map { it.name })
        tab.filterQuery = ""

        tab.selectAllVisible()
        val (count, bytes) = tab.selectedEntryCountAndBytes()
        assertEquals(2, count)
        assertEquals(1200L, bytes)
    }

    @Test
    fun dragDropClassificationOpensArchivesOrPrefillsCreateDialog() {
        val gateway = FakeGateway()
        val app = makeApp(gateway)

        app.handleDroppedPaths(listOf("/tmp/a.zip", "/tmp/b.7z"))
        assertEquals(2, app.tabs.size)
        assertNull(app.createDialog)

        app.handleDroppedPaths(listOf("/tmp/folder", "/tmp/note.txt"))
        val dlg = assertNotNull(app.createDialog)
        assertEquals(2, dlg.inputs.size)
        assertEquals("/tmp/folder.zip", dlg.outputPath)

        app.updateCreateFormat(dlg, CreateFormatOption.TAR_GZ)
        assertEquals("/tmp/folder.tar.gz", dlg.outputPath)
        assertEquals("", dlg.password)
    }

    @Test
    fun conflictApplyAllAndRatioWarningDialogsResolveCleanly() = runTest {
        val gateway = FakeGateway().apply {
            triggerConflicts = 3
            triggerRatioWarning = true
        }
        val app = makeApp(gateway)
        app.openArchive("/tmp/a.zip")
        val tab = assertNotNull(app.activeTab)

        app.extractSmart(tab)
        val ratio = assertNotNull(app.ratioPrompt)
        ratio.deferred.complete(true)

        // Apply-to-all answers 3 conflicts with a single user prompt
        val conflict = assertNotNull(app.conflictPrompt)
        conflict.deferred.complete(ConflictChoiceResult(ConflictChoice.OVERWRITE, applyToAll = true))

        assertTrue(gateway.ratioContinueSeen == true)
        assertEquals(3, gateway.conflictCalls)
        assertIs<OperationUiState.CompletedExtract>(app.operation)
    }
}
