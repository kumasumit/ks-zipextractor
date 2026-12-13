package com.ks.zipextractor.archive

import com.ks.utility.archive.ArchiveDetector
import com.ks.utility.archive.ArchiveEngine
import com.ks.utility.archive.ArchiveEntry
import com.ks.utility.archive.ArchiveError
import com.ks.utility.archive.ArchiveFormat
import com.ks.utility.archive.ArchiveResult
import com.ks.utility.archive.ArchiveSource
import com.ks.utility.archive.ArchiveTreeNode
import com.ks.utility.archive.ArchiveWarning
import com.ks.utility.archive.CancellationToken
import com.ks.utility.archive.CompressionLevel
import com.ks.utility.archive.ConflictDecision
import com.ks.utility.archive.ConflictHandler
import com.ks.utility.archive.ConflictPolicy
import com.ks.utility.archive.CreateEncryption
import com.ks.utility.archive.CreateInput
import com.ks.utility.archive.CreateOptions
import com.ks.utility.archive.EncryptionMethod
import com.ks.utility.archive.ExtractOptions
import com.ks.utility.archive.ProgressListener
import com.ks.utility.archive.RatioWarningHandler
import com.ks.utility.archive.SecurityOptions
import com.ks.zipextractor.ui.matchesSelected
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

private class EngineCancelHandle : CancelHandle {
    val token = CancellationToken()
    override val isCancelled: Boolean get() = token.isCancelled
    override fun cancel() = token.cancel()
}

/** [ArchiveGateway] backed directly by `com.ks.utility.archive.ArchiveEngine`. */
class RealArchiveGateway : ArchiveGateway {
    override fun isArchivePath(path: String): Boolean {
        val p = runCatching { Path.of(path) }.getOrNull() ?: return false
        if (Files.isDirectory(p)) return false
        if (Files.isRegularFile(p)) {
            return ArchiveEngine.detect(p) != null
        }
        return ArchiveDetector.isArchiveFileName(p.fileName?.toString().orEmpty())
    }

    override fun capabilities(): Map<String, FormatCap> =
        ArchiveEngine.capabilities().formats.entries.associate { (fmt, cap) ->
            fmt.id to FormatCap(fmt.id, cap.canExtract, cap.canCreate, cap.supportsEncryption)
        }

    override fun stripArchiveExtension(fileName: String): String =
        ArchiveDetector.stripArchiveExtension(fileName)

    override fun defaultExtractDirectoryFor(archivePath: String): String {
        val p = Path.of(archivePath).toAbsolutePath().normalize()
        return p.parent?.toString() ?: File(".").absolutePath
    }

    override fun pathExists(path: String): Boolean =
        runCatching { Files.exists(Path.of(path)) }.getOrDefault(false)

    override fun isDirectory(path: String): Boolean =
        runCatching { Files.isDirectory(Path.of(path)) }.getOrDefault(false)

    override fun fileNameOf(path: String): String =
        runCatching { Path.of(path).fileName?.toString().orEmpty() }.getOrDefault(File(path).name)

    override fun parentOf(path: String): String? =
        runCatching { Path.of(path).toAbsolutePath().parent?.toString() }.getOrNull()

    override fun joinPath(parent: String, child: String): String =
        Path.of(parent).resolve(child).toString()

    override fun createCancelHandle(): CancelHandle = EngineCancelHandle()

    private fun sourceFor(path: String): Pair<ArchiveSource, Int> {
        val p = Path.of(path)
        val volumes = ArchiveEngine.discoverVolumes(p)
        return if (volumes.size > 1) {
            ArchiveSource.MultiVolume(volumes) to volumes.size
        } else {
            ArchiveSource.File(p) to 1
        }
    }

