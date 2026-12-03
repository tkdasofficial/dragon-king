package com.dragonking.android.backend

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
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
 * Google Sign-In via Jetpack Credential Manager.
 *
 * Uses [GetSignInWithGoogleOption] as the primary flow for explicit Sign-In button taps,
 * with fallback to [GetGoogleIdOption] only when Sign-In-With-Google reports unavailable/no-credential
 * (never on cancellation or Developer Console configuration errors).
 *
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

    private fun resolveCredentialContext(context: Context): Context {
        return findActivity(context)?.let { MutableContextWrapper(it) } ?: context
    }

    internal fun hashNonceSha256(rawNonce: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(rawNonce.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    internal fun resolveAppSigningSha1(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = info.signingInfo
                val sig = signingInfo?.apkContentsSigners?.firstOrNull()
                    ?: signingInfo?.signingCertificateHistory?.firstOrNull()
                sig?.toByteArray()
            } else {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            }
            certBytes?.let { bytes ->
                MessageDigest.getInstance("SHA-1")
                    .digest(bytes)
                    .joinToString(":") { "%02X".format(it) }
            }
        }.getOrNull()
    }

    internal fun isDeveloperConsoleError(message: String): Boolean {
        return message.contains("28444", ignoreCase = true) ||
            message.contains("Developer console is not set up correctly", ignoreCase = true) ||
            message.contains("DEVELOPER_ERROR", ignoreCase = true)
    }

    internal fun mapCredentialException(
        ex: Throwable,
        packageName: String,
        signingSha1: String?,
        webClientId: String
    ): GoogleSignInCredentialResult {
        val msg = ex.message.orEmpty()
        return when {
            ex is GetCredentialCancellationException ||
                msg.contains("cancel", ignoreCase = true) -> {
                GoogleSignInCredentialResult.Cancelled("Sign-in cancelled.")
            }
            isDeveloperConsoleError(msg) -> {
                val projectPrefix = webClientId.substringBefore('-').ifBlank { "Google Cloud" }
                val shaHint = signingSha1 ?: "check signing keystore SHA-1"
                GoogleSignInCredentialResult.Failed(
                    "Google Sign-In Developer Console mismatch [28444]. " +
                        "In Google Cloud Console (project $projectPrefix), confirm Android OAuth client " +
                        "registers package \"$packageName\" with SHA-1 \"$shaHint\", and that the " +
                        "OAuth consent screen permits your Google account."
                )
            }
            ex is NoCredentialException -> {
                GoogleSignInCredentialResult.Failed(
                    "No Google account is signed in on this device or available for Credential Manager."
                )
            }
            else -> {
                GoogleSignInCredentialResult.Failed(
                    msg.ifBlank { "Google Sign-In failed (${ex::class.java.simpleName})." }
                )
            }
        }
    }

    suspend fun requestGoogleIdToken(activityContext: Context): GoogleSignInCredentialResult {
        val cfg = SupabaseConfig.current()
        if (!cfg.isGoogleSignInConfigured) {
            return GoogleSignInCredentialResult.NotConfigured(
                "Google Sign-In requires GOOGLE_WEB_CLIENT_ID in supabase/config/config.kt."
            )
        }
        val hostContext = resolveCredentialContext(activityContext)
        val packageName = runCatching { activityContext.packageName }.getOrDefault("com.heaven.dragonking")
        val signingSha1 = resolveAppSigningSha1(activityContext)
        val credentialManager = CredentialManager.create(hostContext)
        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = hashNonceSha256(rawNonce)

        val primaryRequest = GetCredentialRequest.Builder()
            .addCredentialOption(
                GetSignInWithGoogleOption.Builder(serverClientId = cfg.googleWebClientId)
                    .setNonce(hashedNonce)
                    .build()
            )
            .build()

        val primaryAttempt = runCatching {
            credentialManager.getCredential(
                request = primaryRequest,
                context = hostContext
            )
        }

        val credentialResult = primaryAttempt.getOrElse { primaryEx ->
            val msg = primaryEx.message.orEmpty()
            val shouldTryFallback = (
                primaryEx is NoCredentialException ||
                    primaryEx is GetCredentialUnsupportedException ||
                    primaryEx is GetCredentialProviderConfigurationException
                ) &&
                primaryEx !is GetCredentialCancellationException &&
                !isDeveloperConsoleError(msg)

            if (!shouldTryFallback) {
                return mapCredentialException(
                    ex = primaryEx,
                    packageName = packageName,
                    signingSha1 = signingSha1,
                    webClientId = cfg.googleWebClientId
                )
            }

            val fallbackOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(cfg.googleWebClientId)
                .setAutoSelectEnabled(false)
                .setNonce(hashedNonce)
                .build()
            val fallbackRequest = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackOption)
                .build()

            runCatching {
                credentialManager.getCredential(
                    request = fallbackRequest,
                    context = hostContext
                )
            }.getOrElse { fallbackEx ->
                return mapCredentialException(
                    ex = fallbackEx,
                    packageName = packageName,
                    signingSha1 = signingSha1,
                    webClientId = cfg.googleWebClientId
                )
            }
        }

        val credential = credentialResult.credential
        return if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            runCatching {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleSignInCredentialResult.Success(
                    idToken = googleCred.idToken,
                    email = googleCred.id,
                    displayName = googleCred.displayName,
                    rawNonce = rawNonce
                )
            }.getOrElse { parseEx ->
                GoogleSignInCredentialResult.Failed(
                    parseEx.message ?: "Failed to parse Google ID token credential."
                )
            }
        } else {
            GoogleSignInCredentialResult.Failed("Unsupported credential type returned.")
        }
    }

    suspend fun clearCredentialState(context: Context) {
        val hostContext = resolveCredentialContext(context)
        runCatching {
            CredentialManager.create(hostContext).clearCredentialState(ClearCredentialStateRequest())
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
