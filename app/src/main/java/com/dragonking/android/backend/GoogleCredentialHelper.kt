package com.dragonking.android.backend

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID

sealed interface GoogleSignInCredentialResult {
    data class Success(
        val idToken: String,
        val email: String?,
        val displayName: String?,
        val rawNonce: String? = null
    ) : GoogleSignInCredentialResult
    data class Cancelled(val reason: String) : GoogleSignInCredentialResult
    data class NotConfigured(val message: String) : GoogleSignInCredentialResult
    data class Failed(val message: String) : GoogleSignInCredentialResult
}

/**
 * Google Sign-In via Jetpack Credential Manager (`GetGoogleIdOption`).
 * Deliberately separate from [PlayGamesServicesBridge], which handles future Google Play Games Services
 * cloud achievements and Play Games leaderboards.
 */
object GoogleCredentialHelper {
    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    suspend fun requestGoogleIdToken(activityContext: Context): GoogleSignInCredentialResult {
        val cfg = SupabaseConfig.current()
        if (!cfg.isGoogleSignInConfigured) {
            return GoogleSignInCredentialResult.NotConfigured(
                "Google Sign-In requires GOOGLE_WEB_CLIENT_ID in supabase/config/config.kt."
            )
        }
        val hostContext: Context = findActivity(activityContext) ?: activityContext
        return runCatching {
            val rawNonce = UUID.randomUUID().toString()
            val hashedNonce = MessageDigest.getInstance("SHA-256")
                .digest(rawNonce.toByteArray())
                .joinToString("") { "%02x".format(it) }

            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(cfg.googleWebClientId)
                .setAutoSelectEnabled(false)
                .setNonce(hashedNonce)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val credentialManager = CredentialManager.create(hostContext)
            val result = credentialManager.getCredential(
                request = request,
                context = hostContext
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleSignInCredentialResult.Success(
                    idToken = googleCred.idToken,
                    email = googleCred.id,
                    displayName = googleCred.displayName,
                    rawNonce = rawNonce
                )
            } else {
                GoogleSignInCredentialResult.Failed("Unsupported credential type returned.")
            }
        }.getOrElse { ex ->
            val msg = ex.message.orEmpty()
            if (msg.contains("cancel", ignoreCase = true)) {
                GoogleSignInCredentialResult.Cancelled("Sign-in cancelled.")
            } else {
                GoogleSignInCredentialResult.Failed(msg.ifBlank { "Google Sign-In failed." })
            }
        }
    }
}

/**
 * Dedicated separation boundary for future Google Play Games Services (GPGS v2) integration.
 * Kept independent from Google Sign-In authentication & Supabase account identity.
 */
interface PlayGamesServicesBridge {
    val isAvailable: Boolean
    suspend fun syncAchievementUnlock(gpgsAchievementId: String): Boolean
    suspend fun submitPlayGamesScore(gpgsLeaderboardId: String, score: Long): Boolean
}

object NoOpPlayGamesServicesBridge : PlayGamesServicesBridge {
    override val isAvailable: Boolean = false
    override suspend fun syncAchievementUnlock(gpgsAchievementId: String): Boolean = false
    override suspend fun submitPlayGamesScore(gpgsLeaderboardId: String, score: Long): Boolean = false
}
