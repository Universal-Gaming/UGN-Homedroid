package dev.homedroid

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class BackupRestoreTest {
    @get:Rule val temp = TemporaryFolder()
    @Test fun verificationAndRecovery() {
        val a = temp.newFolder("stage")
        val b = temp.newFolder("live")
        a.resolve("file").writeText("new")
        b.resolve("file").writeText("old")
        assertTrue(runCatching { BackupRestore.replace(a,b) { false } }.isFailure)
        assertEquals("old", b.resolve("file").readText())
        val old = BackupRestore.replace(a,b) { it.resolve("file").readText() == "new" }
        assertEquals("new", b.resolve("file").readText())
        assertEquals("old", old.resolve("file").readText())
        assertFalse(a.exists())
    }
}
