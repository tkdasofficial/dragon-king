package com.dragonking.android.backup

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ZipBackupManager {

    fun defaultBackupZipFilename(nowMillis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return "DragonKing_Backup_${fmt.format(Date(nowMillis))}.zip"
    }

    fun exportToBytes(payload: BackupRestorePayload): ByteArray {
        val baos = ByteArrayOutputStream(8192)
        exportToStream(payload, baos)
        return baos.toByteArray()
    }

    fun exportToStream(payload: BackupRestorePayload, outputStream: OutputStream) {
        val files = LocalBackupJsonCodec.encodeFiles(payload)
        ZipOutputStream(outputStream).use { zos ->
            files.forEach { (relativePath, content) ->
                val entry = ZipEntry(relativePath)
                entry.time = payload.createdAtEpochMillis
                zos.putNextEntry(entry)
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }

    /**
     * Validates every ZIP entry path against ZipSlip traversal, size bounds,
     * backup_version schema, and full JSON deserialization BEFORE touching live state.
     */
    fun inspectAndParseZip(inputStream: InputStream): ZipImportResult {
        return try {
            val extracted = linkedMapOf<String, String>()
            var entryCount = 0
            var totalBytes = 0L

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    entryCount += 1
                    if (entryCount > MAX_ZIP_ENTRIES) {
                        return ZipImportResult.Failure("Backup archive contains too many entries.")
                    }
                    val normalizedName = normalizeAndValidateEntryName(entry.name)
                        ?: return ZipImportResult.Failure("Rejected unsafe path in ZIP archive: ${entry.name}")

                    if (!entry.isDirectory) {
                        if (normalizedName !in BackupPathContract.allKnownZipEntries) {
                            return ZipImportResult.Failure("Unexpected file in backup archive: $normalizedName")
                        }
                        val buffer = ByteArray(4096)
                        val out = ByteArrayOutputStream()
                        var entryBytes = 0L
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryBytes += read
                            totalBytes += read
                            if (entryBytes > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                return ZipImportResult.Failure("Backup archive exceeds safe size limit.")
                            }
                            out.write(buffer, 0, read)
                        }
                        extracted[normalizedName] = out.toString(Charsets.UTF_8.name())
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (extracted.isEmpty()) {
                return ZipImportResult.Failure("Selected ZIP file does not contain Dragon King backup data.")
            }

            val decoded = LocalBackupJsonCodec.decodeAndValidate(extracted)
            decoded.fold(
                onSuccess = { (preview, payload) ->
                    ZipImportResult.Success(preview = preview, payload = payload)
                },
                onFailure = { err ->
                    ZipImportResult.Failure(err.message ?: "Backup archive is corrupted or incompatible.")
                }
            )
        } catch (t: Throwable) {
            ZipImportResult.Failure(t.message ?: "Failed to read backup ZIP archive.")
        }
    }

    internal fun normalizeAndValidateEntryName(rawName: String): String? {
        if (rawName.isBlank()) return null
        if (rawName.contains('\u0000') || rawName.contains('\\')) return null
        if (rawName.startsWith("/") || rawName.contains(":")) return null
        val trimmed = rawName.trimEnd('/')
        if (trimmed.isEmpty()) return null
        val segments = trimmed.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
        val joined = segments.joinToString("/")
        // Support optional top-level "DragonKing/" prefix inside archives if present
        return if (joined.startsWith("${BackupPathContract.ROOT_DIR}/")) {
            joined.removePrefix("${BackupPathContract.ROOT_DIR}/")
        } else {
            joined
        }
    }

    companion object {
        private const val MAX_ZIP_ENTRIES = 64
        private const val MAX_ENTRY_BYTES = 2L * 1024L * 1024L
        private const val MAX_TOTAL_BYTES = 8L * 1024L * 1024L
    }
}
