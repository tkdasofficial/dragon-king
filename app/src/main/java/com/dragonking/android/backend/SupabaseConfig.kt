package com.dragonking.android.backend

import com.dragonking.supabase.config.SupabaseBackendConfig

data class SupabaseRuntimeConfig(
    val url: String = "",
    val anonKey: String = "",
    val googleWebClientId: String = ""
) {
    val isConfigured: Boolean
        get() = url.startsWith("https://") &&
            url.contains(".supabase.") &&
            anonKey.length >= 20 &&
            !anonKey.startsWith("your_")

    val isGoogleSignInConfigured: Boolean
        get() = googleWebClientId.isNotBlank() &&
            googleWebClientId.endsWith(".apps.googleusercontent.com")

    fun authUrl(path: String): String =
        "${url.trimEnd('/')}/auth/v1/${path.trimStart('/')}"

    fun functionUrl(name: String): String =
        "${url.trimEnd('/')}/functions/v1/${name.trimStart('/')}"
}

object SupabaseConfig {
    @Volatile
    private var overrideConfig: SupabaseRuntimeConfig? = null

    fun current(): SupabaseRuntimeConfig {
        overrideConfig?.let { return it }
        return SupabaseRuntimeConfig(
            url = SupabaseBackendConfig.SUPABASE_URL.trim(),
            anonKey = SupabaseBackendConfig.SUPABASE_ANON_KEY.trim(),
            googleWebClientId = SupabaseBackendConfig.GOOGLE_WEB_CLIENT_ID.trim()
        )
    }

    /** Useful for deterministic JVM/Robolectric tests without mutating BuildConfig. */
    fun setOverrideForTests(config: SupabaseRuntimeConfig?) {
        overrideConfig = config
    }
}
