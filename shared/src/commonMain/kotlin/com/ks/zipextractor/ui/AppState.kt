package com.ks.zipextractor.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.ks.zipextractor.archive.DropAction
import com.ks.zipextractor.archive.ExtractSummary
import com.ks.zipextractor.archive.GatewayArchiveEntry
import com.ks.zipextractor.archive.GatewayError
import com.ks.zipextractor.archive.GatewayListing
import com.ks.zipextractor.archive.GatewayResult
import com.ks.zipextractor.archive.OpProgress
import com.ks.zipextractor.archive.RatioWarningInfo
import com.ks.zipextractor.archive.TestSummary
import com.ks.zipextractor.archive.classifyDroppedPaths
import com.ks.zipextractor.settings.ExtractionPreferences
import com.ks.zipextractor.settings.LanguageChoice
import com.ks.zipextractor.settings.RecentArchives
import com.ks.zipextractor.settings.SettingsStore
import com.ks.zipextractor.settings.extractionPreferences
import com.ks.zipextractor.settings.languageChoice
import com.ks.zipextractor.settings.resolveLanguage
import com.ks.zipextractor.settings.setDefaultConflictMode
import com.ks.zipextractor.settings.setLanguageChoice
import com.ks.zipextractor.settings.setPreserveMtime
import com.ks.zipextractor.settings.setSmartExtract
import com.ks.zipextractor.update.UpdateService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

enum class SortColumn { NAME, SIZE, COMPRESSED, RATIO, MODIFIED }

data class RecentArchiveItem(
    val path: String,
    val name: String,
    val location: String,
    val exists: Boolean,
)

/** Visible row in the browser table (synthesizes virtual folders if archive only lists nested files). */
data class BrowserRow(
    val fullPath: String,
    val name: String,
    val isDirectory: Boolean,
    val uncompressedSize: Long,
    val compressedSize: Long,
    val lastModifiedEpochMs: Long?,
    val isEncrypted: Boolean,
    val isSymlink: Boolean,
    val encryptionLabel: String,
    val entry: GatewayArchiveEntry?,
)

