package com.dragonking.android.backup

import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.settings.GameSettings

const val BACKUP_FORMAT_VERSION = 1

enum class BackupStorageStatus {
    NOT_CONFIGURED,
    CONFIGURED,
    PERMISSION_REQUIRED
}

data class BackupPreferencesState(
    val backupSetupCompleted: Boolean = false,
    val backupTreeUri: String = "",
    val backupFolderLabel: String = "",
    val lastBackupEpochMillis: Long = 0L,
    val lastBackupStatus: String = "Not configured",
    val autoSyncEnabled: Boolean = true,
    val storageStatus: BackupStorageStatus = BackupStorageStatus.NOT_CONFIGURED
) {
    val treeDisplayName: String get() = backupFolderLabel
    val lastBackupTimestampMillis: Long get() = lastBackupEpochMillis
}

data class BackupRestorePreview(
    val formatVersion: Int = BACKUP_FORMAT_VERSION,
    val appVersion: String = "",
    val createdAtEpochMillis: Long = 0L,
    val playerId: String,
    val username: String,
    val accountLevel: Int = 1,
    val coins: Int,
    val gems: Int,
    val stagesCleared: Int,
    val unlockedStages: Int,
    val royalePityCount: Int,
    val dragonPassTier: Int,
    val dragonPassXp: Int,
    val hasPremiumPass: Boolean,
    val includesSettings: Boolean = true
) {
    val unlockedStageCount: Int get() = unlockedStages
}

data class BackupRestorePayload(
    val bundle: PersistedPlayerBundle,
    val settings: GameSettings,
    val createdAtEpochMillis: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0"
)

data class PendingFolderBackupDecision(
    val treeUri: String,
    val preview: BackupRestorePreview,
    val payload: BackupRestorePayload
)

data class PendingZipRestore(
    val preview: BackupRestorePreview,
    val payload: BackupRestorePayload
)

sealed interface FolderInspectionResult {
    data object EmptyFolder : FolderInspectionResult
    data class ExistingValidBackup(
        val preview: BackupRestorePreview,
        val payload: BackupRestorePayload
    ) : FolderInspectionResult
    data class InvalidNonEmptyFolder(val reason: String) : FolderInspectionResult
}

sealed interface ZipImportResult {
    data class Success(
        val preview: BackupRestorePreview,
        val payload: BackupRestorePayload
    ) : ZipImportResult
    data class Failure(val reason: String) : ZipImportResult
}

sealed interface BackupOperationResult {
    data class Success(
        val timestampEpochMillis: Long,
        val message: String,
        val folderLabel: String = ""
    ) : BackupOperationResult
    data class Error(val message: String) : BackupOperationResult
}

data class BackupUiState(
    val preferences: BackupPreferencesState = BackupPreferencesState(),
    val busy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val pendingFolderBackupDecision: PendingFolderBackupDecision? = null,
    val pendingZipRestore: PendingZipRestore? = null
) {
    val storageStatus: BackupStorageStatus get() = preferences.storageStatus
    val setupCompleted: Boolean get() = preferences.backupSetupCompleted
    val folderUri: String get() = preferences.backupTreeUri
    val folderLabel: String get() = preferences.backupFolderLabel
    val lastBackupEpochMillis: Long get() = preferences.lastBackupEpochMillis
    val lastBackupStatus: String get() = preferences.lastBackupStatus
    val autoSyncEnabled: Boolean get() = preferences.autoSyncEnabled
    val pendingFolderRestorePreview: BackupRestorePreview? get() = pendingFolderBackupDecision?.preview
    val pendingZipRestorePreview: BackupRestorePreview? get() = pendingZipRestore?.preview
}
