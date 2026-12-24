package com.example.core.sports

import com.example.BuildConfig
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Verifies the passcode required to turn ON the Football API.
 *
 * Security model:
 * - Never hardcodes a literal passcode in source code.
 * - If `BuildConfig.FOOTBALL_API_PASSCODE` is configured via AI Studio Secrets,
 *   that value always takes precedence and is compared in constant time.
 * - Otherwise, falls back to a per-device salted PBKDF2-HMAC-SHA256 hash saved
 *   in DataStore on first-run claim so the preview remains usable without `.env` edits.
 */
object FootballApiPasscodeGuard {
    private const val PLACEHOLDER_VALUE = "MY_FOOTBALL_API_PASSCODE"
    private const val PBKDF2_ITERATIONS = 10_000
    private const val PBKDF2_KEY_BITS = 256
    private const val SALT_BYTES = 16

    const val MAX_FAILED_ATTEMPTS = 5
    const val LOCKOUT_DURATION_MS = 30_000L

    private val secureRandom = SecureRandom()

    fun configuredEnvPasscode(): String? {
        val raw = BuildConfig.FOOTBALL_API_PASSCODE.trim()
        if (raw.isEmpty() || raw.equals(PLACEHOLDER_VALUE, ignoreCase = true)) return null
        return raw
    }

    fun isEnvPasscodeConfigured(): Boolean = configuredEnvPasscode() != null

    fun needsInitialSetup(storedHashHex: String, storedSaltHex: String): Boolean {
        if (isEnvPasscodeConfigured()) return false
        return storedHashHex.isBlank() || storedSaltHex.isBlank()
    }

    fun verify(
        input: String,
        storedHashHex: String,
        storedSaltHex: String,
        envOverride: String? = configuredEnvPasscode()
    ): Boolean {
        val candidate = input.trim()
        if (candidate.isEmpty()) return false

        if (!envOverride.isNullOrBlank()) {
            return constantTimeEquals(
                candidate.toByteArray(StandardCharsets.UTF_8),
                envOverride.trim().toByteArray(StandardCharsets.UTF_8)
            )
        }

        if (storedHashHex.isBlank() || storedSaltHex.isBlank()) return false
        val salt = hexToBytes(storedSaltHex) ?: return false
        val expected = hexToBytes(storedHashHex) ?: return false
        val computed = derivePbkdf2(candidate, salt)
        return constantTimeEquals(computed, expected)
    }

    fun hashNewPasscode(passcode: String): Pair<String, String> {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val hash = derivePbkdf2(passcode.trim(), salt)
        return bytesToHex(hash) to bytesToHex(salt)
    }

    private fun derivePbkdf2(passcode: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passcode.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    internal fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        return a.isNotEmpty() && MessageDigest.isEqual(a, b)
    }

    internal fun bytesToHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef".toCharArray()
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }

    internal fun hexToBytes(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}
