package com.phoneagent.app.data

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Backup 3.0: optional password protection for exported backup JSON.
 * Envelope: `PABAK1:` + Base64(salt[16] | iv[12] | AES-256-GCM ciphertext+tag),
 * key derived with PBKDF2-HMAC-SHA256. Plain (v2) JSON backups remain importable.
 */
object BackupCrypto {
    const val PREFIX = "PABAK1:"
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 150_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    const val MIN_PASSWORD_LENGTH = 6

    fun isEncrypted(raw: String): Boolean = raw.trimStart().startsWith(PREFIX)

    fun encrypt(plain: String, password: String): String {
        require(password.length >= MIN_PASSWORD_LENGTH) { "Password too short" }
        val rnd = SecureRandom()
        val salt = ByteArray(SALT_LEN).also(rnd::nextBytes)
        val iv = ByteArray(IV_LEN).also(rnd::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.getEncoder().encodeToString(salt + iv + ct)
    }

    fun decrypt(raw: String, password: String): Result<String> = runCatching {
        require(isEncrypted(raw)) { "Not an encrypted backup" }
        require(password.isNotEmpty()) { "Password required" }
        val bytes = Base64.getDecoder().decode(raw.trim().removePrefix(PREFIX))
        require(bytes.size > SALT_LEN + IV_LEN + TAG_BITS / 8) { "Corrupted backup" }
        val salt = bytes.copyOfRange(0, SALT_LEN)
        val iv = bytes.copyOfRange(SALT_LEN, SALT_LEN + IV_LEN)
        val ct = bytes.copyOfRange(SALT_LEN + IV_LEN, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(TAG_BITS, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(key, "AES")
    }
}