class ArchiveTabState(
    val id: String,
    val archivePath: String,
    val displayName: String,
) {
    var listing: GatewayListing? by mutableStateOf(null)
    var isLoading: Boolean by mutableStateOf(true)
    var loadError: GatewayError? by mutableStateOf(null)
    var currentFolder: String by mutableStateOf("")
    var filterQuery: String by mutableStateOf("")
    var sortColumn: SortColumn by mutableStateOf(SortColumn.NAME)
    var sortAscending: Boolean by mutableStateOf(true)
    var selectedPaths: Set<String> by mutableStateOf(emptySet())
    var sidebarExpanded: Boolean by mutableStateOf(true)

    // Ephemeral in-memory password for the lifetime of this tab ONLY; never saved to disk.
    private var sessionPassword: CharArray? = null

    fun setSessionPassword(chars: CharArray?) {
        sessionPassword?.fill('\u0000')
        sessionPassword = chars?.copyOf()
    }

    fun passwordCopyOrNull(): CharArray? = sessionPassword?.copyOf()

    fun clearSessionPassword() {
        sessionPassword?.fill('\u0000')
        sessionPassword = null
    }

    fun breadcrumbs(): List<Pair<String, String>> {
        if (currentFolder.isBlank()) return emptyList()
        val parts = currentFolder.split('/').filter { it.isNotBlank() }
        val result = mutableListOf<Pair<String, String>>()
        var acc = ""
        for (p in parts) {
            acc = if (acc.isEmpty()) p else "$acc/$p"
            result += p to acc
        }
        return result
    }

    fun visibleRows(): List<BrowserRow> {
        val currentListing = listing ?: return emptyList()
        val q = filterQuery.trim()
        val rawRows = if (q.isNotEmpty()) {
            currentListing.entries
                .filter { it.path.contains(q, ignoreCase = true) }
                .map {
                    val norm = it.path.trim('/')
                    BrowserRow(
                        fullPath = norm,
                        name = norm,
                        isDirectory = it.isDirectory,
                        uncompressedSize = it.uncompressedSize,
                        compressedSize = it.compressedSize,
                        lastModifiedEpochMs = it.lastModifiedEpochMs,
                        isEncrypted = it.isEncrypted,
                        isSymlink = it.isSymlink,
                        encryptionLabel = it.encryptionLabel,
                        entry = it,
                    )
                }
        } else {
            val prefix = if (currentFolder.isBlank()) "" else "${currentFolder.trim('/')}/"
            val folderBuckets = linkedMapOf<String, BrowserRow>()
            val fileRows = mutableListOf<BrowserRow>()
            for (entry in currentListing.entries) {
                val norm = entry.path.replace('\\', '/').trim('/')
                if (norm.isEmpty()) continue
                if (prefix.isNotEmpty() && !norm.startsWith(prefix)) continue
                val remainder = if (prefix.isEmpty()) norm else norm.removePrefix(prefix)
                if (remainder.isEmpty()) continue
                val slash = remainder.indexOf('/')
                if (slash >= 0 || entry.isDirectory) {
                    val childName = if (slash >= 0) remainder.substring(0, slash) else remainder
                    val folderFullPath = if (prefix.isEmpty()) childName else "$prefix$childName"
                    val existing = folderBuckets[folderFullPath]
                    if (existing == null) {
                        val sizeSum = if (!entry.isDirectory) entry.uncompressedSize else 0L
                        val compSum = if (!entry.isDirectory) entry.compressedSize else 0L
                        folderBuckets[folderFullPath] = BrowserRow(
                            fullPath = folderFullPath,
                            name = childName,
                            isDirectory = true,
                            uncompressedSize = sizeSum,
                            compressedSize = compSum,
                            lastModifiedEpochMs = entry.lastModifiedEpochMs,
                            isEncrypted = entry.isEncrypted,
                            isSymlink = entry.isSymlink && slash < 0,
                            encryptionLabel = entry.encryptionLabel,
                            entry = if (slash < 0) entry else null,
                        )
                    } else if (!entry.isDirectory) {
                        folderBuckets[folderFullPath] = existing.copy(
                            uncompressedSize = existing.uncompressedSize + entry.uncompressedSize.coerceAtLeast(0L),
                            compressedSize = existing.compressedSize + entry.compressedSize.coerceAtLeast(0L),
                            isEncrypted = existing.isEncrypted || entry.isEncrypted,
                        )
                    }
                } else {
                    fileRows += BrowserRow(
                        fullPath = norm,
                        name = remainder,
                        isDirectory = false,
                        uncompressedSize = entry.uncompressedSize,
                        compressedSize = entry.compressedSize,
                        lastModifiedEpochMs = entry.lastModifiedEpochMs,
                        isEncrypted = entry.isEncrypted,
                        isSymlink = entry.isSymlink,
                        encryptionLabel = entry.encryptionLabel,
                        entry = entry,
                    )
                }
            }
            folderBuckets.values + fileRows
        }

        val comparator = Comparator<BrowserRow> { a, b ->
            // Keep directories grouped first for clear archive browsing.
            if (a.isDirectory != b.isDirectory) return@Comparator if (a.isDirectory) -1 else 1
            val cmp = when (sortColumn) {
                SortColumn.NAME -> a.name.lowercase().compareTo(b.name.lowercase())
                SortColumn.SIZE -> a.uncompressedSize.compareTo(b.uncompressedSize)
                SortColumn.COMPRESSED -> a.compressedSize.compareTo(b.compressedSize)
                SortColumn.RATIO -> ratioValue(a).compareTo(ratioValue(b))
                SortColumn.MODIFIED -> (a.lastModifiedEpochMs ?: 0L).compareTo(b.lastModifiedEpochMs ?: 0L)
            }
            if (sortAscending) cmp else -cmp
        }
        return rawRows.sortedWith(comparator)
    }

    private fun ratioValue(row: BrowserRow): Double {
        if (row.uncompressedSize <= 0L) return -1.0
        return (row.uncompressedSize - row.compressedSize).toDouble() / row.uncompressedSize.toDouble()
    }

    fun toggleSort(column: SortColumn) {
        if (sortColumn == column) {
            sortAscending = !sortAscending
        } else {
            sortColumn = column
            sortAscending = column == SortColumn.NAME
        }
    }

    fun toggleSelect(fullPath: String) {
        selectedPaths = if (fullPath in selectedPaths) selectedPaths - fullPath else selectedPaths + fullPath
    }

    fun selectAllVisible() {
        selectedPaths = visibleRows().map { it.fullPath }.toSet()
    }

    fun clearSelection() {
        selectedPaths = emptySet()
    }

    fun selectedEntryCountAndBytes(): Pair<Int, Long> {
        val entries = listing?.entries ?: return 0 to 0L
        if (selectedPaths.isEmpty()) return 0 to 0L
        var count = 0
        var bytes = 0L
        for (e in entries) {
            if (!e.isDirectory && matchesSelected(e.path, selectedPaths)) {
                count++
                bytes += e.uncompressedSize.coerceAtLeast(0L)
            }
        }
        return count to bytes
    }
}

