package dev.homedroid

import java.io.*
import java.nio.file.*
import java.util.zip.*
import java.security.MessageDigest

/** Export a quiescent private data directory, without following symbolic links. */
object BackupExport {
    fun write(root: File, output: OutputStream, maxBytes: Long = 512L * 1024 * 1024, maxEntries: Int = 10000) {
        require(maxBytes > 0 && maxEntries > 0)
        val base = root.toPath().toAbsolutePath().normalize()
        require(Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS))
        var remaining = maxBytes
        var count = 0
        ZipOutputStream(output).use { zip ->
            Files.walk(base).use { paths ->
                paths.filter { it != base }.forEach { path ->
                    val name = base.relativize(path).joinToString("/")
                    require(name.length <= 1024 && name.split('/').size <= 32 && name.split('/').all { p -> p.isNotEmpty() && p != "." && p != ".." && p.none { it == '\\' || it == ':' || it.isISOControl() } })
                    if (++count > maxEntries) throw IOException("Too many entries")
                    if (Files.isSymbolicLink(path)) throw IOException("Symbolic link rejected")
                    if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                        zip.putNextEntry(ZipEntry("$name/"))
                    } else {
                        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw IOException("Unsupported file type")
                        zip.putNextEntry(ZipEntry(name))
                        Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS).use { input ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                if (n.toLong() > remaining) throw IOException("Backup exceeds quota")
                                remaining -= n
                                zip.write(buf, 0, n)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
        }
    }
}
