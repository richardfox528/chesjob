package com.rich.chester_app.data

import java.io.File
import java.security.MessageDigest
import java.time.Instant

/**
 * Rebuilds CV metadata for PDF files that exist in app storage but are missing
 * from the local index, for example after an interrupted import or a rebuild.
 */
internal fun recoverOrphanedCvFiles(
    rootDir: File,
    records: List<CvMetadata>,
    claimedPaths: Set<String>,
): List<CvMetadata> {
    if (!rootDir.isDirectory) return records
    val claimed = claimedPaths
        .filter(String::isNotBlank)
        .mapTo(mutableSetOf()) { path -> canonicalKey(File(path)) }
    records.forEach { record ->
        if (record.devicePath.isNotBlank()) {
            claimed += canonicalKey(File(record.devicePath))
        }
    }
    val usedIds = records.mapTo(mutableSetOf()) { it.cvId }
    val recovered = mutableListOf<CvMetadata>()
    rootDir.walkTopDown()
        .maxDepth(MAX_SCAN_DEPTH)
        .filter { file ->
            file.isFile &&
                file.extension.equals("pdf", ignoreCase = true) &&
                !file.name.startsWith(".") &&
                !claimed.contains(canonicalKey(file))
        }
        .forEach { file ->
            claimed += canonicalKey(file)
            val role = inferRole(file, rootDir)
            val originalFilename = file.name
            val language = CvLanguageDetector.detectFromFilename(originalFilename) ?: "es"
            val checksum = sha256Hex(file)
            val cvId = uniqueCvId(file, role, language, checksum, usedIds)
            val target = File(File(rootDir, DeviceCvRepository.slugifyRole(role)), "$cvId.pdf")
            val timestamp = Instant.ofEpochMilli(
                file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
            ).toString()
            val stored = moveIntoPlace(file, target)
            recovered += CvMetadata(
                cvId = cvId,
                role = role,
                language = language,
                filename = originalFilename,
                originalFilename = originalFilename,
                devicePath = stored.absolutePath,
                sha256 = checksum,
                tags = emptyList(),
                summary = "Recovered from device storage.",
                createdAt = timestamp,
                updatedAt = timestamp,
                metadataSynced = false,
                availableOnDevice = true,
            )
        }
    return records + recovered
}

private fun inferRole(file: File, rootDir: File): String {
    val parent = file.parentFile
    if (parent != null && canonicalKey(parent) != canonicalKey(rootDir)) {
        val folderRole = parent.name.trim().lowercase()
        if (folderRole.isNotBlank()) return folderRole
    }
    val stem = file.nameWithoutExtension.lowercase()
    val importedId = Regex("^cv[_-]([a-z0-9_]+)[_-](es|en)[_-][0-9a-f]{8}$")
        .matchEntire(stem)
    if (importedId != null) return importedId.groupValues[1]
    val descRole = Regex("^cv[_-]([a-z0-9_]+)[_-](es|en)$").matchEntire(stem)
    if (descRole != null) return descRole.groupValues[1]
    val plain = Regex("^cv[_-]([a-z0-9_]+)$").matchEntire(stem)
    if (plain != null) return plain.groupValues[1]
    return "general"
}

private fun uniqueCvId(
    file: File,
    role: String,
    language: String,
    checksum: String,
    usedIds: MutableSet<String>,
): String {
    val rawStem = file.nameWithoutExtension
    val preferred = if (CV_ID_RE.matches(rawStem)) rawStem else ""
    var candidate = preferred.ifBlank {
        val digest = checksum.take(8).ifBlank { "recovered" }
        "cv-${DeviceCvRepository.slugifyRole(role)}-$language-$digest"
            .take(MAX_CV_ID_LENGTH)
    }
    var suffix = 2
    while (!usedIds.add(candidate)) {
        val tail = "-$suffix"
        candidate = candidate.take(MAX_CV_ID_LENGTH - tail.length) + tail
        suffix += 1
    }
    return candidate
}

private fun moveIntoPlace(source: File, target: File): File {
    if (canonicalKey(source) == canonicalKey(target)) return source
    target.parentFile?.mkdirs()
    if (target.exists()) return source
    val moved = runCatching {
        if (source.renameTo(target)) return@runCatching true
        source.copyTo(target, overwrite = false)
        source.delete()
        true
    }.getOrDefault(false)
    return if (moved) target else source
}

private fun sha256Hex(file: File): String = runCatching {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }
}.getOrDefault("")

private fun canonicalKey(file: File): String =
    runCatching { file.canonicalPath }.getOrElse { file.absolutePath }

private const val MAX_SCAN_DEPTH = 3
private const val MAX_CV_ID_LENGTH = 80
private val CV_ID_RE = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,79}$")
