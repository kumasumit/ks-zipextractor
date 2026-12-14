package com.ks.zipextractor.desktop

import com.ks.zipextractor.archive.CompressionOption
import com.ks.zipextractor.archive.ConflictChoice
import com.ks.zipextractor.archive.ConflictChoiceResult
import com.ks.zipextractor.archive.CreateFormatOption
import com.ks.zipextractor.archive.GatewayError
import com.ks.zipextractor.settings.LanguageChoice
import com.ks.zipextractor.ui.OperationUiState
import com.ks.zipextractor.ui.ZipExtractorState
import com.ks.zipextractor.update.UpdateStatus
import java.io.File

/**
 * DEV-only automation hook (`ZIPEXTRACTOR_AUTOMATION_DIR`), so device tests drive the real window
 * without pixel clicks: the app reads `*.cmd` files from that folder in name order, runs each line
 * through the same [ZipExtractorState] actions the buttons, menus and dialogs call (the dialogs
 * still appear on screen), and renames the file to `*.done` with a `*.result` next to it. Never
 * active in PROD: [dir] returns null unless the build is DEV. Nothing is relaxed: the archive
 * engine's guards, prompts and passwords work exactly as when a person clicks.
 *
 * One command per line, arguments separated by `|` (never valid in a Windows path):
 * `open|<archive>`, `extract-smart`, `extract-to|<folder>`, `test`, `password|<text>`,
 * `password-cancel`, `conflict|overwrite|skip|rename|cancel[|all]`, `ratio|abort|continue`,
 * `dismiss`, `close-tab`, `home`, `theme|system|light|dark`, `language|system|en|hi`,
 * `settings|open|close`, `check-updates`, `window|<widthDp>|<heightDp>`, `quit`,
 * `create|zip|7z|tar.gz|<output>|<password or empty>|<input>[|<input>...]`,
 * and, run by the window's poller, `wait|<ms>` (until [isIdle]) and `wait-prompt|<ms>`
 * (until [hasPromptOrResult]).
 */
object DevAutomation {
    fun dir(isDev: Boolean, env: (String) -> String? = System::getenv): File? =
        if (isDev) env("ZIPEXTRACTOR_AUTOMATION_DIR")?.takeIf { it.isNotBlank() }?.let(::File) else null

