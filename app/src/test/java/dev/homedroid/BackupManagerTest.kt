package dev.homedroid

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class BackupManagerTest {
    @get:Rule val temp = TemporaryFolder()
    @Test fun encryptedRoundTripRetainsPreviousData() {
        val source = temp.newFolder("source")
        val target = temp.newFolder("target")
        source.resolve("index.html").writeText("new")
        target.resolve("index.html").writeText("old")
        val password = "test password".toCharArray()
        val encrypted = BackupManager.export(source, password)
        assertTrue(runCatching { BackupManager.restore(encrypted, "wrong".toCharArray(), target) }.isFailure)
        assertEquals("old", target.resolve("index.html").readText())
        val previous = BackupManager.restore(encrypted, password, target)
        assertEquals("new", target.resolve("index.html").readText())
        assertEquals("old", previous.resolve("index.html").readText())
    }
}
