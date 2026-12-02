package dev.homedroid

import java.io.FilterInputStream
import java.io.File
import java.io.InputStream
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Stage untrusted migration data in a fresh private directory, never in live app data. */
object BackupCore {
    fun safePath(name: String): List<String> {
        val parts = name.removeSuffix("/").split('/')
        require(name.length <= 1024 && parts.size <= 32 &&
            parts.all { it.isNotEmpty() && it != "." && it != ".." &&
                it.none { c -> c == '\\' || c == ':' || c.isISOControl() } }) { "Unsafe archive path" }
        return parts
    }

    internal class BoundedInput(input: InputStream, private var remaining: Long) : FilterInputStream(input) {
        init { require(remaining > 0) }
        override fun read(): Int {
            val value = super.read()
            if (value >= 0 && remaining-- <= 0) throw IOException("Compressed archive exceeds quota")
            return value
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val n = super.read(b, off, minOf(len.toLong(), remaining.coerceAtLeast(0) + 1).toInt())
            if (n > remaining) throw IOException("Compressed archive exceeds quota")
            if (n > 0) remaining -= n
            return n
        }
        override fun skip(n: Long): Long {
            val buf = ByteArray(8192)
            var done = 0L
            while (done < n) {
                val count = read(buf, 0, minOf(n - done, buf.size.toLong()).toInt())
                if (count < 0) break
                done += count
            }
            return done
        }
    }

    fun stage(input: InputStream, privateParent: File, maxBytes: Long = 512L * 1024 * 1024,
              maxEntries: Int = 10000, maxCompressedBytes: Long = 512L * 1024 * 1024): File {
        require(maxBytes > 0 && maxEntries > 0)
        val root = Files.createTempDirectory(privateParent.toPath(), "migration-").toFile()
        try {
            var remaining = maxBytes
            var entries = 0
            val seen = HashSet<String>()
            ZipInputStream(BoundedInput(input, maxCompressedBytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entries > maxEntries) throw IOException("Too many entries")
                    val parts = safePath(entry.name)
                    if (!seen.add(parts.joinToString("/"))) throw IOException("Duplicate entry")
                    val target = File(root, parts.joinToString("/"))
                    if (!target.canonicalPath.startsWith(root.canonicalPath + File.separator))
                        throw IOException("Archive escapes staging directory")
                    if (entry.isDirectory) {
                        if (!target.mkdirs() && !target.isDirectory) throw IOException("Directory conflict")
                        if (zip.read() != -1) throw IOException("Directory contains data")
                    } else {
                        target.parentFile!!.mkdirs()
                        Files.newOutputStream(target.toPath(), java.nio.file.StandardOpenOption.CREATE_NEW,
                            java.nio.file.StandardOpenOption.WRITE).use { out ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val n = zip.read(buf)
                                if (n < 0) break
                                if (n.toLong() > remaining) throw IOException("Archive exceeds quota")
                                remaining -= n
                                out.write(buf, 0, n)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            if (entries == 0) throw IOException("Empty archive")
            return root
        } catch (e: Exception) {
            root.deleteRecursively()
            throw e
        }
    }

    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        input.use {
            val buf = ByteArray(8192)
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
