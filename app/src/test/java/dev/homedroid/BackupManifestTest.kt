package dev.homedroid

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class BackupManifestTest {
    @get:Rule val temp = TemporaryFolder()
    @Test fun detectsChangedMissingAndExtraFiles() {
        val f = temp.root.resolve("a")
        f.writeText("abc")
        val m = BackupManifest.inventory(temp.root)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", m["a"])
        assertTrue(BackupManifest.verify(temp.root, m))
        f.writeText("changed")
        assertFalse(BackupManifest.verify(temp.root, m))
        f.writeText("abc")
        val extra = temp.root.resolve("extra")
        extra.writeText("x")
        assertFalse(BackupManifest.verify(temp.root, m))
        extra.delete()
        f.delete()
        assertFalse(BackupManifest.verify(temp.root, m))
    }
    @Test fun rejectsSymlinks() {
        val link = temp.root.resolve("link").toPath()
        Files.createSymbolicLink(link, temp.root.toPath())
        try {
            assertTrue(runCatching { BackupManifest.inventory(temp.root) }.isFailure)
        } finally { Files.delete(link) }
    }
}
