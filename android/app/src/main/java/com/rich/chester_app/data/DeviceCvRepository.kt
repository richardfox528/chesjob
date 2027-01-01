package com.rich.chester_app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.security.MessageDigest
import java.text.Normalizer
import java.time.Instant

class DuplicateCvException(message: String) : IllegalArgumentException(message)

class PreparedCvPdf internal constructor(
    val checksum: String,
    internal val content: ByteArray,
)

/**
 * Keeps CV PDFs on the Android device under one folder per role. The backend
 * stores only CV metadata; PDF bytes are read from this repository and sent
 * transiently when the user confirms an email.
 */
class DeviceCvRepository(context: Context) {
    private val appContext = context.applicationContext
    private val rootDir = File(appContext.filesDir, CV_DIRECTORY).apply { mkdirs() }
    private val indexFile = File(rootDir, INDEX_FILE)
    private val indexMutex = Mutex()

    suspend fun list(): List<CvMetadata> = withContext(Dispatchers.IO) {
        indexMutex.withLock { reconcileLocked() }
    }

    suspend fun get(cvId: String): CvMetadata? = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            reconcileLocked().firstOrNull { it.cvId == cvId }
        }
    }

    suspend fun prepare(uri: Uri): PreparedCvPdf = withContext(Dispatchers.IO) {
        val mimeType = try {
            appContext.contentResolver.getType(uri)?.lowercase()
        } catch (_: Exception) {
            null
        }
        if (
            (mimeType != null) &&
            (mimeType !in setOf(
                "application/pdf",
                "application/x-pdf",
                "application/octet-stream",
            ))
        ) {
            throw IllegalArgumentException("The selected file is not a valid PDF.")
        }
        val content = readLimitedBytes(uri)
        PdfSecurityValidator.validate(content)
        PreparedCvPdf(checksum = sha256Hex(content), content = content)
    }

    suspend fun findDuplicate(
        sha256: String? = null,
        language: String? = null,
        role: String? = null,
    ): CvMetadata? = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            findDuplicateIn(reconcileLocked(), sha256, language, role)
        }
    }

    suspend fun importPrepared(
        prepared: PreparedCvPdf,
        uri: Uri,
        role: String,
        language: String,
        tags: List<String>,
        summary: String,
    ): CvMetadata = withContext(Dispatchers.IO) {
        val normalizedRole = role.trim().lowercase()
        if (normalizedRole.isBlank()) {
            throw IllegalArgumentException("A role is required.")
        }
        val normalizedLanguage = if (language == "en") "en" else "es"
        val checksum = prepared.checksum
        val roleSlug = slugifyRole(normalizedRole)
        val cvId = "cv-$roleSlug-$normalizedLanguage-${checksum.take(8)}".take(80)
        val baseFilename = "CV_${roleSlug}_$normalizedLanguage.pdf"
        val originalFilename = originalDisplayName(uri) ?: baseFilename
        indexMutex.withLock {
            val existingRecords = reconcileLocked()
            findDuplicateIn(
                existingRecords,
                checksum,
                normalizedLanguage,
                normalizedRole,
            )?.let { duplicate ->
                throw DuplicateCvException(
                    if (duplicate.sha256.equals(checksum, ignoreCase = true)) {
                        "This CV file is already saved. Delete the existing CV before uploading it again."
                    } else {
                        "A CV in that language already exists for this role. " +
                            "Only one Spanish and one English CV per role are allowed."
                    },
                )
            }
            val target = fileFor(cvId, normalizedRole)
            val targetDir = target.parentFile ?: rootDir
            targetDir.mkdirs()
            val temporary = File(targetDir, "$cvId.tmp")
            temporary.writeBytes(prepared.content)
            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }
            val legacy = legacyFileFor(cvId)
            if (legacy != target && legacy.isFile) {
                legacy.delete()
            }
            val filename = uniqueFilename(baseFilename, cvId, existingRecords)
            val now = Instant.now().toString()
            val record = CvMetadata(
                cvId = cvId,
                role = normalizedRole,
                language = normalizedLanguage,
                filename = filename,
                originalFilename = originalFilename,
                devicePath = target.absolutePath,
                sha256 = checksum,
                tags = cleanTags(tags),
                summary = summary.trim().take(500),
                createdAt = now,
                updatedAt = now,
                metadataSynced = false,
                availableOnDevice = true,
            )
            writeIndex(existingRecords + record)
            record
        }
    }

    private fun findDuplicateIn(
        records: List<CvMetadata>,
        sha256: String?,
        language: String?,
        role: String?,
    ): CvMetadata? {
        val checksum = sha256?.trim()?.lowercase().orEmpty()
        val normalizedLanguage = language?.trim()?.lowercase().orEmpty()
        val normalizedRole = role?.trim()?.lowercase().orEmpty()
        if (checksum.isEmpty() &&
            (normalizedLanguage.isEmpty() || normalizedRole.isEmpty())
        ) {
            return null
        }
        return records.firstOrNull { record ->
            (checksum.isNotEmpty() &&
                record.sha256.trim().equals(checksum, ignoreCase = true)) ||
                (normalizedLanguage.isNotEmpty() &&
                    normalizedRole.isNotEmpty() &&
                    record.role.trim().equals(normalizedRole, ignoreCase = true) &&
                    record.language.trim().equals(normalizedLanguage, ignoreCase = true))
        }
    }

    suspend fun delete(cvId: String): Boolean = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            val records = reconcileLocked()
            val record = records.firstOrNull { it.cvId == cvId }
            val remaining = records.filterNot { it.cvId == cvId }
            val targets = buildList {
                record?.let { entry ->
                    add(fileFor(cvId, entry.role))
                    if (entry.devicePath.isNotBlank()) {
                        val deviceFile = File(entry.devicePath)
                        if (isInsideRoot(deviceFile)) add(deviceFile)
                    }
                }
                add(legacyFileFor(cvId))
            }.distinctBy { canonicalKey(it) }
            var deletedFile = false
            targets.forEach { file ->
                if (file.isFile) {
                    if (file.delete()) deletedFile = true
                }
                removeEmptyRoleDirectory(file.parentFile)
            }
            if (remaining.size != records.size || deletedFile) {
                writeIndex(remaining)
            }
            remaining.size != records.size || deletedFile
        }
    }

    suspend fun clearAll(): Boolean = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            var removed = false
            rootDir.listFiles()?.forEach { child ->
                if (child.exists() && child.deleteRecursively()) removed = true
            }
            removed
        }
    }

    suspend fun bytesFor(
        cvId: String,
        role: String = "",
    ): ByteArray? = withContext(Dispatchers.IO) {
        val file = resolveExistingFile(cvId, role)
        file?.readBytes()
    }

    fun existingFile(cvId: String, role: String = ""): File? =
        resolveExistingFile(cvId, role)

    private fun fileFor(cvId: String, role: String): File {
        val safeId = cvId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val roleDir = File(rootDir, slugifyRole(role))
        return File(roleDir, "$safeId.pdf")
    }

    private fun legacyFileFor(cvId: String): File {
        val safeId = cvId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(rootDir, "$safeId.pdf")
    }

    private fun resolveExistingFile(cvId: String, role: String): File? {
        if (role.isNotBlank()) {
            val roleFile = fileFor(cvId, role)
            if (roleFile.isFile) return roleFile
        }
        val legacy = legacyFileFor(cvId)
        return legacy.takeIf { it.isFile }
    }

    private fun reconcileLocked(): List<CvMetadata> {
        val loaded = readIndexRecovering()
        var changed = loaded.repaired
        val normalized = dedupeRecords(loaded.records)
        if (normalized.size != loaded.records.size) changed = true
        val migrated = normalized.map { record ->
            val updated = migrateLegacyFile(record)
            if (updated != record) changed = true
            updated
        }
        val claimed = buildSet {
            migrated.forEach { record ->
                add(fileFor(record.cvId, record.role).absolutePath)
                add(legacyFileFor(record.cvId).absolutePath)
                if (record.devicePath.isNotBlank()) add(record.devicePath)
            }
        }
        val recovered = recoverOrphanedCvFiles(rootDir, migrated, claimed)
        if (recovered.size != migrated.size) changed = true
        val available = recovered.map { record ->
            val file = resolveExistingFile(record.cvId, record.role)
            val updatedPath = file?.absolutePath ?: record.devicePath
            if (file != null && updatedPath != record.devicePath) changed = true
            record.copy(devicePath = updatedPath, availableOnDevice = file != null)
        }
        if (changed) writeIndex(available)
        return available
    }

    private fun dedupeRecords(records: List<CvMetadata>): List<CvMetadata> {
        val result = mutableListOf<CvMetadata>()
        val seenIds = mutableSetOf<String>()
        val seenPaths = mutableSetOf<String>()
        records.forEach { record ->
            val id = record.cvId.trim()
            if (id.isEmpty() || !seenIds.add(id)) return@forEach
            val pathKey = record.devicePath
                .takeIf(String::isNotBlank)
                ?.let { canonicalKey(File(it)) }
            if (pathKey != null && !seenPaths.add(pathKey)) return@forEach
            result += record.copy(cvId = id)
        }
        return result
    }

    private fun migrateLegacyFile(record: CvMetadata): CvMetadata {
        val target = fileFor(record.cvId, record.role)
        val candidates = buildList {
            add(legacyFileFor(record.cvId))
            if (record.devicePath.isNotBlank()) {
                val deviceFile = File(record.devicePath)
                if (isInsideRoot(deviceFile)) add(deviceFile)
            }
        }.distinctBy { canonicalKey(it) }
        if (!target.isFile) {
            val source = candidates.firstOrNull { candidate ->
                candidate.isFile && canonicalKey(candidate) != canonicalKey(target)
            }
            if (source != null) {
                target.parentFile?.mkdirs()
                if (!source.renameTo(target)) {
                    source.copyTo(target, overwrite = true)
                    source.delete()
                }
                return record.copy(devicePath = target.absolutePath)
            }
        }
        if (target.isFile && record.devicePath != target.absolutePath) {
            return record.copy(devicePath = target.absolutePath)
        }
        return record
    }

    private fun isInsideRoot(file: File): Boolean {
        val rootPrefix = canonicalKey(rootDir) + File.separator
        val fileKey = canonicalKey(file)
        return fileKey.startsWith(rootPrefix)
    }

    private fun canonicalKey(file: File): String =
        runCatching { file.canonicalPath }.getOrElse { file.absolutePath }

    private fun removeEmptyRoleDirectory(directory: File?) {
        if (directory == null || directory == rootDir) return
        if (directory.isDirectory && directory.listFiles()?.isEmpty() == true) {
            directory.delete()
        }
    }

    private data class LoadedIndex(
        val records: List<CvMetadata>,
        val repaired: Boolean,
    )

    private fun readIndexRecovering(): LoadedIndex {
        if (!indexFile.isFile) return LoadedIndex(emptyList(), repaired = false)
        val raw = indexFile.readText(Charsets.UTF_8)
        if (raw.isBlank()) return LoadedIndex(emptyList(), repaired = false)
        return try {
            val array = JSONArray(raw)
            LoadedIndex(
                records = List(array.length()) { index ->
                    CvMetadata.fromJson(array.getJSONObject(index))
                },
                repaired = false,
            )
        } catch (exception: Exception) {
            Log.e(TAG, "Failed to parse CV index; rebuilding from stored PDFs.", exception)
            backupCorruptIndex()
            LoadedIndex(emptyList(), repaired = true)
        }
    }

    private fun backupCorruptIndex() {
        val backup = File(rootDir, "$INDEX_FILE.corrupt-${System.currentTimeMillis()}.bak")
        runCatching {
            if (indexFile.renameTo(backup)) return@runCatching
            indexFile.copyTo(backup, overwrite = true)
            indexFile.delete()
        }.onFailure { error ->
            Log.w(TAG, "Could not back up unreadable CV index.", error)
        }
    }

    private fun writeIndex(records: List<CvMetadata>) {
        val array = JSONArray()
        records.forEach { record -> array.put(record.toJson()) }
        val temporary = File(rootDir, "$INDEX_FILE.tmp")
        temporary.writeText(array.toString(), Charsets.UTF_8)
        if (!temporary.renameTo(indexFile)) {
            temporary.copyTo(indexFile, overwrite = true)
            temporary.delete()
        }
    }

    private fun readLimitedBytes(uri: Uri): ByteArray {
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("The selected file cannot be read.")
        return input.use { stream -> PdfSecurityValidator.readLimited(stream) }
    }

    private fun originalDisplayName(uri: Uri): String? {
        return try {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.trim()?.takeIf(String::isNotEmpty)
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val TAG = "DeviceCvRepository"
        private const val CV_DIRECTORY = "cvs"
        private const val INDEX_FILE = "cv_index.json"

        fun cleanTags(tags: List<String>): List<String> = tags
            .map { it.trim().take(60) }
            .filter(String::isNotEmpty)
            .distinct()
            .take(20)

        internal fun uniqueFilename(
            baseFilename: String,
            cvId: String,
            existingRecords: List<CvMetadata>,
        ): String {
            val used = existingRecords
                .filter { it.cvId != cvId }
                .mapTo(mutableSetOf()) { it.filename.lowercase() }
            if (baseFilename.lowercase() !in used) return baseFilename
            val stem = baseFilename.removeSuffix(".pdf")
            var suffix = 2
            while (true) {
                val candidate = "${stem}_$suffix.pdf"
                if (candidate.lowercase() !in used) return candidate
                suffix += 1
            }
        }

        fun slugifyRole(value: String): String {
            val decomposed = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
            val ascii = decomposed.replace(Regex("\\p{M}+"), "")
            val slug = ascii.replace(Regex("[^a-z0-9]+"), "_").trim('_')
            return slug.ifBlank { "general" }.take(40)
        }

        private fun sha256Hex(content: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(content)
            return digest.joinToString("") { byte -> "%02x".format(byte) }
        }
    }
}
