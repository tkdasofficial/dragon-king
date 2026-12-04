package com.dragonking.android.backup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.backupPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dragon_king_backup_prefs"
)

class BackupPreferencesRepository(
    context: Context? = null
) {
    private val dataStore: DataStore<Preferences>? = context?.applicationContext?.backupPrefsDataStore
    private val memoryState = MutableStateFlow(BackupPreferencesState())

    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("backup_setup_completed")
        val TREE_URI = stringPreferencesKey("backup_tree_uri")
        val FOLDER_LABEL = stringPreferencesKey("backup_folder_label")
        val LAST_BACKUP_MS = longPreferencesKey("last_backup_epoch_ms")
        val LAST_BACKUP_STATUS = stringPreferencesKey("last_backup_status")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync_enabled")
        val STORAGE_STATUS = stringPreferencesKey("backup_storage_status")
    }

    val preferencesFlow: Flow<BackupPreferencesState> =
        dataStore?.data?.map(::decodePreferences) ?: memoryState

    suspend fun loadInitial(): BackupPreferencesState {
        val ds = dataStore ?: return memoryState.value
        return decodePreferences(ds.data.first()).also { memoryState.value = it }
    }

    suspend fun update(transform: (BackupPreferencesState) -> BackupPreferencesState): BackupPreferencesState {
        val current = loadInitial()
        val updated = transform(current)
        memoryState.value = updated
        dataStore?.edit { prefs ->
            prefs[Keys.SETUP_COMPLETED] = updated.backupSetupCompleted
            prefs[Keys.TREE_URI] = updated.backupTreeUri
            prefs[Keys.FOLDER_LABEL] = updated.backupFolderLabel
            prefs[Keys.LAST_BACKUP_MS] = updated.lastBackupEpochMillis
            prefs[Keys.LAST_BACKUP_STATUS] = updated.lastBackupStatus
            prefs[Keys.AUTO_SYNC] = updated.autoSyncEnabled
            prefs[Keys.STORAGE_STATUS] = updated.storageStatus.name
        }
        return updated
    }

    private fun decodePreferences(prefs: Preferences): BackupPreferencesState {
        val treeUri = prefs[Keys.TREE_URI] ?: ""
        val rawStatus = prefs[Keys.STORAGE_STATUS]
        val status = rawStatus?.let { raw ->
            BackupStorageStatus.entries.firstOrNull { it.name == raw }
        } ?: if (treeUri.isNotBlank()) {
            BackupStorageStatus.CONFIGURED
        } else {
            BackupStorageStatus.NOT_CONFIGURED
        }
        return BackupPreferencesState(
            backupSetupCompleted = prefs[Keys.SETUP_COMPLETED] ?: false,
            backupTreeUri = treeUri,
            backupFolderLabel = prefs[Keys.FOLDER_LABEL] ?: "",
            lastBackupEpochMillis = prefs[Keys.LAST_BACKUP_MS] ?: 0L,
            lastBackupStatus = prefs[Keys.LAST_BACKUP_STATUS] ?: "Not configured",
            autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: true,
            storageStatus = status
        )
    }
}
