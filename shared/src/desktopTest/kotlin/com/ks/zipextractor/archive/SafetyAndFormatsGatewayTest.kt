package com.ks.zipextractor.archive

import kotlinx.coroutines.test.runTest
import java.io.File
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Cases the 2026-12-14 Windows test of 1.0.0 did not cover, run through the app's own gateway:
 * the decompression-bomb guard (ZIP and RAR), encrypted, header-encrypted and multi-volume RAR,
 * plain 7z, and archives created by the app read back. RAR fixtures are ks-utility
 * archive-engine's own test resources (generated test data, no third-party content).
 */
class SafetyAndFormatsGatewayTest {
    private val gateway = RealArchiveGateway()
    private val temp = createTempDirectory("ks-ze-safety").toFile()
    private val rarFixtures = File("../ks-utility/kotlin/archive-engine/src/test/resources/rar")

    @AfterTest
    fun cleanUp() {
        temp.deleteRecursively()
    }

    private fun rar(name: String, into: File = temp): File =
        File(rarFixtures, name).copyTo(File(into, name), overwrite = true)

    /** 40 MiB of zeros deflated to about 40 KiB: ratio about 1000, far above the 100x guard. */
    private fun zipBomb(): File {
        val out = File(temp, "bomb.zip")
        ZipOutputStream(out.outputStream()).use { zos ->
            zos.setLevel(Deflater.BEST_COMPRESSION)
            zos.putNextEntry(ZipEntry("zeros.bin"))
            val chunk = ByteArray(1 shl 20)
            repeat(40) { zos.write(chunk) }
            zos.closeEntry()
        }
        return out
    }

    // issue: ZE-002
    @Test
    fun zipBombAsksTheUserAndAbortStopsExtraction() = runTest {
        val bomb = zipBomb()
        val dest = File(temp, "out-abort").apply { mkdirs() }
        val warnings = mutableListOf<RatioWarningInfo>()
        val res = gateway.extract(
            path = bomb.absolutePath,
            destinationDir = dest.absolutePath,
            smartExtract = false,
            onRatioWarning = { warnings += it; false },
        )
        assertEquals(1, warnings.size, "the guard must ask the user exactly once")
        assertEquals("zeros.bin", warnings.single().entryPath)
        assertTrue(warnings.single().ratio > 100.0)
        val failure = assertIs<GatewayResult.Failure>(res)
        assertIs<GatewayError.SuspiciousRatio>(failure.error)
        val written = dest.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        assertTrue(written < 40L * 1024 * 1024, "abort must not leave the whole bomb on disk ($written bytes)")
    }

    // issue: ZE-002
    @Test
    fun zipBombContinueExtractsAfterTheQuestion() = runTest {
        val bomb = zipBomb()
        val dest = File(temp, "out-continue").apply { mkdirs() }
        var asked = 0
        val res = gateway.extract(
            path = bomb.absolutePath,
            destinationDir = dest.absolutePath,
            smartExtract = false,
            onRatioWarning = { asked++; true },
        )
        assertEquals(1, asked)
        assertIs<GatewayResult.Success<ExtractSummary>>(res)
        assertEquals(40L * 1024 * 1024, File(dest, "zeros.bin").length())
    }

    // issue: ZE-002
    @Test
    fun zipBombTestIntegrityAlsoAsks() = runTest {
        val bomb = zipBomb()
        var asked = 0
        val res = gateway.testIntegrity(bomb.absolutePath, onRatioWarning = { asked++; false })
        assertEquals(1, asked)
        assertIs<GatewayError.SuspiciousRatio>(assertIs<GatewayResult.Failure>(res).error)
    }

    // issue: ZE-002
    @Test
    fun smallHighlyCompressedRarIsNotTreatedAsABomb() = runTest {
        // rar5-bomb.rar holds 512 KiB of zeros: below the 10 MiB floor of the guard, so no question
        // (the engine's own RAR test lowers the floor to prove the RAR path aborts).
        val bomb = rar("rar5-bomb.rar")
        val dest = File(temp, "rar-bomb").apply { mkdirs() }
        var asked = 0
        val res = gateway.extract(
            path = bomb.absolutePath,
            destinationDir = dest.absolutePath,
            smartExtract = false,
            onRatioWarning = { asked++; false },
        )
        assertEquals(0, asked)
        assertEquals(524_288L, assertIs<GatewayResult.Success<ExtractSummary>>(res).value.totalBytesWritten)
    }

