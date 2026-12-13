package com.ks.zipextractor.archive

import kotlin.math.round

/** Capability metadata for one archive format supported by the engine. */
data class FormatCap(
    val formatId: String,
    val canExtract: Boolean,
    val canCreate: Boolean,
    val supportsEncryption: Boolean,
)

/** Single entry listed inside an archive. */
data class GatewayArchiveEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val uncompressedSize: Long,
    val compressedSize: Long,
    val lastModifiedEpochMs: Long? = null,
    val isEncrypted: Boolean = false,
    val encryptionLabel: String = "",
    val compressionMethod: String? = null,
    val isSymlink: Boolean = false,
    val isSpecialEntry: Boolean = false,
)

/** Hierarchical folder/file node built from an archive listing. */
data class GatewayTreeNode(
    val name: String,
    val fullPath: String,
    val children: List<GatewayTreeNode> = emptyList(),
    val fileCount: Int = 0,
    val totalUncompressedSize: Long = 0L,
    val isDirectory: Boolean = children.isNotEmpty(),
)

/** Inspection summary for an open archive. */
data class GatewayListing(
    val formatId: String,
    val entries: List<GatewayArchiveEntry>,
    val totalUncompressedSize: Long,
    val totalCompressedSize: Long,
    val isHeaderEncrypted: Boolean = false,
    val hasEncryptedEntries: Boolean = entries.any { it.isEncrypted },
    val rootTree: GatewayTreeNode,
    val volumeCount: Int = 1,
    val warnings: List<String> = emptyList(),
)

/** Compression level presets for creating archives. */
enum class CompressionOption { FAST, NORMAL, BEST }

/** Writable archive formats exposed in Create Archive. */
enum class CreateFormatOption(val id: String, val extension: String, val supportsEncryption: Boolean) {
    ZIP("zip", ".zip", true),
    SEVEN_Z("7z", ".7z", true),
    TAR_GZ("tar.gz", ".tar.gz", false),
}

/** Input file or folder selected for creating an archive. */
data class CreateSourceItem(
    val sourcePath: String,
    val displayName: String,
    val isDirectory: Boolean,
)

/** Conflict policy preference stored in Settings. */
enum class DefaultConflictMode(val saved: String) {
    PROMPT("prompt"),
    AUTO_RENAME("auto_rename"),
    OVERWRITE("overwrite"),
    SKIP("skip");

    companion object {
        fun parse(saved: String?): DefaultConflictMode = entries.firstOrNull { it.saved == saved } ?: PROMPT
    }
}

/** User choice on a file conflict prompt. */
enum class ConflictChoice { OVERWRITE, SKIP, AUTO_RENAME, CANCEL }

/** Conflict decision with optional "apply to all" flag. */
data class ConflictChoiceResult(val choice: ConflictChoice, val applyToAll: Boolean = false)

/** Details of a destination file conflict. */
data class ConflictInfo(
    val entryName: String,
    val entryPath: String,
    val targetPath: String,
)

/** Details of a suspicious compression ratio warning (possible archive bomb). */
data class RatioWarningInfo(
    val entryPath: String,
    val uncompressedBytes: Long,
    val compressedBytes: Long,
    val ratio: Double,
)

/** Live progress reported during extract, test, or create operations. */
data class OpProgress(
    val entriesProcessed: Int,
    val totalEntries: Int,
    val bytesProcessed: Long,
    val totalExpectedBytes: Long,
    val currentEntryPath: String,
)

/** Extraction completion details. */
data class ExtractSummary(
    val formatId: String,
    val targetDirectory: String,
    val extractedFileCount: Int,
    val skippedUnsafeCount: Int,
    val skippedConflictCount: Int,
    val totalBytesWritten: Long,
    val usedSmartSubfolder: Boolean,
)

/** Integrity test completion details. */
data class TestSummary(
    val formatId: String,
    val entriesVerified: Int,
    val totalBytesVerified: Long,
)

/** Archive creation completion details. */
data class CreateSummary(
    val outputPath: String,
    val formatId: String,
    val entryCount: Int,
    val totalUncompressedBytes: Long,
    val archiveSizeBytes: Long,
)

/** Structured errors mapped from [com.ks.utility.archive.ArchiveError]. */
sealed interface GatewayError {
    data class UnsupportedFormat(val name: String) : GatewayError
    data class NativeLibraryUnavailable(val platform: String, val detail: String) : GatewayError
    data class UnsupportedFeature(val feature: String) : GatewayError
    data class PasswordRequired(val headerEncrypted: Boolean = false, val entryPath: String? = null) : GatewayError
    data class WrongPassword(val entryPath: String? = null) : GatewayError
    data class CorruptArchive(val detail: String) : GatewayError
    data class SecurityViolation(val entryPath: String, val reason: String) : GatewayError
    data class QuotaExceeded(val limitBytes: Long, val entryPath: String) : GatewayError
    data class SuspiciousRatio(val entryPath: String, val ratio: Double) : GatewayError
    data class EntryLimitExceeded(val count: Int, val limit: Int) : GatewayError
    data class TargetExists(val path: String) : GatewayError
    data object Cancelled : GatewayError
    data class IoError(val detail: String) : GatewayError
}

