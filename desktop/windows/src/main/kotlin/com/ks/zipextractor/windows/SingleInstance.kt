package com.ks.zipextractor.windows

import com.ks.zipextractor.desktop.DesktopVariant
import com.ks.zipextractor.desktop.ExternalOpen
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock

/**
 * Single window per OS user & variant on Windows: a second launch (Explorer double-click or
 * "Open with") hands its file arguments to the running window over loopback and exits.
 */
object SingleInstance {
    private val dir = DesktopVariant.cacheDir().apply { mkdirs() }
    private var lock: FileLock? = null

    fun claim(files: List<File>): Boolean {
        val channel = runCatching { RandomAccessFile(File(dir, "instance.lock"), "rw").channel }.getOrNull() ?: return true
        lock = runCatching { channel.tryLock() }.getOrNull()
        if (lock != null) {
            serve()
            return true
        }
        val sent = runCatching {
            val port = File(dir, "instance.port").readText().trim().toInt()
            Socket(InetAddress.getLoopbackAddress(), port).use { s ->
                s.soTimeout = 3_000
                s.getOutputStream().bufferedWriter().use { w ->
                    w.write(MAGIC); w.newLine()
                    files.forEach { w.write(it.absolutePath); w.newLine() }
                }
            }
        }.isSuccess
        return !sent
    }

    private fun serve() {
        val server = runCatching { ServerSocket(0, 8, InetAddress.getLoopbackAddress()) }.getOrNull() ?: return
        runCatching { File(dir, "instance.port").writeText(server.localPort.toString()) }
        Thread({
            while (true) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                runCatching {
                    socket.use { s ->
                        s.soTimeout = 3_000
                        val lines = s.getInputStream().bufferedReader().readLines()
                        if (lines.firstOrNull() == MAGIC) {
                            val paths = lines.drop(1).take(MAX_FILES).map(::File)
                            ExternalOpen.open(paths)
                        }
                    }
                }
            }
        }, "single-instance").apply { isDaemon = true }.start()
    }

    private const val MAGIC = "ks-zipextractor-open-1"
    private const val MAX_FILES = 500
}