internal fun matchesSelected(entryPath: String, selected: Set<String>): Boolean {
    val norm = entryPath.replace('\\', '/').trim('/')
    return selected.any { sel -> norm == sel || norm.startsWith("$sel/") }
}

enum class OperationKind { EXTRACT, TEST, CREATE }

sealed interface OperationUiState {
    data class Running(
        val kind: OperationKind,
        val targetName: String,
        val progress: OpProgress,
        val startedAtMs: Long,
        val cancelHandle: CancelHandle,
    ) : OperationUiState

    data class CompletedExtract(val summary: ExtractSummary) : OperationUiState
    data class CompletedTest(val summary: TestSummary, val archiveName: String) : OperationUiState
    data class CompletedCreate(val summary: CreateSummary) : OperationUiState
    data class Failed(val error: GatewayError, val targetName: String) : OperationUiState
}

data class PasswordPromptState(
    val archiveName: String,
    val entryPath: String?,
    val isWrongAttempt: Boolean,
    val onSubmit: (CharArray) -> Unit,
    val onCancel: () -> Unit,
)

class ConflictPromptState(
    val info: ConflictInfo,
    val deferred: CompletableDeferred<ConflictChoiceResult>,
)

class RatioWarningPromptState(
    val info: RatioWarningInfo,
    val deferred: CompletableDeferred<Boolean>,
)

class CreateDialogState(
    initialInputs: List<CreateSourceItem>,
    initialOutputPath: String,
) {
    val inputs = mutableStateListOf<CreateSourceItem>().apply { addAll(initialInputs) }
    var format: CreateFormatOption by mutableStateOf(CreateFormatOption.ZIP)
    var compression: CompressionOption by mutableStateOf(CompressionOption.NORMAL)
    var password: String by mutableStateOf("")
    var encryptHeaders: Boolean by mutableStateOf(true)
    var outputPath: String by mutableStateOf(initialOutputPath)
    var outputManuallyEdited: Boolean by mutableStateOf(false)

    fun clearSensitive() {
        password = ""
    }
}

