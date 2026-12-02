package dev.homedroid

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.MessageDigest

/** Integrity inventory for a quiescent private staging directory. */
object BackupManifest {
    fun inventory(root: File): Map<String, String> {
        val base = root.toPath().toAbsolutePath().normalize()
        require(Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS))
        val result = sortedMapOf<String, String>()
        var count = 0
        var remaining = 512L * 1024 * 1024
        Files.walk(base).use { paths ->
            paths.filter { it != base }.forEach { path ->
                require(++count <= 10000)
                require(!Files.isSymbolicLink(path))
                val name = base.relativize(path).joinToString("/")
                require(name.length <= 1024 && name.split('/').size <= 32)
                if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                    require(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    val digest = MessageDigest.getInstance("SHA-256")
                    Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS).use { input ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            require(n.toLong() <= remaining)
                            remaining -= n
                            digest.update(buf, 0, n)
                        }
                    }
                    result[name] = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                }
            }
        }
        return result
    }
    fun verify(root: File, expected: Map<String, String>): Boolean = inventory(root) == expected
}
