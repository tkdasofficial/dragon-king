package com.dragonking.android.progression

import java.util.UUID

enum class AuthProvider {
    NONE,
    LOCAL
}

data class LocalPlayerAccount(
    val playerId: String = "",
    val username: String = "",
    val age: Int = 0,
    val authProvider: AuthProvider = AuthProvider.NONE,
    val accountCreated: Boolean = false,
    val createdAtEpochMillis: Long = 0L,
    val lastLoginAtEpochMillis: Long = 0L
) {
    val hasValidAccount: Boolean
        get() = accountCreated &&
            playerId.isNotBlank() &&
            username.isNotBlank() &&
            authProvider != AuthProvider.NONE
}

sealed interface UsernameValidationResult {
    data object Valid : UsernameValidationResult
    data class Invalid(val message: String) : UsernameValidationResult
}

sealed interface AgeValidationResult {
    data class Valid(val age: Int) : AgeValidationResult
    data class Invalid(val message: String) : AgeValidationResult
}

object GuestAccountValidator {
    private val usernameRegex = Regex("^[A-Za-z0-9]{3,16}$")

    fun normalizeUsername(raw: String): String = raw.trim()

    fun validateUsername(raw: String): UsernameValidationResult {
        val trimmed = normalizeUsername(raw)
        return when {
            trimmed.isEmpty() ->
                UsernameValidationResult.Invalid("Please enter a player username.")
            trimmed.length < 3 ->
                UsernameValidationResult.Invalid("Username must be at least 3 characters.")
            trimmed.length > 16 ->
                UsernameValidationResult.Invalid("Username must be 16 characters or fewer.")
            !usernameRegex.matches(trimmed) ->
                UsernameValidationResult.Invalid("Use letters and numbers only (no spaces or special characters).")
            else -> UsernameValidationResult.Valid
        }
    }

    fun validateAge(raw: String): AgeValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return AgeValidationResult.Invalid("Please enter your age.")
        }
        val parsed = trimmed.toIntOrNull()
            ?: return AgeValidationResult.Invalid("Age must be a valid whole number.")
        return if (parsed !in 5..120) {
            AgeValidationResult.Invalid("Please enter an age between 5 and 120.")
        } else {
            AgeValidationResult.Valid(parsed)
        }
    }

    /**
     * Generates a cryptographically random RFC 4122 v4 UUID for the local offline profile.
     * Never derived from hardware identifiers, IMEI, MAC address, or Android ID.
     */
    fun generateStablePlayerId(): String = UUID.randomUUID().toString()
}
