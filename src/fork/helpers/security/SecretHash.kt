package com.xgram.helpers.security

import android.content.SharedPreferences
import android.util.Base64
import androidx.core.content.edit
import org.telegram.messenger.FileLog
import org.telegram.messenger.Utilities
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object SecretHash {
    private const val PBKDF2_PREFIX = "xg2:"
    private const val DEFAULT_ITERATIONS = 120_000
    private const val KEY_BITS = 256

    // xgram: legacy format = SHA-256(salt ‖ code ‖ salt) hex, kept for transparent migration
    private fun legacyHash(code: String, salt: ByteArray): String {
        val pwd = code.toByteArray(StandardCharsets.UTF_8)
        val bytes = ByteArray(32 + pwd.size)
        System.arraycopy(salt, 0, bytes, 0, 16)
        System.arraycopy(pwd, 0, bytes, 16, pwd.size)
        System.arraycopy(salt, 0, bytes, pwd.size + 16, 16)
        return Utilities.bytesToHex(Utilities.computeSHA256(bytes, 0, bytes.size.toLong()))
    }

    private fun pbkdf2(code: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(code.toCharArray(), salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    // "xg2:<iterations>:<b64 salt>:<b64 derived>" — the salt travels with the hash, so the saltKey pref is legacy-only
    private fun newRecord(code: String, salt: ByteArray): String {
        val derived = pbkdf2(code, salt, DEFAULT_ITERATIONS)
        return PBKDF2_PREFIX + DEFAULT_ITERATIONS + ":" +
            Base64.encodeToString(salt, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(derived, Base64.NO_WRAP)
    }

    fun store(prefs: SharedPreferences, hashKey: String, saltKey: String, code: String) {
        try {
            val salt = ByteArray(16).also { Utilities.random.nextBytes(it) }
            prefs.edit {
                putString(hashKey, newRecord(code, salt))
                putString(saltKey, Base64.encodeToString(salt, Base64.DEFAULT))
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }
    }

    fun verify(prefs: SharedPreferences, hashKey: String, saltKey: String, code: String): Boolean = try {
        val stored = prefs.getString(hashKey, "") ?: ""
        when {
            stored.isEmpty() -> false
            stored.startsWith(PBKDF2_PREFIX) -> verifyPbkdf2(code, stored)
            else -> verifyLegacyAndMigrate(prefs, hashKey, saltKey, stored, code)
        }
    } catch (e: Exception) {
        FileLog.e(e); false
    }

    private fun verifyPbkdf2(code: String, stored: String): Boolean {
        val parts = stored.removePrefix(PBKDF2_PREFIX).split(':')
        if (parts.size != 3) return false
        val iterations = parts[0].toIntOrNull()?.takeIf { it > 0 } ?: DEFAULT_ITERATIONS
        return try {
            val salt = Base64.decode(parts[1], Base64.NO_WRAP)
            val derived = Base64.decode(parts[2], Base64.NO_WRAP)
            // xgram: constant-time compare so a wrong code can't be probed byte by byte
            MessageDigest.isEqual(pbkdf2(code, salt, iterations), derived)
        } catch (e: Exception) {
            FileLog.e(e)
            // xgram: provider/KDF failure can't fall through to legacy (an xg2 record never matches the
            // legacy sandwich), so the only safe answer is false
            false
        }
    }

    // legacy record: verify with the old sandwich algorithm, then transparently re-hash with PBKDF2
    private fun verifyLegacyAndMigrate(
        prefs: SharedPreferences,
        hashKey: String,
        saltKey: String,
        stored: String,
        code: String,
    ): Boolean {
        val saltB64 = prefs.getString(saltKey, "") ?: ""
        val salt = if (saltB64.isNotEmpty()) Base64.decode(saltB64, Base64.DEFAULT) else ByteArray(0)
        if (stored != legacyHash(code, salt)) return false
        try {
            val salt2 = ByteArray(16).also { Utilities.random.nextBytes(it) }
            prefs.edit { putString(hashKey, newRecord(code, salt2)) }
        } catch (e: Exception) {
            // xgram: the code itself was verified — a failed KDF/provider must not lock the user out;
            // migration is retried on the next successful verify
            FileLog.e(e)
        }
        return true
    }
}