    override suspend fun list(
        path: String,
        password: CharArray?,
        cancelHandle: CancelHandle?,
    ): GatewayResult<GatewayListing> {
        val (source, volCount) = sourceFor(path)
        val token = (cancelHandle as? EngineCancelHandle)?.token
        return when (val res = ArchiveEngine.list(source, password, token)) {
            is ArchiveResult.Success -> {
                val l = res.value
                GatewayResult.Success(
                    GatewayListing(
                        formatId = l.format.id,
                        entries = l.entries.map(::toGatewayEntry),
                        totalUncompressedSize = l.totalUncompressedSize,
                        totalCompressedSize = l.totalCompressedSize,
                        isHeaderEncrypted = l.isHeaderEncrypted,
                        hasEncryptedEntries = l.hasEncryptedEntries,
                        rootTree = toGatewayTree(l.rootTree),
                        volumeCount = volCount,
                        warnings = l.warnings.map(::warningLabel),
                    ),
                )
            }
            is ArchiveResult.Failure -> GatewayResult.Failure(toGatewayError(res.error, fileNameOf(path)))
        }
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
        val (source, _) = sourceFor(path)
        val token = (cancelHandle as? EngineCancelHandle)?.token
        val policy = when (defaultConflictMode) {
            DefaultConflictMode.PROMPT -> ConflictPolicy.PROMPT
            DefaultConflictMode.AUTO_RENAME -> ConflictPolicy.AUTO_RENAME
            DefaultConflictMode.OVERWRITE -> ConflictPolicy.OVERWRITE
            DefaultConflictMode.SKIP -> ConflictPolicy.SKIP
        }
        val filter: ((ArchiveEntry) -> Boolean)? = selectedPaths?.let { sel ->
            { entry -> matchesSelected(entry.path, sel) }
        }
        val options = ExtractOptions(
            password = password,
            entryFilter = filter,
            smartExtract = smartExtract,
            conflictPolicy = policy,
            conflictHandler = if (policy == ConflictPolicy.PROMPT) {
                ConflictHandler { entry, target ->
                    val name = entry.path.replace('\\', '/').trimEnd('/').substringAfterLast('/')
                    val res = onConflict(ConflictInfo(name.ifBlank { entry.path }, entry.path, target.toString()))
                    when (res.choice) {
                        ConflictChoice.OVERWRITE -> ConflictDecision.OVERWRITE
                        ConflictChoice.SKIP -> ConflictDecision.SKIP
                        ConflictChoice.AUTO_RENAME -> ConflictDecision.AUTO_RENAME
                        ConflictChoice.CANCEL -> ConflictDecision.CANCEL
                    }
                }
            } else {
                null
            },
            preserveModificationTime = preserveMtime,
            security = SecurityOptions(
                ratioWarningHandler = RatioWarningHandler { entry, uncomp, comp, ratio ->
                    onRatioWarning(RatioWarningInfo(entry.path, uncomp, comp, ratio))
                },
            ),
            cancellationToken = token,
            progressListener = ProgressListener { p ->
                onProgress(OpProgress(p.entriesProcessed, p.totalEntries, p.bytesProcessed, p.totalExpectedBytes, p.currentEntryPath))
            },
        )
        return when (val res = ArchiveEngine.extract(source, Path.of(destinationDir), options)) {
            is ArchiveResult.Success -> {
                val r = res.value
                GatewayResult.Success(
                    ExtractSummary(
                        formatId = r.format.id,
                        targetDirectory = r.targetDirectory.toString(),
                        extractedFileCount = r.extractedFiles.size,
                        skippedUnsafeCount = r.skippedUnsafeEntries.size,
                        skippedConflictCount = r.skippedConflicts.size,
                        totalBytesWritten = r.totalBytesWritten,
                        usedSmartSubfolder = r.smartExtractPlan?.usedSubfolder == true,
                    ),
                )
            }
            is ArchiveResult.Failure -> GatewayResult.Failure(toGatewayError(res.error, fileNameOf(path)))
        }
    }

    override suspend fun testIntegrity(
        path: String,
        password: CharArray?,
        cancelHandle: CancelHandle?,
        onProgress: (OpProgress) -> Unit,
        onRatioWarning: suspend (RatioWarningInfo) -> Boolean,
    ): GatewayResult<TestSummary> {
        val (source, _) = sourceFor(path)
        val token = (cancelHandle as? EngineCancelHandle)?.token
        val security = SecurityOptions(
            ratioWarningHandler = RatioWarningHandler { entry, uncomp, comp, ratio ->
                onRatioWarning(RatioWarningInfo(entry.path, uncomp, comp, ratio))
            },
        )
        val listener = ProgressListener { p ->
            onProgress(OpProgress(p.entriesProcessed, p.totalEntries, p.bytesProcessed, p.totalExpectedBytes, p.currentEntryPath))
        }
        return when (val res = ArchiveEngine.test(source, password, security, token, listener)) {
            is ArchiveResult.Success -> {
                val r = res.value
                GatewayResult.Success(TestSummary(r.format.id, r.entriesVerified, r.totalBytesVerified))
            }
            is ArchiveResult.Failure -> GatewayResult.Failure(toGatewayError(res.error, fileNameOf(path)))
        }
    }

