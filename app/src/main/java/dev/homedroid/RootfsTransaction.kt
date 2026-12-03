package dev.homedroid

import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/** Transactional replacement of a rootfs directory with lock and rollback. */
class RootfsTransaction(private val destination: File) : AutoCloseable {
    private var lockChannel: FileChannel? = null
    private var backup: File? = null

    fun commit(stage: File) {
        lock()
        val parent = destination.parentFile ?: throw IOException("Rootfs has no parent")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Could not create rootfs parent")
        val previous = File(parent, ".${destination.name}.rollback")
        previous.deleteRecursivelySafely()
        if (destination.exists()) {
            if (!destination.renameTo(previous)) throw IOException("Could not preserve previous rootfs")
        }
        backup = previous
        try {
            if (!stage.renameTo(destination)) throw IOException("Could not activate staged rootfs")
            previous.deleteRecursivelySafely()
            backup = null
        } catch (e: Exception) {
            rollback()
            throw e
        }
    }

    fun rollback() {
        backup?.let { previous ->
            if (previous.exists()) {
                destination.deleteRecursivelySafely()
                if (!previous.renameTo(destination)) throw IOException("Could not rollback rootfs")
            }
        }
        backup = null
    }

    private fun lock() {
        if (lockChannel != null) throw IOException("Rootfs transaction is already locked")
        val lockFile = File(destination.parentFile ?: throw IOException("Rootfs has no parent"), ".${destination.name}.install.lock")
        lockFile.parentFile?.mkdirs()
        val channel = FileChannel.open(lockFile.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE)
        try {
            channel.tryLock() ?: throw IOException("Rootfs installation is already in progress")
        } catch (e: Exception) {
            channel.close()
            throw e
        }
        lockChannel = channel
    }

    override fun close() {
        lockChannel?.close()
        lockChannel = null
    }

    companion object {
        private fun File.deleteRecursivelySafely() {
            if (!exists()) return
            val st = toPath()
            java.nio.file.Files.walk(st).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach { java.nio.file.Files.deleteIfExists(it) }
            }
        }
    }
}
