package dev.homedroid

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption.READ

/** Recover interrupted swaps of quiescent private directories before runtime startup. */
object BackupRestore {
    private fun sync(dir: File) { FileChannel.open(dir.toPath(), READ).use { it.force(true) } }
    private fun journal(dest: File) = File(dest.parentFile, ".${dest.name}.restore-journal")
    private fun exists(file: File) = Files.exists(file.toPath(), NOFOLLOW_LINKS)
    private fun move(from: File, to: File) = Files.move(from.toPath(), to.toPath(), ATOMIC_MOVE)
    @Synchronized fun recover(target: File): File? {
        val dest = target.absoluteFile.toPath().normalize().toFile()
        val log = journal(dest)
        if (!exists(log)) return null
        require(Files.isDirectory(log.toPath(), NOFOLLOW_LINKS))
        val previous = File(log, "previous")
        if (exists(previous)) {
            require(Files.isDirectory(previous.toPath(), NOFOLLOW_LINKS))
            if (!exists(dest)) move(previous, dest)
            else {
                require(Files.isDirectory(dest.toPath(), NOFOLLOW_LINKS))
                val retained = Files.createTempDirectory(dest.parentFile.toPath(), "restore-recovery-").toFile()
                move(previous, File(retained, "previous"))
                sync(retained); sync(log); sync(dest.parentFile)
                Files.delete(log.toPath()); sync(dest.parentFile)
                return File(retained, "previous")
            }
        }
        require(Files.isDirectory(dest.toPath(), NOFOLLOW_LINKS))
        sync(log); sync(dest.parentFile)
        Files.delete(log.toPath()); sync(dest.parentFile)
        return null
    }
    @Synchronized fun replace(staged: File, target: File, verify: (File) -> Boolean): File =
        replaceInternal(staged, target, verify) {}

    internal fun replaceInternal(staged: File, target: File, verify: (File) -> Boolean, checkpoint: (String) -> Unit): File {
        val source = staged.absoluteFile.toPath().normalize().toFile()
        val dest = target.absoluteFile.toPath().normalize().toFile()
        require(source.parentFile == dest.parentFile && source != dest && source != journal(dest))
        recover(dest)
        require(Files.isDirectory(source.toPath(), NOFOLLOW_LINKS))
        require(Files.isDirectory(dest.toPath(), NOFOLLOW_LINKS))
        require(verify(source))
        val log = journal(dest)
        Files.createDirectory(log.toPath()); sync(dest.parentFile)
        val previous = File(log, "previous")
        try {
            move(dest, previous); sync(log); sync(dest.parentFile)
            checkpoint("previous-moved")
            move(source, dest); sync(dest.parentFile)
        } catch (e: Exception) {
            try { checkpoint("rollback"); recover(dest) }
            catch (rollback: Exception) { e.addSuppressed(rollback) }
            throw e
        }
        checkpoint("installed")
        return checkNotNull(recover(dest))
    }
}
