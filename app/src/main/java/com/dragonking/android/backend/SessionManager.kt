package com.dragonking.android.backend

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

private val Context.authSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dragon_king_auth_session"
)

/**
 * Persistent player authentication session manager (tokens, expiry, provider state, account switch).
 */
class SessionManager(context: Context? = null) {
    private val dataStore: DataStore<Preferences>? = context?.applicationContext?.authSessionDataStore
    private val _session = MutableStateFlow(AuthSessionState())
    val session: StateFlow<AuthSessionState> = _session.asStateFlow()

    val current: AuthSessionState
        get() = _session.value

    suspend fun load(): AuthSessionState {
        val store = dataStore ?: return _session.value
        val prefs = runCatching { store.data.first() }.getOrNull() ?: return _session.value
        val loaded = AuthSessionState(
            accessToken = prefs[KEY_ACCESS_TOKEN].orEmpty(),
            refreshToken = prefs[KEY_REFRESH_TOKEN].orEmpty(),
            userId = prefs[KEY_USER_ID].orEmpty(),
            email = prefs[KEY_EMAIL].orEmpty(),
            maskedEmail = prefs[KEY_MASKED_EMAIL].orEmpty(),
            accountType = prefs[KEY_ACCOUNT_TYPE] ?: "NONE",
            expiresAtEpochSeconds = prefs[KEY_EXPIRES_AT] ?: 0L,
            emailVerified = prefs[KEY_EMAIL_VERIFIED] ?: false,
            linkedProviders = prefs[KEY_LINKED_PROVIDERS] ?: emptySet(),
            lastValidatedEpochSeconds = prefs[KEY_LAST_VALIDATED] ?: 0L,
            createdAtIso = prefs[KEY_CREATED_AT_ISO].orEmpty(),
            lastLoginAtIso = prefs[KEY_LAST_LOGIN_AT_ISO].orEmpty()
        )
        _session.value = loaded
        return loaded
    }

    suspend fun save(state: AuthSessionState) {
        _session.value = state
        val store = dataStore ?: return
        runCatching {
            store.edit { prefs ->
                prefs[KEY_ACCESS_TOKEN] = state.accessToken
                prefs[KEY_REFRESH_TOKEN] = state.refreshToken
                prefs[KEY_USER_ID] = state.userId
                prefs[KEY_EMAIL] = state.email
                prefs[KEY_MASKED_EMAIL] = state.resolveMaskedEmail()
                prefs[KEY_ACCOUNT_TYPE] = state.accountType
                prefs[KEY_EXPIRES_AT] = state.expiresAtEpochSeconds
                prefs[KEY_EMAIL_VERIFIED] = state.emailVerified
                prefs[KEY_LINKED_PROVIDERS] = state.linkedProviders
                prefs[KEY_LAST_VALIDATED] = state.lastValidatedEpochSeconds
                prefs[KEY_CREATED_AT_ISO] = state.createdAtIso
                prefs[KEY_LAST_LOGIN_AT_ISO] = state.lastLoginAtIso
            }
        }
    }

    suspend fun clear() {
        val empty = AuthSessionState()
        _session.value = empty
        val store = dataStore ?: return
        runCatching {
            store.edit { it.clear() }
        }
    }

    companion object {
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        private val KEY_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        private val KEY_USER_ID = stringPreferencesKey("user_id")
        private val KEY_EMAIL = stringPreferencesKey("email")
        private val KEY_MASKED_EMAIL = stringPreferencesKey("masked_email")
        private val KEY_ACCOUNT_TYPE = stringPreferencesKey("account_type")
        private val KEY_EXPIRES_AT = longPreferencesKey("expires_at_sec")
        private val KEY_EMAIL_VERIFIED = booleanPreferencesKey("email_verified")
        private val KEY_LINKED_PROVIDERS = stringSetPreferencesKey("linked_providers")
        private val KEY_LAST_VALIDATED = longPreferencesKey("last_validated_sec")
        private val KEY_CREATED_AT_ISO = stringPreferencesKey("created_at_iso")
        private val KEY_LAST_LOGIN_AT_ISO = stringPreferencesKey("last_login_at_iso")
    }
}
