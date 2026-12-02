package dev.homedroid

import org.junit.Assert.*
import org.junit.Test

class BackupCryptoTest {
    @Test fun roundTripAndTamperProtection() {
        val p = "test password".toCharArray()
        val d = "backup".toByteArray()
        val e = BackupCrypto.encrypt(d,p)
        assertArrayEquals(d, BackupCrypto.decrypt(e,p))
        assertFalse(e.contentEquals(BackupCrypto.encrypt(d,p)))
        assertTrue(runCatching { BackupCrypto.decrypt(e,"wrong".toCharArray()) }.isFailure)
        e[e.lastIndex] = (e.last().toInt() xor 1).toByte()
        assertTrue(runCatching { BackupCrypto.decrypt(e,p) }.isFailure)
    }
}
