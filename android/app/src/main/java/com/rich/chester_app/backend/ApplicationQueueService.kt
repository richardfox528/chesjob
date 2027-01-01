package com.rich.chester_app.backend

import com.rich.chester_app.data.JobSearchResponse

class ApplicationQueueService(
    val repository: SearchRepository,
    private val cvLibrary: CvLibraryService? = null,
    private val roleRegistry: RoleRegistry? = null,
) {
    internal fun roleId(role: String): String {
        if (roleRegistry != null) {
            val resolved = roleRegistry.resolve(role)
            if (resolved != null) return resolved.id
        }
        return normalizeRoleId(role).ifEmpty { role.trim().lowercase() }
    }

    internal fun metadataFilename(role: String, language: String): String {
        val library = cvLibrary ?: return ""
        val expectedRole = roleId(role)
        val expectedLanguage = language.trim().lowercase()
        return library.listMetadata()
            .firstOrNull {
                roleId(it.role) == expectedRole &&
                    it.language.trim().lowercase() == expectedLanguage
            }
            ?.filename
            ?.takeIf { it.isNotEmpty() }
            .orEmpty()
    }

    fun configuredRoles(language: String): Set<String> {
        val library = cvLibrary ?: return emptySet()
        val expectedLanguage = language.trim().lowercase()
        return library.listMetadata()
            .filter { it.language.trim().lowercase() == expectedLanguage }
            .map { roleId(it.role) }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    fun enqueue(
        searchData: JobSearchResponse,
        role: String,
        language: String,
    ): List<QueueItem> {
        val results = searchData.results
        if (results.isEmpty()) return emptyList()
        repository.enqueueApplicationJobs(
            jobs = results.map { it.id to it.matchScore },
            role = roleId(role),
            language = language,
        )
        val queuedJobs = results.map { it.id }
        return repository.listApplicationQueue(jobIds = queuedJobs)
            .map(::withResume)
    }

    fun list(status: String? = null): List<QueueItem> =
        repository.listApplicationQueue(status = status)
            .map(::withResume)

    fun get(jobId: String): QueueItem? {
        val items = repository.listApplicationQueue(jobIds = listOf(jobId))
        if (items.isEmpty()) return null
        return withResume(items[0])
    }

    private fun withResume(item: QueueRow): QueueItem =
        item.withCvFilename(metadataFilename(roleId(item.role), item.language))
}
