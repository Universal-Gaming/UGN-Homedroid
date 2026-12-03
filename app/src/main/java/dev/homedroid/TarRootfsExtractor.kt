package dev.homedroid

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** Secure TAR/TAR.GZ extraction into an existing rootfs staging directory. */
class TarRootfsExtractor(private val root: File) {
    fun extractTar(input: InputStream) = Tar(root).extract(input)

    fun extractTarGzip(input: InputStream) {
        GZIPInputStream(input.buffered(64 * 1024), 64 * 1024).use { Tar(root).extract(it) }
    }

    fun extract(archive: File) {
        val head = archive.inputStream().buffered().use {
            val bytes = ByteArray(2)
            val n = it.read(bytes)
            if (n == 2) bytes else bytes.copyOf(n)
        }
        archive.inputStream().use { input ->
            when {
                head.size >= 2 && head[0] == 0x1f.toByte() && head[1] == 0x8b.toByte() -> extractTarGzip(input)
                head.size > 0 -> extractTar(input)
                else -> throw IOException("Empty rootfs archive")
            }
        }
    }
}
