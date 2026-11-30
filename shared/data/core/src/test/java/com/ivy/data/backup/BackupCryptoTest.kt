package com.ivy.data.backup

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.Test

class BackupCryptoTest {
    // low iteration count keeps the tests fast; the format stores the value used
    private val iterations = 1_000
    private val payload = """{"accounts":[],"note":"тест ₹"}""".toByteArray(Charsets.UTF_16)

    @Test
    fun `encrypt then decrypt returns the original payload`() {
        val encrypted = BackupCrypto.encrypt(payload, "s3cret", iterations)

        BackupCrypto.decrypt(encrypted, "s3cret").contentEquals(payload) shouldBe true
    }

    @Test
    fun `encrypted payload is detected and plain payload is not`() {
        BackupCrypto.isEncrypted(BackupCrypto.encrypt(payload, "pw", iterations)) shouldBe true
        BackupCrypto.isEncrypted(payload) shouldBe false
        BackupCrypto.isEncrypted(ByteArray(0)) shouldBe false
    }

    @Test
    fun `wrong password is reported as WrongBackupPasswordException`() {
        val encrypted = BackupCrypto.encrypt(payload, "right", iterations)

        shouldThrow<WrongBackupPasswordException> {
            BackupCrypto.decrypt(encrypted, "wrong")
        }
    }

    @Test
    fun `tampered ciphertext is rejected`() {
        val encrypted = BackupCrypto.encrypt(payload, "pw", iterations)
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()

        shouldThrow<WrongBackupPasswordException> {
            BackupCrypto.decrypt(encrypted, "pw")
        }
    }

    @Test
    fun `every encryption uses a fresh salt and IV`() {
        val first = BackupCrypto.encrypt(payload, "pw", iterations)
        val second = BackupCrypto.encrypt(payload, "pw", iterations)

        first.contentEquals(second) shouldBe false
        first.size shouldBe second.size
    }

    @Test
    fun `plaintext is not visible in the encrypted bytes`() {
        val encrypted = BackupCrypto.encrypt("accounts".toByteArray(), "pw", iterations)

        String(encrypted, Charsets.ISO_8859_1).contains("accounts") shouldBe false
        encrypted.size shouldNotBe 0
    }

    @Test
    fun `empty password is not allowed`() {
        shouldThrow<IllegalArgumentException> {
            BackupCrypto.encrypt(payload, "", iterations)
        }
    }
}
