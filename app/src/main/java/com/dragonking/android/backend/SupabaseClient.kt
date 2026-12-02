package com.dragonking.android.backend

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Pure OkHttp client for Supabase Auth (`/auth/v1`) and Edge Functions (`/functions/v1`).
 * Automatically attaches `apikey`, `Authorization: Bearer`, refreshes expired JWTs,
 * and maps all network/HTTP errors into structured [BackendResult].
 */
class SupabaseClient(
    private val sessionManager: SessionManager,
    private val configProvider: () -> SupabaseRuntimeConfig = { SupabaseConfig.current() },
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {
    private val refreshMutex = Mutex()

    suspend fun signUpHeavenEmail(
        email: String,
        password: String,
        username: String,
        age: Int?
    ): BackendResult<AuthSessionState> {
        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("data", JSONObject().apply {
                put("username", username.trim())
                if (age != null) put("age", age)
                put("account_type", "heaven")
            })
        }
        return executeAuthPost("signup", body, expectedAccountType = "HEAVEN")
    }

    suspend fun signInHeavenEmail(
        email: String,
        password: String
    ): BackendResult<AuthSessionState> {
        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
        }
        return executeAuthPost("token?grant_type=password", body, expectedAccountType = "HEAVEN")
    }

    suspend fun sendPasswordReset(email: String): BackendResult<Unit> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()
        val body = JSONObject().put("email", email.trim())
        return when (val res = rawPost(cfg.authUrl("recover"), cfg.anonKey, null, body)) {
            is BackendResult.Success -> BackendResult.Success(Unit)
            is BackendResult.Error -> res
        }
    }

    suspend fun resendVerificationEmail(email: String): BackendResult<Unit> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()
        val body = JSONObject().apply {
            put("type", "signup")
            put("email", email.trim())
        }
        return when (val res = rawPost(cfg.authUrl("resend"), cfg.anonKey, null, body)) {
            is BackendResult.Success -> BackendResult.Success(Unit)
            is BackendResult.Error -> res
        }
    }

    suspend fun signInWithGoogleIdToken(
        idToken: String,
        rawNonce: String? = null
    ): BackendResult<AuthSessionState> {
        val body = JSONObject().apply {
            put("provider", "google")
            put("id_token", idToken)
            if (!rawNonce.isNullOrBlank()) {
                put("nonce", rawNonce)
            }
        }
        return executeAuthPost("token?grant_type=id_token", body, expectedAccountType = "GOOGLE")
    }

    suspend fun signInAnonymouslyAsGuest(username: String, age: Int?): BackendResult<AuthSessionState> {
        val body = JSONObject().apply {
            put("data", JSONObject().apply {
                put("username", username.trim())
                if (age != null) put("age", age)
                put("account_type", "guest")
            })
        }
        return executeAuthPost("signup", body, expectedAccountType = "GUEST")
    }

    suspend fun linkGuestToHeavenEmail(email: String, password: String): BackendResult<AuthSessionState> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()
        val accessToken = ensureValidAccessToken()
            ?: return BackendResult.Error("UNAUTHORIZED", "Sign in first to link account", 401)

        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
        }
        return when (val res = rawPut(cfg.authUrl("user"), cfg.anonKey, accessToken, body)) {
            is BackendResult.Success -> {
                val updated = sessionManager.current.copy(
                    email = email.trim(),
                    accountType = "HEAVEN",
                    linkedProviders = sessionManager.current.linkedProviders + "heaven"
                )
                sessionManager.save(updated)
                BackendResult.Success(updated)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun signOut(): BackendResult<Unit> {
        val cfg = configProvider()
        val token = sessionManager.current.accessToken
        if (cfg.isConfigured && token.isNotBlank()) {
            runCatching {
                rawPost(cfg.authUrl("logout"), cfg.anonKey, token, JSONObject())
            }
        }
        sessionManager.clear()
        return BackendResult.Success(Unit)
    }

    suspend fun validateOrRefreshSession(): BackendResult<AuthSessionState> {
        val current = sessionManager.current
        if (!current.isSignedIn) {
            return BackendResult.Error("NO_SESSION", "Not signed in", 401)
        }
        val cfg = configProvider()
        if (!cfg.isConfigured) return BackendResult.Success(current)

        if (current.isTokenExpired()) {
            val refreshed = refreshSessionTokenLocked()
            return if (refreshed != null) BackendResult.Success(refreshed)
            else BackendResult.Error("SESSION_EXPIRED", "Session expired. Please sign in again.", 401)
        }

        return withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(cfg.authUrl("user"))
                .get()
                .addHeader("apikey", cfg.anonKey)
                .addHeader("Authorization", "Bearer ${current.accessToken}")
                .build()
            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val obj = JSONObject(resp.body?.string().orEmpty())
                        val emailConfirmed = !obj.isNull("email_confirmed_at") &&
                            obj.optString("email_confirmed_at").isNotBlank()
                        val updated = current.copy(
                            emailVerified = emailConfirmed,
                            lastValidatedEpochSeconds = System.currentTimeMillis() / 1000L
                        )
                        sessionManager.save(updated)
                        BackendResult.Success(updated)
                    } else if (resp.code == 401) {
                        val refreshed = refreshSessionTokenLocked()
                        if (refreshed != null) BackendResult.Success(refreshed)
                        else BackendResult.Error("SESSION_EXPIRED", "Session expired", 401)
                    } else {
                        BackendResult.Success(current)
                    }
                }
            }.getOrElse {
                // Keep offline session valid when network is unavailable
                BackendResult.Success(current)
            }
        }
    }

    suspend fun invokeFunction(
        functionName: String,
        body: JSONObject = JSONObject(),
        method: String = "POST",
        queryParams: Map<String, String> = emptyMap(),
        idempotencyKey: String? = null,
        requireAuth: Boolean = true
    ): BackendResult<JSONObject> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()

        var accessToken: String? = null
        if (requireAuth) {
            accessToken = ensureValidAccessToken()
                ?: return BackendResult.Error("UNAUTHORIZED", "Authentication required", 401)
        }

        val url = buildUrl(cfg.functionUrl(functionName), queryParams)
        val firstAttempt = executeFunctionRequest(url, method, cfg.anonKey, accessToken, body, idempotencyKey)
        if (firstAttempt is BackendResult.Error && firstAttempt.httpStatus == 401 && requireAuth) {
            val refreshed = refreshSessionTokenLocked()
            if (refreshed != null) {
                return executeFunctionRequest(url, method, cfg.anonKey, refreshed.accessToken, body, idempotencyKey)
            }
        }
        return firstAttempt
    }

    private suspend fun executeAuthPost(
        path: String,
        body: JSONObject,
        expectedAccountType: String
    ): BackendResult<AuthSessionState> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()

        return when (val res = rawPost(cfg.authUrl(path), cfg.anonKey, null, body)) {
            is BackendResult.Success -> {
                val parsed = parseSessionResponse(res.data, expectedAccountType)
                if (parsed.isSignedIn) {
                    sessionManager.save(parsed)
                    BackendResult.Success(parsed)
                } else {
                    // Email sign-up waiting on email confirmation returns user object without session
                    val userObj = res.data.optJSONObject("user") ?: res.data
                    val uid = userObj.optString("id")
                    if (uid.isNotBlank()) {
                        BackendResult.Error(
                            code = "EMAIL_CONFIRMATION_REQUIRED",
                            message = "Verification email sent. Confirm your email address, then sign in.",
                            httpStatus = 200
                        )
                    } else {
                        BackendResult.Error("AUTH_FAILED", "Unexpected authentication response", 500)
                    }
                }
            }
            is BackendResult.Error -> res
        }
    }

    private suspend fun ensureValidAccessToken(): String? {
        val current = sessionManager.current
        if (!current.isSignedIn) return null
        if (!current.isTokenExpired()) return current.accessToken
        return refreshSessionTokenLocked()?.accessToken
    }

    private suspend fun refreshSessionTokenLocked(): AuthSessionState? = refreshMutex.withLock {
        val current = sessionManager.current
        if (!current.isSignedIn || current.refreshToken.isBlank()) return@withLock null
        if (!current.isTokenExpired()) return@withLock current
        val cfg = configProvider()
        if (!cfg.isConfigured) return@withLock null

        val body = JSONObject().put("refresh_token", current.refreshToken)
        return@withLock when (val res = rawPost(cfg.authUrl("token?grant_type=refresh_token"), cfg.anonKey, null, body)) {
            is BackendResult.Success -> {
                val refreshed = parseSessionResponse(res.data, current.accountType)
                if (refreshed.isSignedIn) {
                    sessionManager.save(refreshed)
                    refreshed
                } else null
            }
            is BackendResult.Error -> null
        }
    }

    private fun parseSessionResponse(obj: JSONObject, fallbackAccountType: String): AuthSessionState {
        val access = obj.optString("access_token")
        val refresh = obj.optString("refresh_token")
        val expiresIn = obj.optLong("expires_in", 3600L)
        val expiresAt = obj.optLong("expires_at", (System.currentTimeMillis() / 1000L) + expiresIn)
        val userObj = obj.optJSONObject("user")
        val uid = userObj?.optString("id").orEmpty()
        val email = userObj?.optString("email").orEmpty()
        val emailVerified = userObj != null && !userObj.isNull("email_confirmed_at") &&
            userObj.optString("email_confirmed_at").isNotBlank()
        val isAnon = userObj?.optBoolean("is_anonymous", false) ?: false
        val appMetaProvider = userObj?.optJSONObject("app_metadata")?.optString("provider").orEmpty()
        val resolvedType = when {
            isAnon -> "GUEST"
            appMetaProvider.equals("google", ignoreCase = true) -> "GOOGLE"
            fallbackAccountType != "NONE" -> fallbackAccountType
            else -> "HEAVEN"
        }
        return AuthSessionState(
            accessToken = access,
            refreshToken = refresh,
            userId = uid,
            email = email,
            accountType = resolvedType,
            expiresAtEpochSeconds = expiresAt,
            emailVerified = emailVerified,
            linkedProviders = buildSet {
                if (resolvedType == "GOOGLE") add("google")
                if (resolvedType == "HEAVEN") add("heaven")
                if (resolvedType == "GUEST") add("guest")
            },
            lastValidatedEpochSeconds = System.currentTimeMillis() / 1000L
        )
    }

    private suspend fun executeFunctionRequest(
        url: String,
        method: String,
        anonKey: String,
        bearerToken: String?,
        body: JSONObject,
        idempotencyKey: String?
    ): BackendResult<JSONObject> = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .addHeader("apikey", anonKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("x-app-version", com.dragonking.android.BuildConfig.VERSION_NAME)

        if (!bearerToken.isNullOrBlank()) {
            builder.addHeader("Authorization", "Bearer $bearerToken")
        }
        if (!idempotencyKey.isNullOrBlank()) {
            builder.addHeader("x-idempotency-key", idempotencyKey)
        }

        if (method.equals("GET", ignoreCase = true)) {
            builder.get()
        } else {
            val reqBody = body.toString().toRequestBody(JSON_MEDIA_TYPE)
            if (method.equals("PATCH", ignoreCase = true)) builder.patch(reqBody) else builder.post(reqBody)
        }

        executeCall(builder.build())
    }

    private suspend fun rawPost(
        url: String,
        anonKey: String,
        bearerToken: String?,
        body: JSONObject
    ): BackendResult<JSONObject> = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .addHeader("apikey", anonKey)
            .addHeader("Content-Type", "application/json")
        if (!bearerToken.isNullOrBlank()) {
            builder.addHeader("Authorization", "Bearer $bearerToken")
        }
        executeCall(builder.build())
    }

    private suspend fun rawPut(
        url: String,
        anonKey: String,
        bearerToken: String,
        body: JSONObject
    ): BackendResult<JSONObject> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .put(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $bearerToken")
            .addHeader("Content-Type", "application/json")
            .build()
        executeCall(req)
    }

    private fun executeCall(request: Request): BackendResult<JSONObject> {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching {
                    if (raw.isBlank()) JSONObject() else JSONObject(raw)
                }.getOrElse { JSONObject().put("raw", raw) }

                if (response.isSuccessful) {
                    BackendResult.Success(json)
                } else {
                    val errObj = json.optJSONObject("error")
                    val code = errObj?.optString("code")?.takeIf { it.isNotBlank() }
                        ?: json.optString("error_code").takeIf { it.isNotBlank() }
                        ?: "HTTP_${response.code}"
                    val msg = errObj?.optString("message")?.takeIf { it.isNotBlank() }
                        ?: json.optString("msg").takeIf { it.isNotBlank() }
                        ?: json.optString("error_description").takeIf { it.isNotBlank() }
                        ?: "Request failed (${response.code})"
                    BackendResult.Error(code = code, message = msg, httpStatus = response.code)
                }
            }
        } catch (io: IOException) {
            BackendResult.Error(
                code = "NETWORK_UNAVAILABLE",
                message = io.message ?: "Network connection unavailable",
                isNetworkError = true
            )
        } catch (t: Throwable) {
            BackendResult.Error(
                code = "CLIENT_ERROR",
                message = t.message ?: "Unexpected client error"
            )
        }
    }

    private fun buildUrl(base: String, queryParams: Map<String, String>): String {
        if (queryParams.isEmpty()) return base
        val encoded = queryParams.entries.joinToString("&") { (k, v) ->
            "${java.net.URLEncoder.encode(k, "UTF-8")}=${java.net.URLEncoder.encode(v, "UTF-8")}"
        }
        return "$base?$encoded"
    }

    private fun <T> notConfiguredError(): BackendResult<T> = BackendResult.Error(
        code = "SUPABASE_NOT_CONFIGURED",
        message = "Cloud backend URL/key not yet configured in environment."
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
