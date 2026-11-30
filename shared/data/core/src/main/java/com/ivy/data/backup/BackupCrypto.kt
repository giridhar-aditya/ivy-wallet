package com.ivy.data.backup

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class WrongBackupPasswordException : Exception("Wrong backup password")

/**
 * Password based AES-256-GCM encryption for backup payloads.
 *
 * Layout: MAGIC (8) | PBKDF2 iterations (4) | salt (16) | IV (12) | ciphertext + GCM tag.
 * The header is authenticated as GCM additional data.
 */
@Suppress("MagicNumber")
object BackupCrypto {
    private val MAGIC = "IVYENC01".toByteArray(Charsets.US_ASCII)
    private const val SALT_SIZE = 16
    private const val IV_SIZE = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val MAX_ITERATIONS = 5_000_000
    const val DEFAULT_ITERATIONS = 210_000

    private const val HEADER_SIZE = 8 + 4 + SALT_SIZE + IV_SIZE

    fun isEncrypted(data: ByteArray): Boolean =
        data.size >= MAGIC.size && MAGIC.indices.all { data[it] == MAGIC[it] }

    fun encrypt(
        plain: ByteArray,
        password: String,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom()
    ): ByteArray {
        require(password.isNotEmpty()) { "Password must not be empty" }

        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val iv = ByteArray(IV_SIZE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_SIZE)
            .put(MAGIC).putInt(iterations).put(salt).put(iv)
            .array()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveKey(password, salt, iterations),
            GCMParameterSpec(TAG_BITS, iv)
        )
        cipher.updateAAD(header)
        return header + cipher.doFinal(plain)
    }

    /** @throws WrongBackupPasswordException if the password is wrong or the data was tampered with */
    fun decrypt(data: ByteArray, password: String): ByteArray {
        require(isEncrypted(data)) { "Not an encrypted backup" }
        require(data.size > HEADER_SIZE) { "Corrupted encrypted backup" }

        val header = data.copyOfRange(0, HEADER_SIZE)
        val buffer = ByteBuffer.wrap(header)
        buffer.position(MAGIC.size)
        val iterations = buffer.int
        require(iterations in 1..MAX_ITERATIONS) { "Corrupted encrypted backup" }
        val salt = ByteArray(SALT_SIZE).also(buffer::get)
        val iv = ByteArray(IV_SIZE).also(buffer::get)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            deriveKey(password, salt, iterations),
            GCMParameterSpec(TAG_BITS, iv)
        )
        cipher.updateAAD(header)
        return try {
            cipher.doFinal(data, HEADER_SIZE, data.size - HEADER_SIZE)
        } catch (e: BadPaddingException) {
            // AEADBadTagException: wrong key or modified data
            throw WrongBackupPasswordException().apply { initCause(e) }
        }
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        try {
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(key, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
