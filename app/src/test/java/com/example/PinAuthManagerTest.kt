package com.example

import com.example.core.security.AuthResult
import com.example.core.security.PinAuthManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinAuthManagerTest {

    @Test
    fun pinFormatValidation_acceptsFourToSixDigitsOnly() {
        assertTrue(PinAuthManager.isValidPinFormat("1234"))
        assertTrue(PinAuthManager.isValidPinFormat("123456"))
        assertFalse(PinAuthManager.isValidPinFormat("123"))
        assertFalse(PinAuthManager.isValidPinFormat("1234567"))
        assertFalse(PinAuthManager.isValidPinFormat("12ab"))
    }

    @Test
    fun authenticate_validPinCreatesSession_andCookieExtractsToken() {
        val manager = PinAuthManager()
        val (salt, hash) = PinAuthManager.hashPin("482910")
        manager.updateCredentials(salt, hash, invalidateSessions = true)

        val res = manager.authenticate("482910", clientIp = "192.168.1.50", nowMs = 1_000L)
        assertTrue(res is AuthResult.Success)
        val token = (res as AuthResult.Success).token
        assertTrue(manager.isValidSession(token, nowMs = 2_000L))
        assertEquals(token, manager.extractTokenFromCookie("other=1; wn_session=$token; theme=dark"))
        assertNull(manager.extractTokenFromCookie("other=1"))

        manager.revokeSession(token)
        assertFalse(manager.isValidSession(token, nowMs = 2_000L))
    }

    @Test
    fun authenticate_locksOutAfterFiveFailures() {
        val manager = PinAuthManager()
        val (salt, hash) = PinAuthManager.hashPin("998877")
        manager.updateCredentials(salt, hash, invalidateSessions = true)

        repeat(4) { idx ->
            val r = manager.authenticate("000000", "192.168.1.99", nowMs = 1_000L)
            assertTrue(r is AuthResult.InvalidPin)
            assertEquals(4 - idx, (r as AuthResult.InvalidPin).remainingAttempts)
        }
        val fifth = manager.authenticate("000000", "192.168.1.99", nowMs = 1_000L)
        assertTrue(fifth is AuthResult.LockedOut)

        val blocked = manager.authenticate("998877", "192.168.1.99", nowMs = 5_000L)
        assertTrue(blocked is AuthResult.LockedOut)

        val recovered = manager.authenticate("998877", "192.168.1.99", nowMs = 35_000L)
        assertTrue(recovered is AuthResult.Success)
    }

    @Test
    fun updateCredentials_invalidatesExistingSessions() {
        val manager = PinAuthManager()
        val (salt1, hash1) = PinAuthManager.hashPin("112233")
        manager.updateCredentials(salt1, hash1, invalidateSessions = true)
        val token = (manager.authenticate("112233", "10.0.0.2", 1_000L) as AuthResult.Success).token
        assertTrue(manager.isValidSession(token, 2_000L))

        val (salt2, hash2) = PinAuthManager.hashPin("445566")
        manager.updateCredentials(salt2, hash2, invalidateSessions = true)
        assertFalse(manager.isValidSession(token, 2_000L))
    }
}
