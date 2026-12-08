package com.freshstock.pos.domain.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Generates and verifies password hashes compatible with Django's PBKDF2PasswordHasher
 * (`pbkdf2_sha256$<iterations>$<salt>$<base64_digest>`) so local POS accounts synced
 * to the Online Portal work automatically with Portal authentication.
 */
object PortalPasswordHasher {
    const val ALGORITHM = "pbkdf2_sha256"
    const val DEFAULT_ITERATIONS = 60_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private val random = SecureRandom()

    fun isDjangoHash(stored: String): Boolean = stored.startsWith("$ALGORITHM\$")

    fun needsIterationRehash(stored: String): Boolean {
        if (stored.isBlank()) return false
        if (!isDjangoHash(stored)) return true
        val parts = stored.split('$', limit = 4)
        if (parts.size != 4 || parts[0] != ALGORITHM) return true
        val iterations = parts[1].toIntOrNull() ?: return true
        return iterations > DEFAULT_ITERATIONS
    }

    fun hash(
        rawPassword: String,
        iterations: Int = DEFAULT_ITERATIONS,
        explicitSalt: String? = null
    ): String {
        val salt = explicitSalt ?: buildString(22) {
            repeat(22) { append(SALT_ALPHABET[random.nextInt(SALT_ALPHABET.length)]) }
        }
        val dk = deriveKey(rawPassword, salt, iterations)
        val b64 = Base64.getEncoder().encodeToString(dk)
        return "$ALGORITHM\$$iterations\$$salt\$$b64"
    }

    fun verify(rawPassword: String, stored: String): Boolean {
        if (stored.isBlank()) return false
        if (!isDjangoHash(stored)) {
            return MessageDigest.isEqual(
                rawPassword.toByteArray(Charsets.UTF_8),
                stored.toByteArray(Charsets.UTF_8)
            )
        }
        val parts = stored.split('$', limit = 4)
        if (parts.size != 4 || parts[0] != ALGORITHM) return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return false
        val salt = parts[2]
        val expectedB64 = parts[3]
        val dk = deriveKey(rawPassword, salt, iterations)
        val actualB64 = Base64.getEncoder().encodeToString(dk)
        return MessageDigest.isEqual(
            actualB64.toByteArray(Charsets.UTF_8),
            expectedB64.toByteArray(Charsets.UTF_8)
        )
    }

    private fun deriveKey(rawPassword: String, salt: String, iterations: Int): ByteArray {
        val spec = PBEKeySpec(
            rawPassword.toCharArray(),
            salt.toByteArray(Charsets.UTF_8),
            iterations,
            KEY_LENGTH_BITS
        )
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }
}