    /** Pending command files, oldest name first. */
    fun pending(dir: File): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".cmd") }.orEmpty().sortedBy { it.name }

    /**
     * Takes a command file before it runs (renamed to `*.done`), so a file that quits the app is
     * never run again at the next start. Returns its lines, or null if another reader took it.
     */
    fun claim(cmd: File): List<String>? {
        val done = File(cmd.parentFile, cmd.name.removeSuffix(".cmd") + ".done")
        if (!cmd.renameTo(done)) return null
        return done.readLines()
    }

    fun resultFile(cmd: File): File = File(cmd.parentFile, cmd.name.removeSuffix(".cmd") + ".result")

    /**
     * True when nothing is loading or running and no question waits: what `wait|<ms>` waits for.
     * A finished operation's dialog (Done, Failed) counts as idle.
     */
    fun isIdle(app: ZipExtractorState): Boolean =
        app.activeTab?.isLoading != true &&
            app.operation !is OperationUiState.Running &&
            app.passwordPrompt == null && app.conflictPrompt == null && app.ratioPrompt == null

    /** True when a question (password, conflict, ratio) or a result waits: what `wait-prompt|<ms>` waits for. */
    fun hasPromptOrResult(app: ZipExtractorState): Boolean =
        app.passwordPrompt != null || app.conflictPrompt != null || app.ratioPrompt != null ||
            (app.operation != null && app.operation !is OperationUiState.Running) || app.noticeError != null

    class Hooks(
        val resize: (Int, Int) -> Unit = { _, _ -> },
        val quit: () -> Unit = {},
    )

    /** Runs one line; returns `ok` or `error: <reason>`. */
    fun run(app: ZipExtractorState, line: String, hooks: Hooks = Hooks()): String {
        val parts = line.trim().split('|')
        val args = parts.drop(1)
        fun arg(i: Int): String = args.getOrNull(i)?.trim() ?: throw IllegalArgumentException("missing argument ${i + 1}")
        return runCatching {
            when (parts[0].trim().lowercase()) {
                "" -> Unit
                "open" -> app.openArchive(arg(0))
                "extract-smart" -> app.extractSmart(app.activeTab ?: error("no archive open"))
                "extract-to" -> app.extractToDirectory(app.activeTab ?: error("no archive open"), arg(0))
                "test" -> app.testIntegrity(app.activeTab ?: error("no archive open"))
                "password" -> (app.passwordPrompt ?: error("no password prompt")).onSubmit(arg(0).toCharArray())
                "password-cancel" -> (app.passwordPrompt ?: error("no password prompt")).onCancel()
                "conflict" -> {
                    val choice = when (arg(0).lowercase()) {
                        "overwrite" -> ConflictChoice.OVERWRITE
                        "skip" -> ConflictChoice.SKIP
                        "rename" -> ConflictChoice.AUTO_RENAME
                        "cancel" -> ConflictChoice.CANCEL
                        else -> error("unknown conflict choice")
                    }
                    val prompt = app.conflictPrompt ?: error("no conflict prompt")
                    prompt.deferred.complete(ConflictChoiceResult(choice, args.getOrNull(1)?.trim() == "all"))
                }
                "ratio" -> {
                    val prompt = app.ratioPrompt ?: error("no ratio prompt")
                    prompt.deferred.complete(
                        when (arg(0).lowercase()) {
                            "continue" -> true
                            "abort" -> false
                            else -> error("unknown ratio choice")
                        },
                    )
                }
                "dismiss" -> {
                    app.dismissOperation()
                    app.noticeError = null
                }
                "close-tab" -> app.activeTab?.let { app.closeTab(it.id) }
                "home" -> app.selectHome()
                "theme" -> {
                    val id = arg(0).lowercase()
                    require(id in app.host.theme.choices) { "unknown theme" }
                    app.host.theme.select(id)
                }
                "language" -> app.chooseLanguage(
                    when (arg(0).lowercase()) {
                        "system" -> LanguageChoice.System
                        "en" -> LanguageChoice.English
                        "hi" -> LanguageChoice.Hindi
                        else -> error("unknown language")
                    },
                )
                "settings" -> app.showSettings = arg(0).lowercase() == "open"
                "choice" -> {
                    check(app.showSettings) { "Settings is closed" }
                    app.settingsOpenChoice = arg(0).lowercase().takeUnless { it == "none" }
                }
                "check-updates" -> {
                    val updates = app.updates ?: error("no updater")
                    app.showSettings = true
                    app.showUpdatesInSettings = true
                    updates.checkNow()
                }
                "window" -> hooks.resize(arg(0).toInt(), arg(1).toInt())
                "quit" -> hooks.quit()
                "create" -> create(app, arg(0), arg(1), args.getOrNull(2).orEmpty(), args.drop(3).map { it.trim() }.filter { it.isNotEmpty() })
                else -> error("unknown command")
            }
            "ok"
        }.getOrElse { "error: ${it.message ?: "failed"}" }
    }

    private fun create(app: ZipExtractorState, formatId: String, output: String, password: String, inputs: List<String>) {
        require(inputs.isNotEmpty()) { "no inputs" }
        val format = CreateFormatOption.entries.firstOrNull { it.id == formatId.lowercase() } ?: error("unknown format")
        app.openCreateDialog(inputs)
        val dlg = app.createDialog ?: error("create dialog did not open")
        require(dlg.inputs.size == inputs.size) { "an input does not exist" }
        app.updateCreateFormat(dlg, format)
        dlg.compression = CompressionOption.NORMAL
        dlg.outputPath = output
        dlg.outputManuallyEdited = true
        dlg.password = if (format.supportsEncryption) password else ""
        app.submitCreateArchive()
    }

    /** One JSON line with what a device test checks. */
    fun state(app: ZipExtractorState, menuTitles: List<String>, widthPx: Int, heightPx: Int, isDarkNow: Boolean): String {
        val op = app.operation
        val fields = linkedMapOf<String, Any?>(
            "activeTab" to app.activeTab?.displayName,
            "tabCount" to app.tabs.size,
            "tabLoading" to app.activeTab?.isLoading,
            "entryCount" to app.activeTab?.listing?.entries?.size,
            "settingsOpen" to app.showSettings,
            "settingsChoice" to app.settingsOpenChoice,
            "createOpen" to (app.createDialog != null),
            "language" to app.language,
            "languageChoice" to app.languageChoice.saved,
            "theme" to app.host.theme.selected,
            "dark" to isDarkNow,
            "menus" to menuTitles,
            "operation" to when (op) {
                null -> null
                is OperationUiState.Running -> "running-" + op.kind.name.lowercase()
                is OperationUiState.CompletedExtract -> "extracted"
                is OperationUiState.CompletedTest -> "tested"
                is OperationUiState.CompletedCreate -> "created"
                is OperationUiState.Failed -> "failed"
            },
            "error" to ((op as? OperationUiState.Failed)?.error ?: app.noticeError?.first)?.let(::errorCode),
            "extractedFiles" to (op as? OperationUiState.CompletedExtract)?.summary?.extractedFileCount,
            "skippedUnsafe" to (op as? OperationUiState.CompletedExtract)?.summary?.skippedUnsafeCount,
            "targetDir" to (op as? OperationUiState.CompletedExtract)?.summary?.targetDirectory,
            "bytesWritten" to (op as? OperationUiState.CompletedExtract)?.summary?.totalBytesWritten,
            "testedEntries" to (op as? OperationUiState.CompletedTest)?.summary?.entriesVerified,
            "createdPath" to (op as? OperationUiState.CompletedCreate)?.summary?.outputPath,
            "passwordPrompt" to (app.passwordPrompt != null),
            "passwordWrongAttempt" to app.passwordPrompt?.isWrongAttempt,
            "conflictPrompt" to app.conflictPrompt?.info?.entryName,
            "ratioPrompt" to app.ratioPrompt?.info?.ratio?.toLong(),
            "updateStatus" to app.updates?.status?.value?.let(::updateCode),
            "widthPx" to widthPx,
            "heightPx" to heightPx,
        )
        return fields.entries.joinToString(",", "{", "}") { (k, v) -> quote(k) + ":" + value(v) }
    }

    fun errorCode(error: GatewayError): String = when (error) {
        is GatewayError.UnsupportedFormat -> "unsupported-format"
        is GatewayError.NativeLibraryUnavailable -> "native-library-unavailable"
        is GatewayError.UnsupportedFeature -> "unsupported-feature"
        is GatewayError.PasswordRequired -> "password-required"
        is GatewayError.WrongPassword -> "wrong-password"
        is GatewayError.CorruptArchive -> "corrupt-archive"
        is GatewayError.SecurityViolation -> "security-violation"
        is GatewayError.QuotaExceeded -> "quota-exceeded"
        is GatewayError.SuspiciousRatio -> "suspicious-ratio"
        is GatewayError.EntryLimitExceeded -> "entry-limit-exceeded"
        is GatewayError.TargetExists -> "target-exists"
        GatewayError.Cancelled -> "cancelled"
        is GatewayError.IoError -> "io-error"
    }

    private fun updateCode(status: UpdateStatus): String = when (status) {
        UpdateStatus.Idle -> "idle"
        UpdateStatus.Checking -> "checking"
        UpdateStatus.DevBuild -> "dev-build"
        is UpdateStatus.UpToDate -> "up-to-date"
        is UpdateStatus.Available -> "available"
        is UpdateStatus.NoInstaller -> "no-installer"
        is UpdateStatus.Downloading -> "downloading"
        is UpdateStatus.Opened -> "opened"
        is UpdateStatus.Failed -> "failed"
    }

    private fun value(v: Any?): String = when (v) {
        null -> "null"
        is Boolean, is Int, is Long -> v.toString()
        is List<*> -> v.joinToString(",", "[", "]") { value(it) }
        else -> quote(v.toString())
    }

    private fun quote(s: String): String {
        val out = StringBuilder("\"")
        for (c in s) when {
            c == '"' -> out.append("\\\"")
            c == '\\' -> out.append("\\\\")
            c < ' ' -> out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> out.append(c)
        }
        return out.append('"').toString()
    }
}
