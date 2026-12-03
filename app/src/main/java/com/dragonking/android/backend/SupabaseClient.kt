package com.dragonking.android.backend

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Pure OkHttp client for Supabase Auth (`/auth/v1`) and Edge Functions (`/functions/v1`).
 * Enforces strict online-only authentication:
 * - Server health reachability (`/auth/v1/health`)
 * - 8-digit HEAVEN Email OTP (`/auth/v1/otp`, `/auth/v1/verify`)
 * - Native Google Sign-In (`/auth/v1/token?grant_type=id_token`)
 * - Online Guest anonymous auth (`/auth/v1/signup`)
 * - Guest -> HEAVEN Email OTP (`/auth/v1/user` + `verify(type="email_change")`) and Guest -> Google upgrade
 * - Token validation & automatic refresh without deleting saved tokens on transient network drops.
 */
class SupabaseClient(
    private val sessionManager: SessionManager,
    private val configProvider: () -> SupabaseRuntimeConfig = { SupabaseConfig.current() },
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val refreshMutex = Mutex()

    suspend fun checkServerReachable(): BackendResult<Unit> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()
        return withContext(ioDispatcher) {
            val req = Request.Builder()
                .url(cfg.authUrl("health"))
                .get()
                .addHeader("apikey", cfg.anonKey)
                .build()
            when (val res = executeCall(req)) {
                is BackendResult.Success -> BackendResult.Success(Unit)
                is BackendResult.Error -> res
            }
        }
    }

    suspend fun sendHeavenEmailOtp(email: String): BackendResult<Unit> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()
        val body = JSONObject().apply {
            put("email", email.trim())
            put("create_user", true)
        }
        return when (val res = rawPost(cfg.authUrl("otp"), cfg.anonKey, null, body)) {
            is BackendResult.Success -> BackendResult.Success(Unit)
            is BackendResult.Error -> mapOtpError(res, defaultMsg = "Unable to send verification code.")
        }
    }

    suspend fun verifyHeavenEmailOtp(
        email: String,
        otpCode: String,
        type: String = "email"
    ): BackendResult<AuthSessionState> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()
        val body = JSONObject().apply {
            put("email", email.trim())
            put("token", otpCode.trim())
            put("type", type)
        }
        return when (val res = rawPost(cfg.authUrl("verify"), cfg.anonKey, null, body)) {
            is BackendResult.Success -> {
                val parsed = parseSessionResponse(res.data, expectedAccountType = "HEAVEN")
                if (parsed.isSignedIn) {
                    sessionManager.save(parsed)
                    BackendResult.Success(parsed)
                } else {
                    BackendResult.Error(
                        code = "INVALID_OTP_SESSION",
                        message = "Verification succeeded but no active session was returned. Please try again.",
                        httpStatus = 400
                    )
                }
            }
            is BackendResult.Error -> mapOtpError(res, defaultMsg = "Invalid or expired verification code.")
        }
    }

    suspend fun sendGuestUpgradeEmailOtp(email: String): BackendResult<Unit> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()
        val tokenRes = ensureValidAccessTokenResult()
        if (tokenRes is BackendResult.Error) return tokenRes
        val accessToken = (tokenRes as BackendResult.Success).data

        val body = JSONObject().apply {
            put("email", email.trim())
        }
        return when (val res = rawPut(cfg.authUrl("user"), cfg.anonKey, accessToken, body)) {
            is BackendResult.Success -> BackendResult.Success(Unit)
            is BackendResult.Error -> {
                val lower = "${res.code} ${res.message}".lowercase()
                if (res.httpStatus == 422 || res.httpStatus == 409 ||
                    lower.contains("email_exists") || lower.contains("already")
                ) {
                    BackendResult.Error(
                        code = "ACCOUNT_ALREADY_EXISTS",
                        message = "This email is already linked to another Dragon King account. Your Guest progress has been preserved.",
                        httpStatus = 409
                    )
                } else {
                    mapOtpError(res, defaultMsg = "Unable to send linking verification code.")
                }
            }
        }
    }

    suspend fun verifyGuestUpgradeEmailOtp(
        email: String,
        otpCode: String
    ): BackendResult<AuthSessionState> {
        val cfg = configProvider()
        if (!cfg.isConfigured) return notConfiguredError()
        val previous = sessionManager.current
        val body = JSONObject().apply {
            put("email", email.trim())
            put("token", otpCode.trim())
            put("type", "email_change")
        }
        return when (val res = rawPost(cfg.authUrl("verify"), cfg.anonKey, null, body)) {
            is BackendResult.Success -> {
                val parsed = parseSessionResponse(res.data, expectedAccountType = "HEAVEN")
                val updated = if (parsed.isSignedIn) {
                    parsed.copy(
                        accountType = "HEAVEN",
                        email = email.trim(),
                        maskedEmail = EmailMasker.mask(email),
                        emailVerified = true,
                        linkedProviders = parsed.linkedProviders + "heaven"
                    )
                } else {
                    previous.copy(
                        email = email.trim(),
                        maskedEmail = EmailMasker.mask(email),
                        accountType = "HEAVEN",
                        emailVerified = true,
                        linkedProviders = previous.linkedProviders + "heaven"
                    )
                }
                sessionManager.save(updated)
                promoteOrRecordLink(provider = "heaven")
                BackendResult.Success(updated)
            }
            is BackendResult.Error -> mapOtpError(res, defaultMsg = "Invalid or expired verification code.")
        }
    }

    suspend fun linkGuestWithGoogleIdToken(
        idToken: String,
        rawNonce: String? = null
    ): BackendResult<AuthSessionState> {
        val body = JSONObject().apply {
            put("action", "LINK_GUEST_GOOGLE")
            put("id_token", idToken)
            if (!rawNonce.isNullOrBlank()) {
                put("nonce", rawNonce)
            }
        }
        return when (val res = invokeFunction("account-management", body)) {
            is BackendResult.Success -> {
                // Force refresh JWT so claims reflect non-anonymous Google identity
                val refreshed = when (val rf = refreshSessionTokenResult(force = true)) {
                    is BackendResult.Success -> rf.data
                    is BackendResult.Error -> sessionManager.current
                }
                val meta = BackendJsonParsers.parseAuthMeta(res.data)
                val updated = refreshed.copy(
                    accountType = "GOOGLE",
                    maskedEmail = meta.maskedEmail.ifBlank { refreshed.resolveMaskedEmail() },
                    emailVerified = true,
                    linkedProviders = refreshed.linkedProviders + "google",
                    createdAtIso = meta.createdAtIso.ifBlank { refreshed.createdAtIso },
                    lastLoginAtIso = meta.lastSignInAtIso.ifBlank { refreshed.lastLoginAtIso }
                )
                sessionManager.save(updated)
                BackendResult.Success(updated)
            }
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

    suspend fun signInAnonymouslyAsGuest(): BackendResult<AuthSessionState> {
        return executeAuthPost("signup", JSONObject(), expectedAccountType = "GUEST")
    }

    suspend fun checkUsernameAvailable(username: String): BackendResult<Pair<Boolean, String?>> {
        val body = JSONObject().apply {
            put("action", "CHECK_USERNAME")
            put("username", username.trim())
        }
        return when (val res = invokeFunction("account-management", body)) {
            is BackendResult.Success -> {
                val available = res.data.optBoolean("available", false)
                val message = res.data.optString("message").takeIf { it.isNotBlank() }
                BackendResult.Success(available to message)
            }
            is BackendResult.Error -> res
        }
    }

    suspend fun claimUsername(
        username: String,
        provider: String? = null
    ): BackendResult<JSONObject> {
        val body = JSONObject().apply {
            put("action", "CLAIM_USERNAME")
            put("username", username.trim())
            if (!provider.isNullOrBlank()) {
                put("provider", provider)
            }
        }
        return invokeFunction("account-management", body)
    }

    suspend fun promoteOrRecordLink(
        provider: String,
        username: String? = null
    ): BackendResult<JSONObject> {
        val body = JSONObject().apply {
            put("action", "PROMOTE_GUEST")
            put("provider", provider)
            if (!username.isNullOrBlank()) {
                put("username", username.trim())
            }
        }
        return invokeFunction("account-management", body)
    }

    suspend fun fetchAccountStatus(): BackendResult<JSONObject> {
        return invokeFunction("account-management", method = "GET")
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
        if (!cfg.isConfigured) return notConfiguredError()

        if (current.isTokenExpired()) {
            return when (val rf = refreshSessionTokenResult(force = true)) {
                is BackendResult.Success -> BackendResult.Success(rf.data)
                is BackendResult.Error -> {
                    if (!rf.isNetworkError && rf.httpStatus in listOf(400, 401, 403)) {
                        sessionManager.clear()
                        BackendResult.Error(
                            code = "SESSION_EXPIRED",
                            message = "Your session has expired. Please sign in again.",
                            httpStatus = rf.httpStatus
                        )
                    } else {
                        rf
                    }
                }
            }
        }

        return withContext(ioDispatcher) {
            val req = Request.Builder()
                .url(cfg.authUrl("user"))
                .get()
                .addHeader("apikey", cfg.anonKey)
                .addHeader("Authorization", "Bearer ${current.accessToken}")
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
                        val emailConfirmed = !obj.isNull("email_confirmed_at") &&
                            obj.optString("email_confirmed_at").isNotBlank()
                        val rawEmail = obj.optString("email").takeIf { it.isNotBlank() && it != "null" } ?: current.email
                        val createdAt = obj.optString("created_at").takeIf { it.isNotBlank() && it != "null" } ?: current.createdAtIso
                        val lastSignIn = obj.optString("last_sign_in_at").takeIf { it.isNotBlank() && it != "null" } ?: current.lastLoginAtIso
                        val isAnon = obj.optBoolean("is_anonymous", current.accountType == "GUEST")
                        val resolvedProviders = extractProviders(obj, current.accountType)
                        val resolvedType = when {
                            resolvedProviders.contains("google") -> "GOOGLE"
                            resolvedProviders.contains("heaven") ||
                                resolvedProviders.contains("email") ||
                                (rawEmail.isNotBlank() && emailConfirmed) -> "HEAVEN"
                            isAnon -> "GUEST"
                            else -> current.accountType
                        }
                        val updated = current.copy(
                            email = rawEmail,
                            maskedEmail = EmailMasker.mask(rawEmail).ifBlank { current.maskedEmail },
                            accountType = resolvedType,
                            emailVerified = emailConfirmed,
                            linkedProviders = resolvedProviders.ifEmpty { current.linkedProviders },
                            lastValidatedEpochSeconds = System.currentTimeMillis() / 1000L,
                            createdAtIso = createdAt,
                            lastLoginAtIso = lastSignIn
                        )
                        sessionManager.save(updated)
                        BackendResult.Success(updated)
                    } else if (resp.code == 401 || resp.code == 403) {
                        when (val rf = refreshSessionTokenResult(force = true)) {
                            is BackendResult.Success -> BackendResult.Success(rf.data)
                            is BackendResult.Error -> {
                                if (!rf.isNetworkError && rf.httpStatus in listOf(400, 401, 403)) {
                                    sessionManager.clear()
                                    BackendResult.Error(
                                        code = "SESSION_EXPIRED",
                                        message = "Your session has expired or was revoked. Please sign in again.",
                                        httpStatus = resp.code
                                    )
                                } else {
                                    rf
                                }
                            }
                        }
                    } else {
                        BackendResult.Error(
                            code = "HTTP_${resp.code}",
                            message = "Unable to verify session with Dragon King servers (${resp.code}).",
                            httpStatus = resp.code
                        )
                    }
                }
            } catch (io: IOException) {
                // Keep saved tokens on transient network unavailability, but strictly block bypass
                BackendResult.Error(
                    code = "NETWORK_UNAVAILABLE",
                    message = io.message ?: "Unable to connect to Dragon King servers.",
                    isNetworkError = true
                )
            } catch (t: Throwable) {
                BackendResult.Error(
                    code = "CLIENT_ERROR",
                    message = t.message ?: "Unable to verify session."
                )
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
            when (val tokenRes = ensureValidAccessTokenResult()) {
                is BackendResult.Success -> accessToken = tokenRes.data
                is BackendResult.Error -> return tokenRes
            }
        }

        val url = buildUrl(cfg.functionUrl(functionName), queryParams)
        val firstAttempt = executeFunctionRequest(url, method, cfg.anonKey, accessToken, body, idempotencyKey)
        if (firstAttempt is BackendResult.Error && firstAttempt.httpStatus == 401 && requireAuth) {
            when (val refreshed = refreshSessionTokenResult(force = true)) {
                is BackendResult.Success -> {
                    return executeFunctionRequest(url, method, cfg.anonKey, refreshed.data.accessToken, body, idempotencyKey)
                }
                is BackendResult.Error -> {
                    if (!refreshed.isNetworkError && refreshed.httpStatus in listOf(400, 401, 403)) {
                        sessionManager.clear()
                        return BackendResult.Error(
                            code = "SESSION_EXPIRED",
                            message = "Your session has expired. Please sign in again.",
                            httpStatus = 401
                        )
                    }
                    return refreshed
                }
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
                    BackendResult.Error("AUTH_FAILED", "Unexpected authentication response", 500)
                }
            }
            is BackendResult.Error -> res
        }
    }

    private suspend fun ensureValidAccessTokenResult(): BackendResult<String> {
        val current = sessionManager.current
        if (!current.isSignedIn) {
            return BackendResult.Error("UNAUTHORIZED", "Authentication required", 401)
        }
        if (!current.isTokenExpired()) {
            return BackendResult.Success(current.accessToken)
        }
        return when (val rf = refreshSessionTokenResult(force = true)) {
            is BackendResult.Success -> BackendResult.Success(rf.data.accessToken)
            is BackendResult.Error -> rf
        }
    }

    private suspend fun refreshSessionTokenResult(force: Boolean = false): BackendResult<AuthSessionState> = refreshMutex.withLock {
        val current = sessionManager.current
        if (!current.isSignedIn || current.refreshToken.isBlank()) {
            return@withLock BackendResult.Error("SESSION_EXPIRED", "No refresh token available", 401)
        }
        if (!force && !current.isTokenExpired()) return@withLock BackendResult.Success(current)
        val cfg = configProvider()
        if (!cfg.isConfigured) return@withLock notConfiguredError()

        val body = JSONObject().put("refresh_token", current.refreshToken)
        return@withLock when (val res = rawPost(cfg.authUrl("token?grant_type=refresh_token"), cfg.anonKey, null, body)) {
            is BackendResult.Success -> {
                val refreshed = parseSessionResponse(res.data, current.accountType)
                if (refreshed.isSignedIn) {
                    sessionManager.save(refreshed)
                    BackendResult.Success(refreshed)
                } else {
                    BackendResult.Error("SESSION_EXPIRED", "Unable to refresh session", 401)
                }
            }
            is BackendResult.Error -> res
        }
    }

    private fun parseSessionResponse(obj: JSONObject, expectedAccountType: String): AuthSessionState {
        val access = obj.optString("access_token")
        val refresh = obj.optString("refresh_token")
        val expiresIn = obj.optLong("expires_in", 3600L)
        val expiresAt = obj.optLong("expires_at", (System.currentTimeMillis() / 1000L) + expiresIn)
        val userObj = obj.optJSONObject("user")
        val uid = userObj?.optString("id").orEmpty()
        val email = userObj?.optString("email")?.takeIf { it != "null" }.orEmpty()
        val emailVerified = userObj != null && !userObj.isNull("email_confirmed_at") &&
            userObj.optString("email_confirmed_at").isNotBlank()
        val isAnon = userObj?.optBoolean("is_anonymous", false) ?: false
        val providers = extractProviders(userObj, expectedAccountType)
        val appMetaProvider = userObj?.optJSONObject("app_metadata")?.optString("provider").orEmpty()
        val resolvedType = when {
            appMetaProvider.equals("google", ignoreCase = true) || providers.contains("google") -> "GOOGLE"
            providers.contains("heaven") || (email.isNotBlank() && emailVerified) -> "HEAVEN"
            isAnon -> "GUEST"
            expectedAccountType != "NONE" -> expectedAccountType
            else -> "HEAVEN"
        }
        val createdAt = userObj?.optString("created_at")?.takeIf { it != "null" }.orEmpty()
        val lastSignIn = userObj?.optString("last_sign_in_at")?.takeIf { it != "null" }.orEmpty()
        return AuthSessionState(
            accessToken = access,
            refreshToken = refresh,
            userId = uid,
            email = email,
            maskedEmail = EmailMasker.mask(email),
            accountType = resolvedType,
            expiresAtEpochSeconds = expiresAt,
            emailVerified = emailVerified,
            linkedProviders = providers.ifEmpty {
                setOf(
                    when (resolvedType) {
                        "GOOGLE" -> "google"
                        "GUEST" -> "guest"
                        else -> "heaven"
                    }
                )
            },
            lastValidatedEpochSeconds = System.currentTimeMillis() / 1000L,
            createdAtIso = createdAt,
            lastLoginAtIso = lastSignIn
        )
    }

    private fun extractProviders(userObj: JSONObject?, fallbackAccountType: String): Set<String> {
        if (userObj == null) return emptySet()
        val set = linkedSetOf<String>()
        val appMeta = userObj.optJSONObject("app_metadata")
        val primary = appMeta?.optString("provider").orEmpty().lowercase()
        if (primary == "google") set += "google"
        else if (primary == "email") set += "heaven"
        val arr: JSONArray? = appMeta?.optJSONArray("providers")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                when (arr.optString(i).lowercase()) {
                    "google" -> set += "google"
                    "email" -> set += "heaven"
                }
            }
        }
        val identities: JSONArray? = userObj.optJSONArray("identities")
        if (identities != null) {
            for (i in 0 until identities.length()) {
                when (identities.optJSONObject(i)?.optString("provider").orEmpty().lowercase()) {
                    "google" -> set += "google"
                    "email" -> set += "heaven"
                }
            }
        }
        val rawEmail = userObj.optString("email").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val emailConfirmed = !userObj.isNull("email_confirmed_at") &&
            userObj.optString("email_confirmed_at").isNotBlank()
        if (set.isEmpty() && rawEmail.isNotBlank() && emailConfirmed) {
            set += "heaven"
        }
        val isAnon = userObj.optBoolean("is_anonymous", false)
        if (set.isEmpty() && isAnon) {
            set += "guest"
            return set
        }
        if (set.isEmpty()) {
            when (fallbackAccountType.uppercase()) {
                "GOOGLE" -> set += "google"
                "HEAVEN" -> set += "heaven"
                "GUEST" -> set += "guest"
            }
        }
        return set
    }

    private fun mapOtpError(err: BackendResult.Error, defaultMsg: String): BackendResult.Error {
        if (err.isNetworkError) return err
        val combined = "${err.code} ${err.message}".lowercase()
        return when {
            err.httpStatus == 429 || combined.contains("rate_limit") || combined.contains("over_email_send_rate_limit") ->
                BackendResult.Error(
                    code = "RATE_LIMITED",
                    message = "Too many verification attempts. Please wait a minute before requesting another code.",
                    httpStatus = 429
                )
            combined.contains("otp_expired") || combined.contains("token has expired") ->
                BackendResult.Error(
                    code = "OTP_EXPIRED",
                    message = "Your 8-digit verification code has expired. Tap Resend Code to get a fresh one.",
                    httpStatus = err.httpStatus
                )
            combined.contains("invalid") || err.httpStatus == 400 || err.httpStatus == 401 || err.httpStatus == 403 ->
                BackendResult.Error(
                    code = "INVALID_OTP",
                    message = "Invalid or expired 8-digit verification code. Please double-check and try again.",
                    httpStatus = err.httpStatus
                )
            else -> BackendResult.Error(err.code, err.message.ifBlank { defaultMsg }, err.httpStatus)
        }
    }

    private suspend fun executeFunctionRequest(
        url: String,
        method: String,
        anonKey: String,
        bearerToken: String?,
        body: JSONObject,
        idempotencyKey: String?
    ): BackendResult<JSONObject> = withContext(ioDispatcher) {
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
    ): BackendResult<JSONObject> = withContext(ioDispatcher) {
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
    ): BackendResult<JSONObject> = withContext(ioDispatcher) {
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
                    val errStr = if (errObj == null && !json.isNull("error")) {
                        json.optString("error").takeIf { it.isNotBlank() && it != "null" }
                    } else null
                    val code = errObj?.optString("code")?.takeIf { it.isNotBlank() }
                        ?: errStr
                        ?: json.optString("error_code").takeIf { it.isNotBlank() }
                        ?: "HTTP_${response.code}"
                    val msg = errObj?.optString("message")?.takeIf { it.isNotBlank() }
                        ?: json.optString("message").takeIf { it.isNotBlank() }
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
        message = "Cloud backend URL/key not configured."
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
