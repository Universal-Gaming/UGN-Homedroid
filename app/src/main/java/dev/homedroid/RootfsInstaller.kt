package dev.homedroid

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Install a TAR/GZIP rootfs or preserve ZIP compatibility through a staged transaction. */
object RootfsInstaller {
    fun install(destination: File, archive: File, archiveType: String = archive.extension.lowercase()) {
        val stage = File(destination.parentFile, ".${destination.name}.partial")
        stage.deleteRecursivelySafely()
        stage.mkdirs()
        try {
            archive.inputStream().use { input ->
                if (archiveType == "zip") extractZip(input, stage) else TarRootfsExtractor(stage).extract(archive)
            }
            RootfsTransaction(destination).use { it.commit(stage) }
        } catch (e: Exception) {
            stage.deleteRecursivelySafely()
            throw e
        }
    }

    private fun extractZip(input: InputStream, stage: File) {
        var entries = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++entries > 100_000) throw IOException("Too many ZIP entries")
                val rel = safePath(entry.name)
                val target = File(stage, rel)
                if (!target.canonicalPath.startsWith(stage.canonicalPath + File.separator)) throw IOException("ZIP path escapes rootfs")
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { out -> zip.copyTo(out) }
                }
            }
        }
    }

    private fun safePath(name: String): String {
        if (name.contains('\u0000') || name.contains('\\') || name.startsWith("/")) throw IOException("Unsafe ZIP path")
        val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) throw IOException("Unsafe ZIP path")
        if (parts.isEmpty()) return ""
        return parts.joinToString("/")
    }

    private fun File.deleteRecursivelySafely() {
        if (!exists()) return
        java.nio.file.Files.walk(toPath()).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { java.nio.file.Files.deleteIfExists(it) }
        }
    }
}