    override suspend fun create(
        outputPath: String,
        inputs: List<CreateSourceItem>,
        format: CreateFormatOption,
        level: CompressionOption,
        password: CharArray?,
        encryptSevenZipHeaders: Boolean,
        cancelHandle: CancelHandle?,
        onProgress: (OpProgress) -> Unit,
    ): GatewayResult<CreateSummary> {
        val engineFormat = when (format) {
            CreateFormatOption.ZIP -> ArchiveFormat.ZIP
            CreateFormatOption.SEVEN_Z -> ArchiveFormat.SEVEN_Z
            CreateFormatOption.TAR_GZ -> ArchiveFormat.TAR_GZ
        }
        val engineLevel = when (level) {
            CompressionOption.FAST -> CompressionLevel.FAST
            CompressionOption.NORMAL -> CompressionLevel.NORMAL
            CompressionOption.BEST -> CompressionLevel.BEST
        }
        val encryption = when {
            password == null || password.isEmpty() -> CreateEncryption.None
            format == CreateFormatOption.ZIP -> CreateEncryption.WinZipAes256(password)
            format == CreateFormatOption.SEVEN_Z -> CreateEncryption.SevenZipAes256(password, encryptSevenZipHeaders)
            else -> CreateEncryption.None
        }
        val engineInputs = inputs.map { CreateInput(Path.of(it.sourcePath)) }
        val token = (cancelHandle as? EngineCancelHandle)?.token
        val options = CreateOptions(
            format = engineFormat,
            compressionLevel = engineLevel,
            encryption = encryption,
            followSymlinks = false,
            cancellationToken = token,
            progressListener = ProgressListener { p ->
                onProgress(OpProgress(p.entriesProcessed, p.totalEntries, p.bytesProcessed, p.totalExpectedBytes, p.currentEntryPath))
            },
        )
        return when (val res = ArchiveEngine.create(Path.of(outputPath), engineInputs, options)) {
            is ArchiveResult.Success -> {
                val r = res.value
                GatewayResult.Success(
                    CreateSummary(
                        outputPath = r.outputPath.toString(),
                        formatId = r.format.id,
                        entryCount = r.entryCount,
                        totalUncompressedBytes = r.totalUncompressedBytes,
                        archiveSizeBytes = r.archiveSizeBytes,
                    ),
                )
            }
            is ArchiveResult.Failure -> GatewayResult.Failure(toGatewayError(res.error, fileNameOf(outputPath)))
        }
    }

    private fun toGatewayEntry(e: ArchiveEntry): GatewayArchiveEntry {
        val norm = e.path.replace('\\', '/').trimEnd('/')
        val name = norm.substringAfterLast('/')
        return GatewayArchiveEntry(
            path = e.path,
            name = name.ifBlank { e.path },
            isDirectory = e.isDirectory,
            uncompressedSize = e.uncompressedSize,
            compressedSize = e.compressedSize,
            lastModifiedEpochMs = e.lastModifiedEpochMs,
            isEncrypted = e.isEncrypted,
            encryptionLabel = when (e.encryptionMethod) {
                EncryptionMethod.NONE -> ""
                EncryptionMethod.ZIP_CRYPTO -> "ZipCrypto"
                EncryptionMethod.WINZIP_AES_128 -> "AES-128"
                EncryptionMethod.WINZIP_AES_192 -> "AES-192"
                EncryptionMethod.WINZIP_AES_256 -> "AES-256"
                EncryptionMethod.SEVEN_Z_AES_256 -> "7z AES-256"
                EncryptionMethod.RAR -> "RAR"
                EncryptionMethod.UNKNOWN -> "Encrypted"
            },
            compressionMethod = e.compressionMethod,
            isSymlink = e.isSymlink,
            isSpecialEntry = e.isSpecialEntry,
        )
    }

    private fun toGatewayTree(node: ArchiveTreeNode): GatewayTreeNode = GatewayTreeNode(
        name = node.name,
        fullPath = node.fullPath,
        children = node.children.map(::toGatewayTree),
        fileCount = node.fileCount,
        totalUncompressedSize = node.totalUncompressedSize,
        isDirectory = node.entry?.isDirectory ?: true,
    )

    private fun warningLabel(w: ArchiveWarning): String = when (w) {
        is ArchiveWarning.SkippedUnsafeEntry -> "${w.entryPath} (${w.reason.name})"
        is ArchiveWarning.SuspiciousCompressionRatio -> "${w.entryPath} (${w.ratio.toInt()}x)"
        is ArchiveWarning.GeneralWarning -> w.code
    }

    private fun toGatewayError(err: ArchiveError, nameHint: String): GatewayError = when (err) {
        is ArchiveError.UnsupportedFormat -> GatewayError.UnsupportedFormat(err.hint ?: nameHint)
        is ArchiveError.NativeLibraryUnavailable -> GatewayError.NativeLibraryUnavailable(err.platform, err.detail ?: err.format.id)
        is ArchiveError.UnsupportedFeature -> GatewayError.UnsupportedFeature(err.feature)
        is ArchiveError.PasswordRequired -> GatewayError.PasswordRequired(err.headerEncrypted, err.entryPath)
        is ArchiveError.WrongPassword -> GatewayError.WrongPassword(err.entryPath)
        is ArchiveError.AuthenticationFailed -> GatewayError.WrongPassword(err.entryPath)
        is ArchiveError.CorruptArchive -> GatewayError.CorruptArchive(err.detail)
        is ArchiveError.SecurityViolation -> GatewayError.SecurityViolation(err.entryPath, err.reason.name)
        is ArchiveError.QuotaExceeded -> GatewayError.QuotaExceeded(err.limitBytes, err.entryPath.orEmpty())
        is ArchiveError.SuspiciousCompressionRatio -> GatewayError.SuspiciousRatio(err.entryPath, err.ratio)
        is ArchiveError.EntryLimitExceeded -> GatewayError.EntryLimitExceeded(err.entryCount, err.limit)
        is ArchiveError.TargetExists -> GatewayError.TargetExists(err.targetPath.toString())
        ArchiveError.Cancelled -> GatewayError.Cancelled
        is ArchiveError.IoError -> GatewayError.IoError(err.message)
    }
}
