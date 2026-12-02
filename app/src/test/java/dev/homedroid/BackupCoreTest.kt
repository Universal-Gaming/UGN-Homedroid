package dev.homedroid

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupCoreTest {
    @get:Rule val temp = TemporaryFolder()
    private fun archive(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, data) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test fun stagesRegularFiles() {
        val root = BackupCore.stage(archive("home/www/index.html" to "hello").inputStream(), temp.root)
        assertEquals("hello", root.resolve("home/www/index.html").readText())
    }

    @Test fun rejectsUnsafePathsAndCleansUp() {
        for (name in listOf("../escape", "/absolute", "a/../../escape", "a//b", "C:/file", "a\\b")) {
            assertThrows(Exception::class.java) {
                BackupCore.stage(archive(name to "bad").inputStream(), temp.root)
            }
            assertTrue(temp.root.listFiles()!!.isEmpty())
        }
    }

    @Test fun rejectsOversizedArchivesAndTooManyEntries() {
        assertThrows(Exception::class.java) {
            BackupCore.stage(archive("a" to "12345").inputStream(), temp.root, maxBytes = 4)
        }
        assertThrows(Exception::class.java) {
            BackupCore.stage(archive("a" to "1", "b" to "2").inputStream(), temp.root, maxEntries = 1)
        }
        assertTrue(temp.root.listFiles()!!.isEmpty())
    }

    @Test fun rejectsCompressedInputOverQuota() {
        assertThrows(java.io.IOException::class.java) {
            BackupCore.stage(archive("a" to "hello").inputStream(), temp.root, maxCompressedBytes = 8)
        }
        assertTrue(temp.root.listFiles()!!.isEmpty())
    }

    @Test fun knownDigest() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            BackupCore.sha256("abc".byteInputStream()))
    }
}