sealed interface GatewayResult<out T> {
    data class Success<T>(val value: T) : GatewayResult<T>
    data class Failure(val error: GatewayError) : GatewayResult<Nothing>
}

interface CancelHandle {
    val isCancelled: Boolean
    fun cancel()
}

/** Platform-agnostic gateway to `com.ks.utility.archive.ArchiveEngine`. */
interface ArchiveGateway {
    fun isArchivePath(path: String): Boolean
    fun capabilities(): Map<String, FormatCap>
    fun stripArchiveExtension(fileName: String): String
    fun defaultExtractDirectoryFor(archivePath: String): String
    fun pathExists(path: String): Boolean
    fun isDirectory(path: String): Boolean
    fun fileNameOf(path: String): String
    fun parentOf(path: String): String?
    fun joinPath(parent: String, child: String): String
    fun createCancelHandle(): CancelHandle

    suspend fun list(
        path: String,
        password: CharArray? = null,
        cancelHandle: CancelHandle? = null,
    ): GatewayResult<GatewayListing>

    suspend fun extract(
        path: String,
        destinationDir: String,
        selectedPaths: Set<String>? = null,
        smartExtract: Boolean = true,
        preserveMtime: Boolean = true,
        defaultConflictMode: DefaultConflictMode = DefaultConflictMode.PROMPT,
        password: CharArray? = null,
        cancelHandle: CancelHandle? = null,
        onProgress: (OpProgress) -> Unit = {},
        onConflict: suspend (ConflictInfo) -> ConflictChoiceResult = { ConflictChoiceResult(ConflictChoice.AUTO_RENAME) },
        onRatioWarning: suspend (RatioWarningInfo) -> Boolean = { false },
    ): GatewayResult<ExtractSummary>

    suspend fun testIntegrity(
        path: String,
        password: CharArray? = null,
        cancelHandle: CancelHandle? = null,
        onProgress: (OpProgress) -> Unit = {},
        onRatioWarning: suspend (RatioWarningInfo) -> Boolean = { false },
    ): GatewayResult<TestSummary>

    suspend fun create(
        outputPath: String,
        inputs: List<CreateSourceItem>,
        format: CreateFormatOption,
        level: CompressionOption,
        password: CharArray? = null,
        encryptSevenZipHeaders: Boolean = false,
        cancelHandle: CancelHandle? = null,
        onProgress: (OpProgress) -> Unit = {},
    ): GatewayResult<CreateSummary>
}

/** Formats byte counts using binary units and Latin digits. */
fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1024.0 && i < units.lastIndex) {
        v /= 1024.0
        i++
    }
    val tenths = round(v * 10.0).toLong()
    return if (i == 0 || tenths % 10L == 0L) "${tenths / 10L} ${units[i]}" else "${tenths / 10L}.${tenths % 10L} ${units[i]}"
}

/** Compression savings ratio percentage (e.g. "62%"). */
fun formatRatio(uncompressed: Long, compressed: Long): String {
    if (uncompressed <= 0L || compressed < 0L) return "—"
    val saved = ((uncompressed - compressed).toDouble() / uncompressed.toDouble()) * 100.0
    val clamped = saved.coerceIn(-999.0, 100.0)
    return "${round(clamped).toLong()}%"
}

/** Computes MB/s transfer speed using binary megabytes. */
fun formatSpeedMbPerSec(bytes: Long, elapsedMs: Long): String {
    if (bytes <= 0L || elapsedMs <= 0L) return "0.0"
    val mbPerSec = (bytes.toDouble() / (1024.0 * 1024.0)) / (elapsedMs.toDouble() / 1000.0)
    val tenths = round(mbPerSec * 10.0).toLong().coerceAtLeast(0L)
    return "${tenths / 10L}.${tenths % 10L}"
}

/** Drop action decision for dragged OS files/folders. */
sealed interface DropAction {
    data class OpenArchives(val paths: List<String>) : DropAction
    data class CreateFromInputs(val paths: List<String>) : DropAction
}

/** Routes dropped paths: all-archive drops open tabs; non-archive files/folders prefill Create Archive. */
fun classifyDroppedPaths(paths: List<String>, isArchive: (String) -> Boolean): DropAction? {
    val clean = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (clean.isEmpty()) return null
    val archives = clean.filter(isArchive)
    return if (archives.size == clean.size) {
        DropAction.OpenArchives(archives)
    } else {
        DropAction.CreateFromInputs(clean)
    }
}
