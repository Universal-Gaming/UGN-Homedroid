package dev.homedroid

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Authenticated encryption for bounded backup payloads. */
object BackupCrypto {
    private val magic = byteArrayOf(85, 71, 78, 1)
    private const val limit = 16 * 1024 * 1024
    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, nonce: ByteArray): Cipher {
        require(password.isNotEmpty())
        val spec = PBEKeySpec(password, salt, 600000, 256)
        val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
            finally { spec.clearPassword() }
        return try { Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(magic + salt + nonce)
        } } finally { key.fill(0) }
    }
    fun encrypt(data: ByteArray, password: CharArray): ByteArray {
        require(data.size <= limit)
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val nonce = ByteArray(12).also(random::nextBytes)
        return magic + salt + nonce + cipher(Cipher.ENCRYPT_MODE, password, salt, nonce).doFinal(data)
    }
    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        require(data.size in 48..(limit + 48) && data.copyOfRange(0, 4).contentEquals(magic))
        return cipher(Cipher.DECRYPT_MODE, password, data.copyOfRange(4, 20), data.copyOfRange(20, 32)).doFinal(data, 32, data.size - 32)
    }
}
