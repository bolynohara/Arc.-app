package com.example.core.sports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FootballApiPasscodeGuardTest {

    @Test
    fun hashAndVerifyWithSaltedPbkdf2MatchesOnlyCorrectInput() {
        val (hash1, salt1) = FootballApiPasscodeGuard.hashNewPasscode("test_secret_1")
        val (hash2, salt2) = FootballApiPasscodeGuard.hashNewPasscode("test_secret_1")

        assertNotEquals(salt1, salt2)
        assertNotEquals(hash1, hash2)
        assertTrue(FootballApiPasscodeGuard.verify("test_secret_1", hash1, salt1, envOverride = null))
        assertFalse(FootballApiPasscodeGuard.verify("wrong_secret", hash1, salt1, envOverride = null))
        assertFalse(FootballApiPasscodeGuard.verify("", hash1, salt1, envOverride = null))
    }

    @Test
    fun envOverrideTakesPrecedenceOverStoredHash() {
        val (hash, salt) = FootballApiPasscodeGuard.hashNewPasscode("local_fallback")
        assertTrue(FootballApiPasscodeGuard.verify("env_pass", hash, salt, envOverride = "env_pass"))
        assertFalse(FootballApiPasscodeGuard.verify("local_fallback", hash, salt, envOverride = "env_pass"))
    }

    @Test
    fun hexRoundTripHandlesValidAndInvalidInputs() {
        val bytes = byteArrayOf(0x00, 0x0F, 0x7A, 0xFF.toByte())
        val hex = FootballApiPasscodeGuard.bytesToHex(bytes)
        assertEquals("000f7aff", hex)
        assertTrue(bytes.contentEquals(FootballApiPasscodeGuard.hexToBytes(hex)))
        assertEquals(null, FootballApiPasscodeGuard.hexToBytes("abc"))
        assertEquals(null, FootballApiPasscodeGuard.hexToBytes("zzzz"))
    }
}
