package dev.homedroid

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption

/** Swap a verified, quiescent data directory; retain the previous tree for recovery. */
object BackupRestore {
    @Synchronized fun replace(staged: File, target: File, verify: (File) -> Boolean): File {
        val source = staged.toPath().toAbsolutePath().normalize()
        val dest = target.toPath().toAbsolutePath().normalize()
        require(source.parent == dest.parent && source != dest)
        require(Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS))
        require(Files.isDirectory(dest, LinkOption.NOFOLLOW_LINKS))
        require(verify(source.toFile()))
        val recovery = Files.createTempDirectory(dest.parent, "restore-recovery-")
        val previous = recovery.resolve("previous")
        try {
            Files.move(dest, previous, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            Files.deleteIfExists(recovery)
            throw e
        }
        try {
            Files.move(source, dest, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            try { Files.move(previous, dest, StandardCopyOption.ATOMIC_MOVE); Files.deleteIfExists(recovery) }
            catch (rollback: Exception) { e.addSuppressed(rollback) }
            throw e
        }
        return previous.toFile()
    }
}
