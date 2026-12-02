package com.dragonking.android.progression

import java.util.Locale
import java.util.UUID

/**
 * Supported authentication providers.
 * [GOOGLE] and [EMAIL] are reserved for future online account linking without changing
 * the stable local [LocalPlayerAccount.playerId] or player progression structure.
 */
enum class AuthProvider {
    NONE,
    GUEST,
    GOOGLE,
    EMAIL
}

data class LocalPlayerAccount(
    val playerId: String = "",
    val username: String = "",
    val age: Int = 0,
    val accountCreated: Boolean = false,
    val authProvider: AuthProvider = AuthProvider.NONE,
    val createdAtEpochMillis: Long = 0L,
    val usernameClaimed: Boolean = true,
    val maskedEmail: String = "",
    val createdAtIso: String = "",
    val lastLoginAtIso: String = ""
) {
    val hasValidAccount: Boolean
        get() = accountCreated &&
            playerId.isNotBlank() &&
            username.isNotBlank() &&
            (age == 0 || age in GuestAccountValidator.MIN_AGE..GuestAccountValidator.MAX_AGE) &&
            authProvider != AuthProvider.NONE
}

sealed interface FieldValidationResult {
    data object Valid : FieldValidationResult
    data class Invalid(val message: String) : FieldValidationResult

    val isValid: Boolean get() = this is Valid
    val errorOrNull: String? get() = (this as? Invalid)?.message
}

data class GuestAccountFormState(
    val usernameInput: String = "",
    val ageInput: String = "",
    val usernameError: String? = null,
    val ageError: String? = null,
    val isSubmitting: Boolean = false
)

object GuestAccountValidator {
    const val MIN_USERNAME_LENGTH = 3
    const val MAX_USERNAME_LENGTH = 16
    const val MIN_AGE = 5
    const val MAX_AGE = 120

    fun validateUsername(
        rawInput: String,
        existingNormalizedUsernames: Set<String> = emptySet()
    ): FieldValidationResult {
        if (rawInput.isEmpty()) {
            return FieldValidationResult.Invalid("Player username cannot be empty.")
        }
        if (rawInput.any { it.isWhitespace() }) {
            return FieldValidationResult.Invalid(
                "Spaces are not allowed. Use letters and numbers only (A-Z, a-z, 0-9)."
            )
        }
        val hasDisallowedChar = rawInput.any { ch ->
            !(ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9')
        }
        if (hasDisallowedChar) {
            return FieldValidationResult.Invalid(
                "Only letters (A-Z, a-z) and numbers (0-9) are allowed."
            )
        }
        if (rawInput.length < MIN_USERNAME_LENGTH) {
            return FieldValidationResult.Invalid(
                "Username must be at least $MIN_USERNAME_LENGTH characters."
            )
        }
        if (rawInput.length > MAX_USERNAME_LENGTH) {
            return FieldValidationResult.Invalid(
                "Username must be $MAX_USERNAME_LENGTH characters or fewer."
            )
        }
        val normalized = rawInput.lowercase(Locale.US)
        if (normalized in existingNormalizedUsernames) {
            return FieldValidationResult.Invalid(
                "That username is already taken. Please choose another."
            )
        }
        return FieldValidationResult.Valid
    }

    fun validateAge(rawInput: String): FieldValidationResult {
        if (rawInput.isEmpty()) {
            return FieldValidationResult.Invalid("Age is required.")
        }
        if (rawInput.any { it !in '0'..'9' }) {
            return FieldValidationResult.Invalid("Enter a valid numeric age using digits only.")
        }
        val parsed = rawInput.toIntOrNull()
            ?: return FieldValidationResult.Invalid("Enter a valid numeric age between $MIN_AGE and $MAX_AGE.")
        if (parsed !in MIN_AGE..MAX_AGE) {
            return FieldValidationResult.Invalid("Enter a realistic age between $MIN_AGE and $MAX_AGE.")
        }
        return FieldValidationResult.Valid
    }

    fun generateStablePlayerId(): String {
        val raw = UUID.randomUUID().toString().replace("-", "").take(8).uppercase(Locale.US)
        return "DK-$raw"
    }
}
