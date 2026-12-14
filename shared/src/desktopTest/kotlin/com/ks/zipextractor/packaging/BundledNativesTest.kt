package com.ks.zipextractor.packaging

import com.ks.utility.archive.ArchiveEngine
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The macOS packaging re-signs every `*.dylib` and `*.jnilib` inside the app's jars, which changes their bytes.
 * The archive engine checks its UnRAR library against a `.sha256` sidecar, so a re-signed library is refused
 * and RAR stops working in the packaged app. The engine must ship its native libraries under names packaging
 * leaves alone, each matching its sidecar. `checkPackagedNatives` (desktop/mac) checks the built .app as well.
 */
class BundledNativesTest {
    private fun engineJarEntries(): Map<String, ByteArray> {
        val location = File(ArchiveEngine::class.java.protectionDomain.codeSource.location.toURI())
        return if (location.isFile) {
            ZipFile(location).use { zip ->
                zip.entries().asSequence().filter { it.name.startsWith("natives/") && !it.isDirectory }
                    .associate { it.name to zip.getInputStream(it).readBytes() }
            }
        } else {
            location.walkTopDown().filter { it.isFile && it.relativeTo(location).path.startsWith("natives") }
                .associate { it.relativeTo(location).invariantSeparatorsPath to it.readBytes() }
        }
    }

    // issue: ZE-006
    @Test
    fun bundledNativeLibrariesAreNotRenamedForPackagingToReSignAndMatchTheirSidecars() {
        val entries = engineJarEntries()
        val libs = entries.keys.filterNot { it.endsWith(".sha256") }
        assertTrue(libs.any { it.contains("unrar") }, "no UnRAR library bundled: ${entries.keys}")
        for (lib in libs) {
            assertTrue(!lib.endsWith(".dylib") && !lib.endsWith(".jnilib"), "$lib would be re-signed by macOS packaging")
            val sidecar = entries["$lib.sha256"]
            assertTrue(sidecar != null, "$lib has no .sha256 sidecar")
            val actual = MessageDigest.getInstance("SHA-256").digest(entries.getValue(lib)).joinToString("") { "%02x".format(it) }
            assertEquals(String(sidecar).trim().lowercase(), actual, "$lib does not match its sidecar")
        }
    }
}
