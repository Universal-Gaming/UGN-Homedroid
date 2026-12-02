package dev.homedroid

import java.io.*
import java.nio.file.Files

/** Only for quiescent private regular-file data, not a Linux root filesystem. */
object BackupManager {
    private const val LIMIT = 16 * 1024 * 1024
    fun export(root: File, password: CharArray): ByteArray {
        val manifest = BackupManifest.inventory(root)
        require(manifest.isNotEmpty())
        val buffer = ByteArrayOutputStream()
        val bounded = object : OutputStream() {
            override fun write(b: Int) {
                require(buffer.size() < LIMIT)
                buffer.write(b)
            }
            override fun write(b: ByteArray, off: Int, len: Int) {
                require(len <= LIMIT - buffer.size())
                buffer.write(b, off, len)
            }
        }
        DataOutputStream(bounded).use { out ->
            out.writeInt(manifest.size)
            manifest.forEach { (name, hash) -> out.writeUTF(name); out.writeUTF(hash) }
            BackupExport.write(root, out, maxBytes = LIMIT.toLong())
        }
        require(BackupManifest.verify(root, manifest))
        return BackupCrypto.encrypt(buffer.toByteArray(), password)
    }

    @Synchronized fun restore(encrypted: ByteArray, password: CharArray, target: File): File {
        val parent = target.absoluteFile.parentFile ?: throw IOException("Missing parent")
        val plain = BackupCrypto.decrypt(encrypted, password)
        try {
            DataInputStream(plain.inputStream()).use { input ->
                val count = input.readInt()
                require(count in 1..10000)
                val expected = sortedMapOf<String, String>()
                repeat(count) {
                    val name = input.readUTF()
                    BackupCore.safePath(name)
                    val hash = input.readUTF()
                    require(hash.matches(Regex("[0-9a-f]{64}")))
                    require(expected.put(name, hash) == null)
                }
                val staged = BackupCore.stage(input, parent, maxBytes = LIMIT.toLong(), maxCompressedBytes = LIMIT.toLong())
                try {
                    return BackupRestore.replace(staged, target) { BackupManifest.verify(it, expected) }
                } finally {
                    if (staged.exists()) staged.deleteRecursively()
                }
            }
        } finally { plain.fill(0) }
    }
}
