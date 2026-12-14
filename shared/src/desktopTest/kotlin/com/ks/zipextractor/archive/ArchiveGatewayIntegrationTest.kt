package com.ks.zipextractor.archive

import kotlinx.coroutines.test.runTest
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArchiveGatewayIntegrationTest {
    private val gateway = RealArchiveGateway()

    @Test
    fun capabilitiesExposeAllRequiredArchiveFormats() {
        val caps = gateway.capabilities()
        val zip = caps["zip"] ?: error("Missing zip capability")
        assertTrue(zip.canExtract && zip.canCreate && zip.supportsEncryption)

        val sevenZ = caps["7z"] ?: error("Missing 7z capability")
        assertTrue(sevenZ.canExtract && sevenZ.canCreate && sevenZ.supportsEncryption)

        val tarGz = caps["tar.gz"] ?: error("Missing tar.gz capability")
        assertTrue(tarGz.canExtract && tarGz.canCreate)
        assertFalse(tarGz.supportsEncryption)

        val rar = caps["rar"] ?: error("Missing rar capability")
        assertTrue(rar.canExtract)
    }

    @Test
    fun zipRoundTripSmartExtractCollapsesSingleRootOrCreatesArchiveFolder() = runTest {
        val tempDir = createTempDirectory("ks-zip-smart").toFile()
        try {
            // Single-root project folder inside archive
            val srcSingle = File(tempDir, "single-src/myproject").apply { mkdirs() }
            File(srcSingle, "README.md").writeText("hello zipextractor")
            File(srcSingle, "sub").mkdirs()
            File(srcSingle, "sub/data.txt").writeText("nested content")

            val singleZip = File(tempDir, "myproject.zip")
            val created = gateway.create(
                outputPath = singleZip.absolutePath,
                inputs = listOf(CreateSourceItem(srcSingle.absolutePath, srcSingle.name, isDirectory = true)),
                format = CreateFormatOption.ZIP,
                level = CompressionOption.NORMAL,
            )
            assertIs<GatewayResult.Success<CreateSummary>>(created)
            assertTrue(singleZip.exists())

            val listed = gateway.list(singleZip.absolutePath)
            assertIs<GatewayResult.Success<GatewayListing>>(listed)
            assertTrue(listed.value.entries.any { it.path.endsWith("README.md") })

            val tested = gateway.testIntegrity(singleZip.absolutePath)
            assertIs<GatewayResult.Success<TestSummary>>(tested)
            assertTrue(tested.value.entriesVerified >= 2)

            val destSingle = File(tempDir, "dest-single").apply { mkdirs() }
            val extractedSingle = gateway.extract(
                path = singleZip.absolutePath,
                destinationDir = destSingle.absolutePath,
                smartExtract = true,
            )
            assertIs<GatewayResult.Success<ExtractSummary>>(extractedSingle)
            assertTrue(File(destSingle, "myproject/README.md").exists())
            assertFalse(File(destSingle, "myproject/myproject/README.md").exists())

            // Multi-root archive (multiple top-level files) -> Smart extract puts into <ArchiveName>/
            val fileA = File(tempDir, "alpha.txt").apply { writeText("alpha") }
            val fileB = File(tempDir, "beta.txt").apply { writeText("beta") }
            val bundleZip = File(tempDir, "bundle.zip")
            val bundleCreated = gateway.create(
                outputPath = bundleZip.absolutePath,
                inputs = listOf(
                    CreateSourceItem(fileA.absolutePath, fileA.name, isDirectory = false),
                    CreateSourceItem(fileB.absolutePath, fileB.name, isDirectory = false),
                ),
                format = CreateFormatOption.ZIP,
                level = CompressionOption.FAST,
            )
            assertIs<GatewayResult.Success<CreateSummary>>(bundleCreated)

            val destMulti = File(tempDir, "dest-multi").apply { mkdirs() }
            val extractedMulti = gateway.extract(
                path = bundleZip.absolutePath,
                destinationDir = destMulti.absolutePath,
                smartExtract = true,
            )
            assertIs<GatewayResult.Success<ExtractSummary>>(extractedMulti)
            assertTrue(extractedMulti.value.usedSmartSubfolder)
            assertTrue(File(destMulti, "bundle/alpha.txt").exists())
            assertTrue(File(destMulti, "bundle/beta.txt").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun zipAes256PasswordProtectionRejectsWrongAndExtractsRight() = runTest {
        val tempDir = createTempDirectory("ks-zip-aes").toFile()
        try {
            val secret = File(tempDir, "secret.txt").apply { writeText("top-secret-payload-256") }
            val archive = File(tempDir, "locked.zip")
            val pw = "CorrectHorse99!".toCharArray()
            val created = gateway.create(
                outputPath = archive.absolutePath,
                inputs = listOf(CreateSourceItem(secret.absolutePath, secret.name, false)),
                format = CreateFormatOption.ZIP,
                level = CompressionOption.BEST,
                password = pw.copyOf(),
            )
            assertIs<GatewayResult.Success<CreateSummary>>(created)

            val listing = gateway.list(archive.absolutePath)
            assertIs<GatewayResult.Success<GatewayListing>>(listing)
            assertTrue(listing.value.hasEncryptedEntries)

            val dest = File(tempDir, "out")
            val missingPw = gateway.extract(archive.absolutePath, dest.absolutePath, smartExtract = false)
            assertIs<GatewayResult.Failure>(missingPw)
            assertTrue(missingPw.error is GatewayError.PasswordRequired || missingPw.error is GatewayError.WrongPassword)

            val wrongPw = gateway.extract(
                path = archive.absolutePath,
                destinationDir = dest.absolutePath,
                smartExtract = false,
                password = "wrong-password".toCharArray(),
            )
            assertIs<GatewayResult.Failure>(wrongPw)
            assertTrue(wrongPw.error is GatewayError.WrongPassword || wrongPw.error is GatewayError.PasswordRequired)

            val rightPw = gateway.extract(
                path = archive.absolutePath,
                destinationDir = dest.absolutePath,
                smartExtract = false,
                password = pw.copyOf(),
            )
            assertIs<GatewayResult.Success<ExtractSummary>>(rightPw)
            assertEquals("top-secret-payload-256", File(dest, "secret.txt").readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun sevenZipAes256ProtectsContentAndRejectsWrongPassword() = runTest {
        val tempDir = createTempDirectory("ks-7z-aes").toFile()
        try {
            val note = File(tempDir, "secret-7z.txt").apply { writeText("seven-zip-aes-body") }
            val archive = File(tempDir, "vault.7z")
            val pw = "VaultKey#7z".toCharArray()
            val created = gateway.create(
                outputPath = archive.absolutePath,
                inputs = listOf(CreateSourceItem(note.absolutePath, note.name, false)),
                format = CreateFormatOption.SEVEN_Z,
                level = CompressionOption.NORMAL,
                password = pw.copyOf(),
                encryptSevenZipHeaders = true,
            )
            assertIs<GatewayResult.Success<CreateSummary>>(created)

            // Encrypted names (ZE-004): even the listing needs the password.
            val hidden = gateway.list(archive.absolutePath)
            assertIs<GatewayResult.Failure>(hidden)
            assertTrue((hidden.error as? GatewayError.PasswordRequired)?.headerEncrypted == true, "got ${hidden.error}")
            val listed = gateway.list(archive.absolutePath, password = pw.copyOf())
            assertIs<GatewayResult.Success<GatewayListing>>(listed)
            assertTrue(listed.value.hasEncryptedEntries || listed.value.isHeaderEncrypted)

            val dest = File(tempDir, "out7z")
            val noPw = gateway.extract(archive.absolutePath, dest.absolutePath, smartExtract = false)
            assertIs<GatewayResult.Failure>(noPw)
            assertIs<GatewayError.PasswordRequired>(noPw.error)

            val wrongPw = gateway.extract(
                path = archive.absolutePath,
                destinationDir = dest.absolutePath,
                smartExtract = false,
                password = "wrong-7z-password".toCharArray(),
            )
            assertIs<GatewayResult.Failure>(wrongPw)
            assertTrue(wrongPw.error is GatewayError.WrongPassword || wrongPw.error is GatewayError.PasswordRequired)

            val extracted = gateway.extract(
                path = archive.absolutePath,
                destinationDir = dest.absolutePath,
                smartExtract = false,
                password = pw.copyOf(),
            )
            assertIs<GatewayResult.Success<ExtractSummary>>(extracted)
            assertEquals("seven-zip-aes-body", File(dest, "secret-7z.txt").readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun tarGzSelectedSubsetExtractsOnlyChosenEntries() = runTest {
        val tempDir = createTempDirectory("ks-tgz-sel").toFile()
        try {
            val packRoot = File(tempDir, "pack").apply { mkdirs() }
            File(packRoot, "keep").mkdirs()
            File(packRoot, "skip").mkdirs()
            File(packRoot, "keep/wanted.txt").writeText("keep me")
            File(packRoot, "skip/unwanted.txt").writeText("skip me")

            val tgz = File(tempDir, "archive.tar.gz")
            val created = gateway.create(
                outputPath = tgz.absolutePath,
                inputs = listOf(CreateSourceItem(packRoot.absolutePath, packRoot.name, true)),
                format = CreateFormatOption.TAR_GZ,
                level = CompressionOption.NORMAL,
            )
            assertIs<GatewayResult.Success<CreateSummary>>(created)

            val dest = File(tempDir, "sel-out")
            val extracted = gateway.extract(
                path = tgz.absolutePath,
                destinationDir = dest.absolutePath,
                selectedPaths = setOf("pack/keep"),
                smartExtract = false,
            )
            assertIs<GatewayResult.Success<ExtractSummary>>(extracted)
            assertTrue(File(dest, "pack/keep/wanted.txt").exists())
            assertFalse(File(dest, "pack/skip/unwanted.txt").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun conflictModesRespectOverwriteSkipAndAutoRename() = runTest {
        val tempDir = createTempDirectory("ks-conflict").toFile()
        try {
            val src = File(tempDir, "doc.txt").apply { writeText("new-content") }
            val zip = File(tempDir, "doc.zip")
            assertIs<GatewayResult.Success<CreateSummary>>(
                gateway.create(zip.absolutePath, listOf(CreateSourceItem(src.absolutePath, src.name, false)), CreateFormatOption.ZIP, CompressionOption.FAST),
            )

            // SKIP leaves existing file untouched
            val skipDest = File(tempDir, "skipDest").apply { mkdirs() }
            File(skipDest, "doc.txt").writeText("old-content")
            val skipRes = gateway.extract(zip.absolutePath, skipDest.absolutePath, smartExtract = false, defaultConflictMode = DefaultConflictMode.SKIP)
            assertIs<GatewayResult.Success<ExtractSummary>>(skipRes)
            assertEquals("old-content", File(skipDest, "doc.txt").readText())

            // OVERWRITE replaces existing file
            val overDest = File(tempDir, "overDest").apply { mkdirs() }
            File(overDest, "doc.txt").writeText("old-content")
            val overRes = gateway.extract(zip.absolutePath, overDest.absolutePath, smartExtract = false, defaultConflictMode = DefaultConflictMode.OVERWRITE)
            assertIs<GatewayResult.Success<ExtractSummary>>(overRes)
            assertEquals("new-content", File(overDest, "doc.txt").readText())

            // AUTO_RENAME keeps old and writes numbered copy
            val autoDest = File(tempDir, "autoDest").apply { mkdirs() }
            File(autoDest, "doc.txt").writeText("old-content")
            val autoRes = gateway.extract(zip.absolutePath, autoDest.absolutePath, smartExtract = false, defaultConflictMode = DefaultConflictMode.AUTO_RENAME)
            assertIs<GatewayResult.Success<ExtractSummary>>(autoRes)
            assertEquals("old-content", File(autoDest, "doc.txt").readText())
            val renamed = autoDest.listFiles().orEmpty().firstOrNull { it.name != "doc.txt" && it.name.startsWith("doc") }
            assertEquals("new-content", renamed?.readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun cooperativeCancelCleansUpPartialTempFiles() = runTest {
        val tempDir = createTempDirectory("ks-cancel").toFile()
        try {
            val inputs = (1..25).map { idx ->
                File(tempDir, "file-$idx.bin").apply { writeBytes(ByteArray(32 * 1024) { idx.toByte() }) }
            }
            val zip = File(tempDir, "many.zip")
            assertIs<GatewayResult.Success<CreateSummary>>(
                gateway.create(
                    zip.absolutePath,
                    inputs.map { CreateSourceItem(it.absolutePath, it.name, false) },
                    CreateFormatOption.ZIP,
                    CompressionOption.FAST,
                ),
            )

            val dest = File(tempDir, "cancelDest").apply { mkdirs() }
            val cancelHandle = gateway.createCancelHandle()
            val result = gateway.extract(
                path = zip.absolutePath,
                destinationDir = dest.absolutePath,
                smartExtract = false,
                cancelHandle = cancelHandle,
                onProgress = { prog -> if (prog.entriesProcessed >= 2) cancelHandle.cancel() },
            )
            assertIs<GatewayResult.Failure>(result)
            assertEquals(GatewayError.Cancelled, result.error)
            val leftoverTemps = dest.walkTopDown().filter { it.name.contains(".ks-part-") && it.name.endsWith(".tmp") }.toList()
            assertTrue(leftoverTemps.isEmpty(), "Partial temp files must be cleaned up on cancellation")
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun zipSlipMaliciousEntryCannotEscapeDestinationDirectory() = runTest {
        val tempDir = createTempDirectory("ks-zipslip").toFile()
        try {
            val maliciousZip = File(tempDir, "slip.zip")
            ZipOutputStream(FileOutputStream(maliciousZip)).use { zos ->
                zos.putNextEntry(ZipEntry("../../escaped-outside.txt"))
                zos.write("pwned".toByteArray())
                zos.closeEntry()
            }
            val dest = File(tempDir, "sandbox/out").apply { mkdirs() }
            val res = gateway.extract(maliciousZip.absolutePath, dest.absolutePath, smartExtract = false)
            assertIs<GatewayResult.Failure>(res)
            assertIs<GatewayError.SecurityViolation>(res.error)
            assertFalse(File(tempDir, "escaped-outside.txt").exists())
            assertFalse(File(tempDir, "sandbox/escaped-outside.txt").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun dropClassifierAndFormattersWorkCleanly() {
        val archivesOnly = classifyDroppedPaths(listOf("/tmp/a.zip", "/tmp/b.7z"), gateway::isArchivePath)
        assertEquals(DropAction.OpenArchives(listOf("/tmp/a.zip", "/tmp/b.7z")), archivesOnly)

        val mixedDrop = classifyDroppedPaths(listOf("/tmp/a.zip", "/tmp/photo.png"), gateway::isArchivePath)
        assertEquals(DropAction.CreateFromInputs(listOf("/tmp/a.zip", "/tmp/photo.png")), mixedDrop)

        assertNull(classifyDroppedPaths(listOf("  ", ""), gateway::isArchivePath))
        assertEquals("my.backup", gateway.stripArchiveExtension("my.backup.tar.gz"))
        assertEquals("report", gateway.stripArchiveExtension("report.ZIP"))
        assertEquals("0 B", formatBytes(0))
        assertEquals("1.5 KB", formatBytes(1536))
        assertEquals("50%", formatRatio(1000, 500))
        assertEquals("2.0", formatSpeedMbPerSec(4 * 1024 * 1024L, 2000L))
    }
}
