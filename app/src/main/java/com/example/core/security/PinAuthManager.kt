package com.example.core.security

import com.example.core.config.ServerConfig
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

sealed class AuthResult {
    data class Success(val token: String) : AuthResult()
    data class InvalidPin(val remainingAttempts: Int) : AuthResult()
    data class LockedOut(val retryAfterSeconds: Long) : AuthResult()
}

class PinAuthManager {

    private data class Session(val token: String, val expiresAtMs: Long, val clientIp: String)
    private data class AttemptState(var failures: Int = 0, var lockedUntilMs: Long = 0L)

    private val sessions = ConcurrentHashMap<String, Session>()
    private val attemptsByIp = ConcurrentHashMap<String, AttemptState>()
    private val secureRandom = SecureRandom()

    @Volatile
    private var currentSaltHex: String = ""

    @Volatile
    private var currentHashHex: String = ""

    fun updateCredentials(saltHex: String, hashHex: String, invalidateSessions: Boolean) {
        val changed = saltHex != currentSaltHex || hashHex != currentHashHex
        currentSaltHex = saltHex
        currentHashHex = hashHex
        if (invalidateSessions && changed) {
            sessions.clear()
        }
    }

    fun authenticate(pinInput: String, clientIp: String, nowMs: Long = System.currentTimeMillis()): AuthResult {
        val attempt = attemptsByIp.getOrPut(clientIp) { AttemptState() }
        synchronized(attempt) {
            if (attempt.lockedUntilMs > nowMs) {
                val waitSec = ((attempt.lockedUntilMs - nowMs) + 999L) / 1000L
                return AuthResult.LockedOut(waitSec.coerceAtLeast(1L))
            }

            if (currentSaltHex.isBlank() || currentHashHex.isBlank()) {
                return AuthResult.InvalidPin(MAX_FAILED_ATTEMPTS)
            }

            val trimmed = pinInput.trim()
            val candidateValid = isValidPinFormat(trimmed) &&
                verifyHash(trimmed, currentSaltHex, currentHashHex)

            return if (candidateValid) {
                attempt.failures = 0
                attempt.lockedUntilMs = 0L
                pruneExpiredSessions(nowMs)
                val token = generateSessionToken()
                sessions[token] = Session(
                    token = token,
                    expiresAtMs = nowMs + SESSION_TTL_MS,
                    clientIp = clientIp
                )
                AuthResult.Success(token)
            } else {
                attempt.failures += 1
                if (attempt.failures >= MAX_FAILED_ATTEMPTS) {
                    attempt.failures = 0
                    attempt.lockedUntilMs = nowMs + LOCKOUT_DURATION_MS
                    AuthResult.LockedOut(LOCKOUT_DURATION_MS / 1000L)
                } else {
                    AuthResult.InvalidPin(MAX_FAILED_ATTEMPTS - attempt.failures)
                }
            }
        }
    }

    fun isValidSession(token: String?, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (token.isNullOrBlank()) return false
        val session = sessions[token] ?: return false
        if (session.expiresAtMs <= nowMs) {
            sessions.remove(token)
            return false
        }
        return true
    }

    fun revokeSession(token: String?) {
        if (!token.isNullOrBlank()) {
            sessions.remove(token)
        }
    }

    fun clearAllSessions() {
        sessions.clear()
    }

    fun extractTokenFromCookie(cookieHeader: String?): String? {
        if (cookieHeader.isNullOrBlank()) return null
        return cookieHeader
            .split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("$SESSION_COOKIE_NAME=") }
            ?.substringAfter("$SESSION_COOKIE_NAME=")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    private fun pruneExpiredSessions(nowMs: Long) {
        sessions.entries.removeIf { it.value.expiresAtMs <= nowMs }
    }

    private fun generateSessionToken(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return bytes.toHex()
    }

    companion object {
        const val SESSION_COOKIE_NAME = "wn_session"
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 30_000L
        const val SESSION_TTL_MS = 24 * 60 * 60 * 1000L

        fun isValidPinFormat(pin: String): Boolean {
            return pin.length in ServerConfig.MIN_PIN_LENGTH..ServerConfig.MAX_PIN_LENGTH &&
                pin.all { it in '0'..'9' }
        }

        fun hashPin(pin: String): Pair<String, String> {
            val salt = ByteArray(16)
            SecureRandom().nextBytes(salt)
            val hash = sha256(salt, pin.toByteArray(Charsets.UTF_8))
            return salt.toHex() to hash.toHex()
        }

        fun verifyHash(pin: String, saltHex: String, expectedHashHex: String): Boolean {
            val salt = saltHex.fromHexOrNull() ?: return false
            val expected = expectedHashHex.fromHexOrNull() ?: return false
            val actual = sha256(salt, pin.toByteArray(Charsets.UTF_8))
            return MessageDigest.isEqual(actual, expected)
        }

        private fun sha256(salt: ByteArray, data: ByteArray): ByteArray {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            digest.update(data)
            return digest.digest()
        }

        private fun ByteArray.toHex(): String = buildString(size * 2) {
            for (b in this@toHex) {
                val i = b.toInt() and 0xFF
                append(HEX_CHARS[i ushr 4])
                append(HEX_CHARS[i and 0x0F])
            }
        }

        private fun String.fromHexOrNull(): ByteArray? {
            if (length % 2 != 0) return null
            val out = ByteArray(length / 2)
            for (i in indices step 2) {
                val hi = digitToIntOrNull(this[i]) ?: return null
                val lo = digitToIntOrNull(this[i + 1]) ?: return null
                out[i / 2] = ((hi shl 4) or lo).toByte()
            }
            return out
        }

        private fun digitToIntOrNull(ch: Char): Int? = when (ch) {
            in '0'..'9' -> ch - '0'
            in 'a'..'f' -> ch - 'a' + 10
            in 'A'..'F' -> ch - 'A' + 10
            else -> null
        }

        private const val HEX_CHARS = "0123456789abcdef"
    }
}
