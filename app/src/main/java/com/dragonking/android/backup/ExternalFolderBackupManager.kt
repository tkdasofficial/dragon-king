package com.dragonking.android.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayOutputStream

interface BackupFolderNode {
    val name: String
    val isDirectory: Boolean
    val relativeChildren: List<BackupFolderNode>
}

/**
 * Storage Access Framework abstraction so production code uses DocumentsContract/ContentResolver
 * and JVM unit tests can test empty-folder, existing-backup, invalid-folder, and rolling-zip logic directly.
 */
interface BackupDocumentStore {
    fun hasPersistedReadWriteGrant(treeUri: String): Boolean
    fun takePersistableGrant(treeUri: String)
    fun getDisplayLabel(treeUri: String): String
    fun listTopLevelEntries(treeUri: String): List<BackupFolderNode>?
    fun readTextFile(treeUri: String, relativePath: String): String?
    fun readBytesFile(treeUri: String, relativePath: String): ByteArray?
    fun writeTextFile(treeUri: String, relativePath: String, content: String): Boolean
    fun writeBytesFile(treeUri: String, relativePath: String, mimeType: String, bytes: ByteArray): Boolean
}

class SafBackupDocumentStore(
    private val context: Context
) : BackupDocumentStore {

    override fun hasPersistedReadWriteGrant(treeUri: String): Boolean {
        if (treeUri.isBlank()) return false
        val target = runCatching { Uri.parse(treeUri) }.getOrNull() ?: return false
        val grants = context.contentResolver.persistedUriPermissions
        val hasGrant = grants.any { it.uri == target && it.isReadPermission && it.isWritePermission }
        if (!hasGrant) return false
        // Probe document existence/readability
        return listRootChildren(target) != null
    }

    override fun takePersistableGrant(treeUri: String) {
        val target = Uri.parse(treeUri)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(target, flags)
    }

    override fun getDisplayLabel(treeUri: String): String {
        val target = runCatching { Uri.parse(treeUri) }.getOrNull() ?: return "Selected Folder"
        val docId = runCatching { DocumentsContract.getTreeDocumentId(target) }.getOrNull().orEmpty()
        val tail = docId.substringAfterLast(':').trim('/').ifBlank { docId }
        return if (tail.endsWith(BackupPathContract.ROOT_DIR, ignoreCase = true)) {
            tail
        } else if (tail.isNotBlank()) {
            "$tail/${BackupPathContract.ROOT_DIR}"
        } else {
            BackupPathContract.ROOT_DIR
        }
    }

    override fun listTopLevelEntries(treeUri: String): List<BackupFolderNode>? {
        val target = runCatching { Uri.parse(treeUri) }.getOrNull() ?: return null
        val children = listRootChildren(target) ?: return null
        return children.map { child ->
            SimpleFolderNode(name = child.name, isDirectory = child.isDirectory)
        }
    }

    override fun readTextFile(treeUri: String, relativePath: String): String? {
        val bytes = readBytesFile(treeUri, relativePath) ?: return null
        return bytes.toString(Charsets.UTF_8)
    }

    override fun readBytesFile(treeUri: String, relativePath: String): ByteArray? {
        val tree = runCatching { Uri.parse(treeUri) }.getOrNull() ?: return null
        val docUri = findFileUri(tree, relativePath) ?: return null
        return runCatching {
            context.contentResolver.openInputStream(docUri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    override fun writeTextFile(treeUri: String, relativePath: String, content: String): Boolean {
        return writeBytesFile(
            treeUri = treeUri,
            relativePath = relativePath,
            mimeType = "application/json",
            bytes = content.toByteArray(Charsets.UTF_8)
        )
    }

    override fun writeBytesFile(
        treeUri: String,
        relativePath: String,
        mimeType: String,
        bytes: ByteArray
    ): Boolean {
        val tree = runCatching { Uri.parse(treeUri) }.getOrNull() ?: return false
        return runCatching {
            val baseDirUri = resolveDragonKingRootDir(tree, createIfMissing = true) ?: return@runCatching false
            val parts = relativePath.trim('/').split('/').filter { it.isNotEmpty() }
            if (parts.isEmpty()) return@runCatching false
            var currentDir = baseDirUri
            for (i in 0 until parts.lastIndex) {
                currentDir = findOrCreateDirectory(tree, currentDir, parts[i]) ?: return@runCatching false
            }
            val fileName = parts.last()
            val fileUri = findChildByName(tree, currentDir, fileName)?.uri
                ?: DocumentsContract.createDocument(context.contentResolver, currentDir, mimeType, fileName)
                ?: return@runCatching false

            context.contentResolver.openOutputStream(fileUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }

    private data class DocChild(
        val docId: String,
        val uri: Uri,
        val name: String,
        val isDirectory: Boolean
    )

    private data class SimpleFolderNode(
        override val name: String,
        override val isDirectory: Boolean,
        override val relativeChildren: List<BackupFolderNode> = emptyList()
    ) : BackupFolderNode

    private fun listRootChildren(tree: Uri): List<DocChild>? {
        return runCatching {
            val rootDocId = DocumentsContract.getTreeDocumentId(tree)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(tree, rootDocId)
            queryChildren(tree, rootUri)
        }.getOrNull()
    }

    private fun resolveDragonKingRootDir(tree: Uri, createIfMissing: Boolean): Uri? {
        val rootDocId = DocumentsContract.getTreeDocumentId(tree)
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(tree, rootDocId)
        val tail = rootDocId.substringAfterLast(':').trim('/').substringAfterLast('/')
        if (tail.equals(BackupPathContract.ROOT_DIR, ignoreCase = true)) {
            return rootUri
        }
        val existing = findChildByName(tree, rootUri, BackupPathContract.ROOT_DIR)
        if (existing != null) {
            return if (existing.isDirectory) existing.uri else null
        }
        return if (createIfMissing) {
            DocumentsContract.createDocument(
                context.contentResolver,
                rootUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                BackupPathContract.ROOT_DIR
            )
        } else {
            null
        }
    }

    private fun findFileUri(tree: Uri, relativePath: String): Uri? {
        val baseDirUri = resolveDragonKingRootDir(tree, createIfMissing = false) ?: return null
        val parts = relativePath.trim('/').split('/').filter { it.isNotEmpty() }
        var current = baseDirUri
        for (i in parts.indices) {
            val child = findChildByName(tree, current, parts[i]) ?: return null
            if (i < parts.lastIndex && !child.isDirectory) return null
            current = child.uri
        }
        return current
    }

    private fun findOrCreateDirectory(tree: Uri, parentUri: Uri, name: String): Uri? {
        val existing = findChildByName(tree, parentUri, name)
        if (existing != null) {
            return if (existing.isDirectory) existing.uri else null
        }
        return DocumentsContract.createDocument(
            context.contentResolver,
            parentUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            name
        )
    }

    private fun findChildByName(tree: Uri, parentUri: Uri, name: String): DocChild? {
        return queryChildren(tree, parentUri).firstOrNull { it.name == name }
    }

    private fun queryChildren(tree: Uri, parentUri: Uri): List<DocChild> {
        val parentDocId = DocumentsContract.getDocumentId(parentUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val result = mutableListOf<DocChild>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) ?: "" else ""
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                if (docId.isNotBlank() && name.isNotBlank()) {
                    result += DocChild(
                        docId = docId,
                        uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId),
                        name = name,
                        isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    )
                }
            }
        }
        return result
    }
}

class ExternalFolderBackupManager(
    private val documentStore: BackupDocumentStore,
    private val zipBackupManager: ZipBackupManager = ZipBackupManager()
) {
    constructor(context: Context) : this(SafBackupDocumentStore(context.applicationContext))

    fun takePersistableGrant(treeUri: String) {
        documentStore.takePersistableGrant(treeUri)
    }

    fun hasValidFolderAccess(treeUri: String): Boolean {
        if (treeUri.isBlank()) return false
        return documentStore.hasPersistedReadWriteGrant(treeUri)
    }

    fun getFolderDisplayLabel(treeUri: String): String {
        return documentStore.getDisplayLabel(treeUri)
    }

    fun inspectFolder(treeUri: String): FolderInspectionResult {
        if (!hasValidFolderAccess(treeUri)) {
            return FolderInspectionResult.InvalidNonEmptyFolder("Folder access permission is missing or revoked.")
        }

        // First try to read valid Dragon King backup files
        val versionText = documentStore.readTextFile(treeUri, BackupPathContract.FILE_BACKUP_VERSION)
        if (versionText != null) {
            val collected = linkedMapOf<String, String>()
            BackupPathContract.requiredJsonFiles.forEach { relPath ->
                documentStore.readTextFile(treeUri, relPath)?.let { collected[relPath] = it }
            }
            val parsed = LocalBackupJsonCodec.decodeAndValidate(collected)
            return parsed.fold(
                onSuccess = { (preview, payload) ->
                    FolderInspectionResult.ExistingValidBackup(preview = preview, payload = payload)
                },
                onFailure = { err ->
                    FolderInspectionResult.InvalidNonEmptyFolder(
                        err.message ?: "Selected folder contains corrupted Dragon King backup data."
                    )
                }
            )
        }

        // Check whether folder is empty (or contains only an empty DragonKing folder)
        val topEntries = documentStore.listTopLevelEntries(treeUri)
            ?: return FolderInspectionResult.InvalidNonEmptyFolder("Unable to read selected folder.")

        if (topEntries.isEmpty()) {
            return FolderInspectionResult.EmptyFolder
        }

        val onlyDragonKingRoot = topEntries.size == 1 &&
            topEntries[0].isDirectory &&
            topEntries[0].name.equals(BackupPathContract.ROOT_DIR, ignoreCase = true)
        if (onlyDragonKingRoot) {
            val dkRootEmpty = BackupPathContract.requiredJsonFiles.all {
                documentStore.readTextFile(treeUri, it) == null
            } && topEntries[0].relativeChildren.isEmpty()
            if (dkRootEmpty) {
                return FolderInspectionResult.EmptyFolder
            }
        }

        return FolderInspectionResult.InvalidNonEmptyFolder(
            "Selected folder is not empty and does not contain a valid Dragon King backup."
        )
    }

    fun initializeAndSyncFolder(
        treeUri: String,
        payload: BackupRestorePayload
    ): BackupOperationResult {
        return syncFolder(treeUri, payload)
    }

    fun syncFolder(
        treeUri: String,
        payload: BackupRestorePayload
    ): BackupOperationResult {
        if (!hasValidFolderAccess(treeUri)) {
            return BackupOperationResult.Error("Backup folder permission expired. Please re-select your folder.")
        }

        val jsonFiles = LocalBackupJsonCodec.encodeFiles(payload)
        for ((relPath, content) in jsonFiles) {
            val ok = documentStore.writeTextFile(treeUri, relPath, content)
            if (!ok) {
                return BackupOperationResult.Error("Failed writing $relPath to backup folder.")
            }
        }

        // Maintain rolling archive: copy previous latest_backup.zip -> previous_backup.zip before writing new snapshot
        val previousLatestBytes = documentStore.readBytesFile(treeUri, BackupPathContract.FILE_LATEST_ZIP)
        if (previousLatestBytes != null && previousLatestBytes.isNotEmpty()) {
            documentStore.writeBytesFile(
                treeUri = treeUri,
                relativePath = BackupPathContract.FILE_PREVIOUS_ZIP,
                mimeType = "application/zip",
                bytes = previousLatestBytes
            )
        }

        val latestZipBytes = zipBackupManager.exportToBytes(payload)
        val zipWritten = documentStore.writeBytesFile(
            treeUri = treeUri,
            relativePath = BackupPathContract.FILE_LATEST_ZIP,
            mimeType = "application/zip",
            bytes = latestZipBytes
        )
        if (!zipWritten) {
            return BackupOperationResult.Error("Saved JSON files, but failed writing archive snapshot.")
        }

        return BackupOperationResult.Success(
            timestampEpochMillis = payload.createdAtEpochMillis,
            message = "Backed up locally",
            folderLabel = documentStore.getDisplayLabel(treeUri)
        )
    }
}
