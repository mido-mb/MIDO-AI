package com.example.data.cloud

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts API keys on the phone with a passphrase only the account owner knows.
 * Nothing here is secret in the APK: without that passphrase the ciphertext in
 * Firestore is useless, including to whoever owns the Firebase project. The
 * passphrase itself never leaves the phone.
 *
 * Envelope: v1:<salt b64>:<iv b64>:<ciphertext b64>. AES-256-GCM, key from
 * PBKDF2-HMAC-SHA256. GCM's tag is what tells us a passphrase is wrong.
 */
class VaultCrypto(private val passphrase: CharArray) {
    private val random = SecureRandom()
    private val derived = mutableMapOf<String, SecretKeySpec>()
    private val sessionSalt = ByteArray(16).also { random.nextBytes(it) }

    private fun keyFor(salt: ByteArray): SecretKeySpec =
        derived.getOrPut(Base64.encodeToString(salt, Base64.NO_WRAP)) {
            val spec = PBEKeySpec(passphrase, salt, ITERATIONS, 256)
            try {
                SecretKeySpec(
                    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,
                    "AES"
                )
            } finally {
                spec.clearPassword()
            }
        }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keyFor(sessionSalt), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
        return "v1:${b64(sessionSalt)}:${b64(iv)}:${b64(ct)}"
    }

    /** Throws if the passphrase is wrong or the ciphertext was tampered with. */
    fun decrypt(envelope: String): String {
        if (envelope.isEmpty()) return ""
        val parts = envelope.split(":")
        require(parts.size == 4 && parts[0] == "v1") { "Unknown vault format" }
        fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keyFor(unb64(parts[1])), GCMParameterSpec(128, unb64(parts[2])))
        return String(cipher.doFinal(unb64(parts[3])), Charsets.UTF_8)
    }

    companion object {
        private const val ITERATIONS = 210_000
        const val MIN_PASSPHRASE_LENGTH = 8
        fun isEncrypted(value: String) = value.startsWith("v1:")
    }
}