    @Test
    fun encryptedRarNeedsTheRightPassword() = runTest {
        val file = rar("rar5-encrypted.rar")
        val dest = File(temp, "rar-enc").apply { mkdirs() }
        val none = gateway.extract(file.absolutePath, dest.absolutePath, smartExtract = false)
        assertIs<GatewayError.PasswordRequired>(assertIs<GatewayResult.Failure>(none).error)
        val wrong = gateway.extract(file.absolutePath, dest.absolutePath, smartExtract = false, password = "nope".toCharArray())
        assertIs<GatewayError.WrongPassword>(assertIs<GatewayResult.Failure>(wrong).error)
        val ok = gateway.extract(file.absolutePath, dest.absolutePath, smartExtract = false, password = "TestPass123".toCharArray())
        assertTrue(assertIs<GatewayResult.Success<ExtractSummary>>(ok).value.extractedFileCount > 0)
    }

    @Test
    fun headerEncryptedRarAsksForThePasswordToList() = runTest {
        val file = rar("rar5-encheaders.rar")
        val none = gateway.list(file.absolutePath)
        val err = assertIs<GatewayResult.Failure>(none).error
        assertTrue(err is GatewayError.PasswordRequired || err is GatewayError.WrongPassword, "got $err")
        val ok = gateway.list(file.absolutePath, password = "HeaderPass456".toCharArray())
        assertTrue(assertIs<GatewayResult.Success<GatewayListing>>(ok).value.entries.isNotEmpty())
    }

    @Test
    fun multiVolumeRarExtractsFromThefirstPart() = runTest {
        val dir = File(temp, "mv").apply { mkdirs() }
        val first = rar("rar5-multivol.part1.rar", dir)
        rar("rar5-multivol.part2.rar", dir)
        rar("rar5-multivol.part3.rar", dir)
        val dest = File(temp, "mv-out").apply { mkdirs() }
        val res = gateway.extract(first.absolutePath, dest.absolutePath, smartExtract = false)
        val summary = assertIs<GatewayResult.Success<ExtractSummary>>(res).value
        assertTrue(summary.extractedFileCount > 0 && summary.totalBytesWritten > 0)
    }

    @Test
    fun createdZipSevenZipAndTarGzReadBack() = runTest {
        val src = File(temp, "src").apply { mkdirs() }
        File(src, "a.txt").writeText("alpha ".repeat(200))
        File(src, "sub").mkdirs()
        File(src, "sub/b.bin").writeBytes(ByteArray(4096) { (it * 31).toByte() })
        for (format in CreateFormatOption.entries) {
            for (pw in listOf(null, "Zx-Test-1")) {
                if (pw != null && !format.supportsEncryption) continue
                val out = File(temp, "made-${format.id}-${pw != null}${format.extension}")
                val made = gateway.create(
                    outputPath = out.absolutePath,
                    inputs = listOf(CreateSourceItem(src.absolutePath, src.name, isDirectory = true)),
                    format = format,
                    level = CompressionOption.NORMAL,
                    password = pw?.toCharArray(),
                    encryptSevenZipHeaders = format == CreateFormatOption.SEVEN_Z && pw != null,
                )
                assertIs<GatewayResult.Success<CreateSummary>>(made, "create $format")
                val dest = File(temp, "back-${format.id}-${pw != null}").apply { mkdirs() }
                if (pw != null) {
                    val wrong = gateway.extract(out.absolutePath, dest.absolutePath, smartExtract = false, password = "bad".toCharArray())
                    assertIs<GatewayResult.Failure>(wrong, "wrong password for $format")
                }
                val back = gateway.extract(out.absolutePath, dest.absolutePath, smartExtract = false, password = pw?.toCharArray())
                assertIs<GatewayResult.Success<ExtractSummary>>(back, "extract $format")
                val a = dest.walkTopDown().firstOrNull { it.name == "a.txt" }
                val b = dest.walkTopDown().firstOrNull { it.name == "b.bin" }
                assertNotNull(a, "a.txt in $format")
                assertNotNull(b, "b.bin in $format")
                assertEquals(File(src, "a.txt").readText(), a.readText())
                assertTrue(File(src, "sub/b.bin").readBytes().contentEquals(b.readBytes()))
            }
        }
        assertFalse(File(temp, "never").exists())
    }
}
