package com.ks.zipextractor.archive

import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Archives the app creates must open correctly in other tools (macOS unzip, Archive Utility, 7-Zip). */
class CreatedArchivesInteropTest {
    private val gateway = RealArchiveGateway()
    private val temp = createTempDirectory("ks-ze-interop").toFile()

    @AfterTest
    fun cleanUp() {
        temp.deleteRecursively()
    }

    private fun source(): File = File(temp, "src").apply {
        mkdirs()
        File(this, "a.txt").writeText("alpha")
        File(this, "sub").mkdirs()
        File(this, "sub/b.txt").writeText("beta")
    }

    /** (name, host OS, Unix mode) of every central directory record. */
    private fun centralModes(zip: File): List<Triple<String, Int, Int>> {
        val b = ByteBuffer.wrap(zip.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val out = mutableListOf<Triple<String, Int, Int>>()
        var i = 0
        while (i <= b.limit() - 46) {
            if (b.getInt(i) == 0x02014b50) {
                val madeBy = b.getShort(i + 4).toInt() and 0xFFFF
                val nameLen = b.getShort(i + 28).toInt() and 0xFFFF
                val extraLen = b.getShort(i + 30).toInt() and 0xFFFF
                val commentLen = b.getShort(i + 32).toInt() and 0xFFFF
                val ext = b.getInt(i + 38).toLong() and 0xFFFFFFFFL
                val name = String(zip.readBytes(), i + 46, nameLen, Charsets.UTF_8)
                out += Triple(name, madeBy ushr 8, (ext ushr 16).toInt())
                i += 46 + nameLen + extraLen + commentLen
            } else {
                i++
            }
        }
        return out
    }

    // issue: ZE-003
    @Test
    fun createdZipCarriesReadableUnixModes() = runTest {
        val src = source()
        for (pw in listOf(null, "Zx-Test-1")) {
            val zip = File(temp, "made-${pw != null}.zip")
            val made = gateway.create(
                zip.absolutePath,
                listOf(CreateSourceItem(src.absolutePath, src.name, isDirectory = true)),
                CreateFormatOption.ZIP,
                CompressionOption.NORMAL,
                password = pw?.toCharArray(),
            )
            assertIs<GatewayResult.Success<CreateSummary>>(made)
            val records = centralModes(zip)
            assertTrue(records.isNotEmpty())
            for ((name, host, mode) in records) {
                if (host != 3) continue
                if (name.endsWith("/")) assertEquals(0x41ED, mode, "directory $name mode ${mode.toString(8)}")
                else assertEquals(0x81A4, mode, "file $name mode ${mode.toString(8)}")
            }
        }
    }

    // issue: ZE-004
    @Test
    fun sevenZipWithEncryptedNamesNeedsThePasswordToList() = runTest {
        val src = source()
        val seven = File(temp, "names.7z")
        val made = gateway.create(
            seven.absolutePath,
            listOf(CreateSourceItem(src.absolutePath, src.name, isDirectory = true)),
            CreateFormatOption.SEVEN_Z,
            CompressionOption.NORMAL,
            password = "Zx-7z-Names".toCharArray(),
            encryptSevenZipHeaders = true,
        )
        assertIs<GatewayResult.Success<CreateSummary>>(made)
        val bytes = seven.readBytes().toString(Charsets.ISO_8859_1)
        assertTrue("a.txt" !in bytes && "a\u0000.\u0000t\u0000x\u0000t" !in bytes, "file names must not be readable in the file")
        val noPw = gateway.list(seven.absolutePath)
        val err = assertIs<GatewayResult.Failure>(noPw).error
        assertTrue(err is GatewayError.PasswordRequired && err.headerEncrypted, "got $err")
        val ok = gateway.list(seven.absolutePath, password = "Zx-7z-Names".toCharArray())
        assertTrue(assertIs<GatewayResult.Success<GatewayListing>>(ok).value.entries.any { it.path.endsWith("a.txt") })
    }
}
