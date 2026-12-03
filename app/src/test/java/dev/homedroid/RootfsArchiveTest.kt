package dev.homedroid

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RootfsArchiveTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun zipInstallationPreservesZipSupport() {
        val zip = tmp.newFile("rootfs.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("bin/tool")); out.write("ok".toByteArray()); out.closeEntry()
        }
        val dest = tmp.newFolder("live")
        RootfsInstaller.install(dest, zip, "zip")
        assertEquals("ok", File(dest, "bin/tool").readText())
    }

    @Test fun zipPathEscapeIsRejected() {
        val zip = tmp.newFile("escape.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("../../escape")); out.write("bad".toByteArray()); out.closeEntry()
        }
        val dest = tmp.newFolder("live")
        assertThrows(IOException::class.java) { RootfsInstaller.install(dest, zip, "zip") }
        assertFalse(File(dest.parentFile, "escape").exists())
    }

    @Test fun transactionActivatesReplacementAndRemovesRollback() {
        val dest = tmp.newFolder("live")
        File(dest, "old").writeText("old")
        val stage = tmp.newFolder("stage")
        File(stage, "new").writeText("new")
        RootfsTransaction(dest).use { it.commit(stage) }
        assertEquals("new", File(dest, "new").readText())
        assertFalse(File(dest, "old").exists())
    }
}