class ZipExtractorState(
    val gateway: ArchiveGateway,
    val host: PlatformHost,
    private val settings: SettingsStore,
    private val systemLanguages: List<String>,
    val updates: UpdateService? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    var languageChoice by mutableStateOf(settings.languageChoice())
        private set
    val language: String get() = resolveLanguage(languageChoice, systemLanguages)

    /** The Settings drop-down that is open now ("theme", "language", ...), or null. */
    var settingsOpenChoice by mutableStateOf<String?>(null)

    /** What "System language" resolves to now ("en" or "hi"), shown next to it in Settings. */
    val systemLanguage: String get() = resolveLanguage(LanguageChoice.System, systemLanguages)

    var extractionPrefs by mutableStateOf(settings.extractionPreferences())
        private set

    val tabs = mutableStateListOf<ArchiveTabState>()
    var activeTabId: String? by mutableStateOf(null)
    val activeTab: ArchiveTabState? get() = tabs.firstOrNull { it.id == activeTabId }

    var recentArchives by mutableStateOf(loadRecents())
        private set

    var isDragHovering: Boolean by mutableStateOf(false)
    var fullScreen: Boolean by mutableStateOf(false)
    var showSettings: Boolean by mutableStateOf(false)
    var showUpdatesInSettings: Boolean by mutableStateOf(false)

    var operation: OperationUiState? by mutableStateOf(null)
    var passwordPrompt: PasswordPromptState? by mutableStateOf(null)
    var conflictPrompt: ConflictPromptState? by mutableStateOf(null)
    var ratioPrompt: RatioWarningPromptState? by mutableStateOf(null)
    var createDialog: CreateDialogState? by mutableStateOf(null)
    var noticeError: Pair<GatewayError, String>? by mutableStateOf(null)

    private var activeOpJob: Job? = null
    private var nextTabSeq = 1

    fun chooseLanguage(choice: LanguageChoice) {
        languageChoice = choice
        settings.setLanguageChoice(choice)
    }

    fun setSmartExtractDefault(enabled: Boolean) {
        settings.setSmartExtract(enabled)
        extractionPrefs = extractionPrefs.copy(smartExtract = enabled)
    }

    fun setPreserveMtimeDefault(enabled: Boolean) {
        settings.setPreserveMtime(enabled)
        extractionPrefs = extractionPrefs.copy(preserveModificationTime = enabled)
    }

    fun setDefaultConflictMode(mode: DefaultConflictMode) {
        settings.setDefaultConflictMode(mode)
        extractionPrefs = extractionPrefs.copy(defaultConflictMode = mode)
    }

    fun refreshRecents() {
        recentArchives = loadRecents()
    }

    fun removeRecent(path: String) {
        RecentArchives.remove(settings, path)
        refreshRecents()
    }

    fun clearRecents() {
        RecentArchives.clear(settings)
        refreshRecents()
    }

    private fun loadRecents(): List<RecentArchiveItem> =
        RecentArchives.list(settings).map { path ->
            RecentArchiveItem(
                path = path,
                name = gateway.fileNameOf(path),
                location = host.shortenPath(gateway.parentOf(path).orEmpty()),
                exists = gateway.pathExists(path),
            )
        }

    fun pickAndOpenArchive() {
        host.pickArchiveToOpen { path ->
            if (path != null) openArchive(path)
        }
    }

    fun handleDroppedPaths(paths: List<String>) {
        isDragHovering = false
        when (val action = classifyDroppedPaths(paths, gateway::isArchivePath)) {
            is DropAction.OpenArchives -> action.paths.forEach { openArchive(it) }
            is DropAction.CreateFromInputs -> openCreateDialog(action.paths)
            null -> Unit
        }
    }

    fun openIncomingFiles(paths: List<String>) {
        if (paths.isEmpty()) return
        val clean = paths.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        val (archives, others) = clean.partition { !gateway.pathExists(it) || gateway.isArchivePath(it) }
        archives.forEach { openArchive(it) }
        if (others.isNotEmpty()) openCreateDialog(others)
    }

    fun openArchive(path: String) {
        val name = gateway.fileNameOf(path).ifBlank { path }
        if (!gateway.pathExists(path)) {
            noticeError = GatewayError.IoError("File not found") to name
            refreshRecents()
            return
        }
        val existing = tabs.firstOrNull { it.archivePath == path }
        if (existing != null) {
            activeTabId = existing.id
            if (existing.listing == null && !existing.isLoading) {
                loadTabListing(existing, password = existing.passwordCopyOrNull(), isRetry = false)
            }
            return
        }
        val tab = ArchiveTabState(
            id = "tab-${nextTabSeq++}",
            archivePath = path,
            displayName = name,
        )
        tabs.add(tab)
        activeTabId = tab.id
        loadTabListing(tab, password = null, isRetry = false)
    }

    private fun loadTabListing(tab: ArchiveTabState, password: CharArray?, isRetry: Boolean) {
        tab.isLoading = true
        tab.loadError = null
        scope.launch {
            val result = gateway.list(tab.archivePath, password = password)
            when (result) {
                is GatewayResult.Success -> {
                    tab.listing = result.value
                    tab.isLoading = false
                    tab.loadError = null
                    if (password != null) tab.setSessionPassword(password)
                    RecentArchives.record(settings, tab.archivePath)
                    refreshRecents()
                }
                is GatewayResult.Failure -> {
                    password?.fill('\u0000')
                    val err = result.error
                    if (err is GatewayError.PasswordRequired || err is GatewayError.WrongPassword) {
                        tab.isLoading = false
                        passwordPrompt = PasswordPromptState(
                            archiveName = tab.displayName,
                            entryPath = (err as? GatewayError.PasswordRequired)?.entryPath
                                ?: (err as? GatewayError.WrongPassword)?.entryPath,
                            isWrongAttempt = isRetry || err is GatewayError.WrongPassword,
                            onSubmit = { entered ->
                                passwordPrompt = null
                                loadTabListing(tab, entered, isRetry = true)
                            },
                            onCancel = {
                                passwordPrompt = null
                                tab.loadError = err
                                if (tab.listing == null) closeTab(tab.id)
                            },
                        )
                    } else {
                        tab.isLoading = false
                        tab.loadError = err
                        noticeError = err to tab.displayName
                    }
                }
            }
        }
    }

    fun selectHome() {
        activeTabId = null
    }

    fun selectTab(tabId: String) {
        if (tabs.any { it.id == tabId }) activeTabId = tabId
    }

    fun closeTab(tabId: String) {
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index < 0) return
        val removed = tabs.removeAt(index)
        removed.clearSessionPassword()
        if (activeTabId == tabId) {
            activeTabId = tabs.getOrNull(index.coerceAtMost(tabs.lastIndex))?.id
        }
    }

    fun closeAllTabsOnExit() {
        tabs.forEach { it.clearSessionPassword() }
        tabs.clear()
        createDialog?.clearSensitive()
    }

    fun extractSmart(tab: ArchiveTabState) {
        val dest = gateway.defaultExtractDirectoryFor(tab.archivePath)
        runExtract(tab, destinationDir = dest, selectedPaths = null, smartExtract = true)
    }

    fun extractTo(tab: ArchiveTabState) {
        val suggested = gateway.defaultExtractDirectoryFor(tab.archivePath)
        host.pickExtractDestination(suggested) { chosen ->
            if (chosen != null) {
                runExtract(
                    tab = tab,
                    destinationDir = chosen,
                    selectedPaths = null,
                    smartExtract = extractionPrefs.smartExtract,
                )
            }
        }
    }

    /** Extract To with the folder already chosen (what the folder picker returns). */
    fun extractToDirectory(tab: ArchiveTabState, destinationDir: String) {
        runExtract(tab, destinationDir = destinationDir, selectedPaths = null, smartExtract = extractionPrefs.smartExtract)
    }

    fun extractSelected(tab: ArchiveTabState) {
        val selection = tab.selectedPaths
        if (selection.isEmpty()) return
        val suggested = gateway.defaultExtractDirectoryFor(tab.archivePath)
        host.pickExtractDestination(suggested) { chosen ->
            if (chosen != null) {
                runExtract(
                    tab = tab,
                    destinationDir = chosen,
                    selectedPaths = selection,
                    smartExtract = false,
                )
            }
        }
    }

    private fun runExtract(
        tab: ArchiveTabState,
        destinationDir: String,
        selectedPaths: Set<String>?,
        smartExtract: Boolean,
        overridePassword: CharArray? = null,
        isWrongRetry: Boolean = false,
    ) {
        if (activeOpJob?.isActive == true) return
        val passwordToUse = overridePassword ?: tab.passwordCopyOrNull()
        val cancel = gateway.createCancelHandle()
        val started = clockMs()
        operation = OperationUiState.Running(
            kind = OperationKind.EXTRACT,
            targetName = tab.displayName,
            progress = OpProgress(0, tab.listing?.entries?.size ?: 0, 0L, tab.listing?.totalUncompressedSize ?: 0L, ""),
            startedAtMs = started,
            cancelHandle = cancel,
        )
        activeOpJob = scope.launch {
            var sessionApplyAll: ConflictChoice? = null
            val res = gateway.extract(
                path = tab.archivePath,
                destinationDir = destinationDir,
                selectedPaths = selectedPaths,
                smartExtract = smartExtract,
                preserveMtime = extractionPrefs.preserveModificationTime,
                defaultConflictMode = extractionPrefs.defaultConflictMode,
                password = passwordToUse,
                cancelHandle = cancel,
                onProgress = { progress ->
                    val current = operation
                    if (current is OperationUiState.Running) {
                        operation = current.copy(progress = progress)
                    }
                },
                onConflict = { info ->
                    sessionApplyAll?.let { return@extract ConflictChoiceResult(it, applyToAll = true) }
                    val deferred = CompletableDeferred<ConflictChoiceResult>()
                    conflictPrompt = ConflictPromptState(info, deferred)
                    val decision = try {
                        deferred.await()
                    } finally {
                        conflictPrompt = null
                    }
                    if (decision.applyToAll && decision.choice != ConflictChoice.CANCEL) {
                        sessionApplyAll = decision.choice
                    }
                    decision
                },
                onRatioWarning = { info ->
                    val deferred = CompletableDeferred<Boolean>()
                    ratioPrompt = RatioWarningPromptState(info, deferred)
                    try {
                        deferred.await()
                    } finally {
                        ratioPrompt = null
                    }
                },
            )
            when (res) {
                is GatewayResult.Success -> {
                    if (overridePassword != null) tab.setSessionPassword(overridePassword)
                    passwordToUse?.fill('\u0000')
                    operation = OperationUiState.CompletedExtract(res.value)
                }
                is GatewayResult.Failure -> {
                    passwordToUse?.fill('\u0000')
                    val err = res.error
                    if (err is GatewayError.PasswordRequired || err is GatewayError.WrongPassword) {
                        operation = null
                        val entry = (err as? GatewayError.PasswordRequired)?.entryPath
                            ?: (err as? GatewayError.WrongPassword)?.entryPath
                        passwordPrompt = PasswordPromptState(
                            archiveName = tab.displayName,
                            entryPath = entry,
                            isWrongAttempt = isWrongRetry || err is GatewayError.WrongPassword,
                            onSubmit = { entered ->
                                passwordPrompt = null
                                runExtract(tab, destinationDir, selectedPaths, smartExtract, entered, isRetryFlag(err))
                            },
                            onCancel = { passwordPrompt = null },
                        )
                    } else {
                        operation = OperationUiState.Failed(err, tab.displayName)
                    }
                }
            }
        }
    }

    private fun isRetryFlag(err: GatewayError): Boolean = err is GatewayError.WrongPassword

    fun testIntegrity(tab: ArchiveTabState, overridePassword: CharArray? = null, isWrongRetry: Boolean = false) {
        if (activeOpJob?.isActive == true) return
        val passwordToUse = overridePassword ?: tab.passwordCopyOrNull()
        val cancel = gateway.createCancelHandle()
        val started = clockMs()
        operation = OperationUiState.Running(
            kind = OperationKind.TEST,
            targetName = tab.displayName,
            progress = OpProgress(0, tab.listing?.entries?.size ?: 0, 0L, tab.listing?.totalUncompressedSize ?: 0L, ""),
            startedAtMs = started,
            cancelHandle = cancel,
        )
        activeOpJob = scope.launch {
            val res = gateway.testIntegrity(
                path = tab.archivePath,
                password = passwordToUse,
                cancelHandle = cancel,
                onProgress = { progress ->
                    val current = operation
                    if (current is OperationUiState.Running) {
                        operation = current.copy(progress = progress)
                    }
                },
                onRatioWarning = { info ->
                    val deferred = CompletableDeferred<Boolean>()
                    ratioPrompt = RatioWarningPromptState(info, deferred)
                    try {
                        deferred.await()
                    } finally {
                        ratioPrompt = null
                    }
                },
            )
            when (res) {
                is GatewayResult.Success -> {
                    if (overridePassword != null) tab.setSessionPassword(overridePassword)
                    passwordToUse?.fill('\u0000')
                    operation = OperationUiState.CompletedTest(res.value, tab.displayName)
                }
                is GatewayResult.Failure -> {
                    passwordToUse?.fill('\u0000')
                    val err = res.error
                    if (err is GatewayError.PasswordRequired || err is GatewayError.WrongPassword) {
                        operation = null
                        val entry = (err as? GatewayError.PasswordRequired)?.entryPath
                            ?: (err as? GatewayError.WrongPassword)?.entryPath
                        passwordPrompt = PasswordPromptState(
                            archiveName = tab.displayName,
                            entryPath = entry,
                            isWrongAttempt = isWrongRetry || err is GatewayError.WrongPassword,
                            onSubmit = { entered ->
                                passwordPrompt = null
                                testIntegrity(tab, entered, isRetryFlag(err))
                            },
                            onCancel = { passwordPrompt = null },
                        )
                    } else {
                        operation = OperationUiState.Failed(err, tab.displayName)
                    }
                }
            }
        }
    }

    fun openCreateDialog(prefillPaths: List<String> = emptyList()) {
        val items = prefillPaths
            .distinct()
            .filter { gateway.pathExists(it) }
            .map { p ->
                CreateSourceItem(
                    sourcePath = p,
                    displayName = gateway.fileNameOf(p).ifBlank { p },
                    isDirectory = gateway.isDirectory(p),
                )
            }
        val first = items.firstOrNull()
        val suggestedOutput = if (first != null) {
            val parent = gateway.parentOf(first.sourcePath)
            val base = if (first.isDirectory) first.displayName else first.displayName.substringBeforeLast('.').ifBlank { first.displayName }
            val fileName = "$base${CreateFormatOption.ZIP.extension}"
            if (parent != null) gateway.joinPath(parent, fileName) else fileName
        } else {
            ""
        }
        createDialog = CreateDialogState(items, suggestedOutput)
    }

    fun addCreateFiles() {
        val dlg = createDialog ?: return
        host.pickCreateInputsFiles { paths ->
            addInputsToCreateDialog(dlg, paths)
        }
    }

    fun addCreateFolder() {
        val dlg = createDialog ?: return
        host.pickCreateInputFolder { path ->
            if (path != null) addInputsToCreateDialog(dlg, listOf(path))
        }
    }

    private fun addInputsToCreateDialog(dlg: CreateDialogState, paths: List<String>) {
        val existing = dlg.inputs.map { it.sourcePath }.toSet()
        for (p in paths) {
            if (p !in existing && gateway.pathExists(p)) {
                dlg.inputs.add(CreateSourceItem(p, gateway.fileNameOf(p), gateway.isDirectory(p)))
            }
        }
        if (dlg.outputPath.isBlank() && dlg.inputs.isNotEmpty()) {
            val first = dlg.inputs.first()
            val parent = gateway.parentOf(first.sourcePath)
            val base = if (first.isDirectory) first.displayName else first.displayName.substringBeforeLast('.').ifBlank { first.displayName }
            val fileName = "$base${dlg.format.extension}"
            dlg.outputPath = if (parent != null) gateway.joinPath(parent, fileName) else fileName
        }
    }

    fun updateCreateFormat(dlg: CreateDialogState, newFormat: CreateFormatOption) {
        dlg.format = newFormat
        if (!newFormat.supportsEncryption) {
            dlg.password = ""
        }
        if (dlg.outputPath.isNotBlank() && !dlg.outputManuallyEdited) {
            val dir = gateway.parentOf(dlg.outputPath)
            val name = gateway.fileNameOf(dlg.outputPath)
            val stem = gateway.stripArchiveExtension(name).ifBlank { "archive" }
            val updatedName = "$stem${newFormat.extension}"
            dlg.outputPath = if (dir != null) gateway.joinPath(dir, updatedName) else updatedName
        }
    }

    fun browseCreateOutput(dlg: CreateDialogState) {
        val suggested = dlg.outputPath.ifBlank { "archive${dlg.format.extension}" }
        host.pickCreateOutputFile(suggested, dlg.format.extension) { chosen ->
            if (chosen != null) {
                dlg.outputPath = chosen
                dlg.outputManuallyEdited = true
            }
        }
    }

    fun submitCreateArchive() {
        val dlg = createDialog ?: return
        if (dlg.inputs.isEmpty() || dlg.outputPath.isBlank() || activeOpJob?.isActive == true) return
        val inputsSnapshot = dlg.inputs.toList()
        val format = dlg.format
        val level = dlg.compression
        val rawOutput = dlg.outputPath.trim()
        val outputPath = if (rawOutput.lowercase().endsWith(format.extension)) rawOutput else "$rawOutput${format.extension}"
        val pwChars = dlg.password.takeIf { format.supportsEncryption && it.isNotEmpty() }?.toCharArray()
        val encryptHeaders = dlg.encryptHeaders && format == CreateFormatOption.SEVEN_Z && pwChars != null
        dlg.clearSensitive()
        createDialog = null

        val cancel = gateway.createCancelHandle()
        val started = clockMs()
        val name = gateway.fileNameOf(outputPath).ifBlank { outputPath }
        operation = OperationUiState.Running(
            kind = OperationKind.CREATE,
            targetName = name,
            progress = OpProgress(0, inputsSnapshot.size, 0L, 0L, ""),
            startedAtMs = started,
            cancelHandle = cancel,
        )
        activeOpJob = scope.launch {
            val res = gateway.create(
                outputPath = outputPath,
                inputs = inputsSnapshot,
                format = format,
                level = level,
                password = pwChars,
                encryptSevenZipHeaders = encryptHeaders,
                cancelHandle = cancel,
                onProgress = { progress ->
                    val current = operation
                    if (current is OperationUiState.Running) {
                        operation = current.copy(progress = progress)
                    }
                },
            )
            pwChars?.fill('\u0000')
            operation = when (res) {
                is GatewayResult.Success -> OperationUiState.CompletedCreate(res.value)
                is GatewayResult.Failure -> OperationUiState.Failed(res.error, name)
            }
        }
    }

    fun dismissCreateDialog() {
        createDialog?.clearSensitive()
        createDialog = null
    }

    fun cancelRunningOperation() {
        val op = operation
        if (op is OperationUiState.Running) {
            op.cancelHandle.cancel()
        }
    }

    fun dismissOperation() {
        if (operation !is OperationUiState.Running) {
            operation = null
        }
    }
}
