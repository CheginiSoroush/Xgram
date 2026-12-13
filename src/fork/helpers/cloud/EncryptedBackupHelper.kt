// xgram: password-encrypted local settings backup, complementing the cloud sync and the
// plain-text export — AES-256-GCM with a PBKDF2 key so the file is safe to store anywhere
package com.xgram.helpers.cloud

import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object EncryptedBackupHelper {

    // "XGEB" + format version
    private val MAGIC = byteArrayOf(0x58, 0x45, 0x47, 0x42, 0x01)
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private const val ITERATIONS = 120_000
    const val FILENAME_SUFFIX = ".xgram-settings.enc"
    const val MIME = "application/octet-stream"

    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size > MAGIC.size && MAGIC.indices.all { bytes[it] == MAGIC[it] }

    fun encrypt(plain: String, password: String): ByteArray {
        val salt = ByteArray(SALT_LEN).also { java.security.SecureRandom().nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = ByteArray(IV_LEN).also { cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, it)) }
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return MAGIC + salt + iv + body
    }

    /** returns the decrypted json, or null when the password/format is wrong */
    fun decrypt(bytes: ByteArray, password: String): String? {
        if (!isEncrypted(bytes)) return null
        return try {
            var off = MAGIC.size
            val salt = bytes.copyOfRange(off, off + SALT_LEN); off += SALT_LEN
            val iv = bytes.copyOfRange(off, off + IV_LEN); off += IV_LEN
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(bytes.copyOfRange(off, bytes.size)), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
