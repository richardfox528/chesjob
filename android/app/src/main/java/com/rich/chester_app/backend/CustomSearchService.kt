package com.rich.chester_app.backend

import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchRun
import java.util.Locale

class CustomSearchService(
    val repository: CustomSearchRepository,
    val searchService: SearchService,
    private val jobRepository: SearchRepository = searchService.repository,
) {
    private val searchIdPattern = Regex("^[A-Za-z0-9_-]{1,64}$")

    private fun roleId(role: String): String {
        val resolved = searchService.roleRegistry.resolve(role)
            ?: throw IllegalArgumentException("Role '$role' is not supported for search.")
        return resolved.id
    }

    private fun validate(input: CustomSearch): CustomSearch {
        val name = trimCollapse(input.name)
        if (name.isEmpty()) {
            throw IllegalArgumentException("The search name cannot be empty.")
        }
        if (name.length > 120) {
            throw IllegalArgumentException(
                "The search name must be at most 120 characters.",
            )
        }
        val role = roleId(input.role)
        val query = trimCollapse(input.query)
        if (query.length > 120) {
            throw IllegalArgumentException("The query must be at most 120 characters.")
        }
        val workplace = input.workplace.trim().lowercase(Locale.ROOT)
            .ifEmpty { "all" }
        if (workplace !in setOf("all", "remote", "onsite")) {
            throw IllegalArgumentException("workplace must be all, remote, or onsite.")
        }
        val location = trimCollapse(input.location)
        if (location.length > 120) {
            throw IllegalArgumentException("The location must be at most 120 characters.")
        }
        val employmentType = trimCollapse(input.employmentType)
        if (employmentType.length > 100) {
            throw IllegalArgumentException(
                "The employment type must be at most 100 characters.",
            )
        }
        if (input.intervalHours !in 2..8) {
            throw IllegalArgumentException("interval_hours must be between 2 and 8.")
        }
        if (input.maxResults !in 1..100) {
            throw IllegalArgumentException("max_results must be between 1 and 100.")
        }
        return input.copy(
            name = name,
            role = role,
            query = query,
            workplace = workplace,
            location = location,
            employmentType = employmentType,
            excludeEnglish = input.excludeEnglish,
            maxResults = input.maxResults,
            intervalHours = input.intervalHours,
            enabled = input.enabled,
        )
    }

    fun create(input: CustomSearch): CustomSearch {
        val searchId = input.id.trim()
        if (searchId.isNotEmpty() && !searchIdPattern.matches(searchId)) {
            throw IllegalArgumentException(
                "The search id may only contain letters, digits, '_' and '-'.",
            )
        }
        if (searchId.isNotEmpty()) {
            repository.get(searchId)?.let { return it }
        }
        val validated = validate(input.copy(id = searchId))
        return repository.create(validated)
    }

    fun update(searchId: String, changes: CustomSearch): CustomSearch? {
        val existing = repository.get(searchId) ?: return null
        val merged = existing.copy(
            name = changes.name,
            role = changes.role,
            query = changes.query,
            workplace = changes.workplace,
            location = changes.location,
            employmentType = changes.employmentType,
            excludeEnglish = changes.excludeEnglish,
            maxResults = changes.maxResults,
            intervalHours = changes.intervalHours,
            enabled = changes.enabled,
        )
        return repository.update(searchId, validate(merged))
    }

    fun delete(searchId: String): Boolean = repository.delete(searchId)

    fun get(searchId: String): CustomSearch? = repository.get(searchId)

    fun listSearches(): List<CustomSearch> = repository.listSearches()

    private fun hydrate(run: CustomSearchRunRecord): CustomSearchRun {
        val jobIds = run.jobRefs.map { it.jobId }.filter { it.isNotEmpty() }
        val jobs = jobRepository.getJobsByIds(jobIds).associateBy { it.id }
        val results = run.jobRefs.mapNotNull { ref ->
            val job = jobs[ref.jobId] ?: return@mapNotNull null
            job.copy(
                matchScore = ref.matchScore,
                role = ref.role,
            ).toSearchJob()
        }
        return CustomSearchRun(
            id = run.id,
            searchId = run.searchId,
            startedAt = run.startedAt,
            finishedAt = run.finishedAt,
            status = run.status,
            resultCount = run.resultCount,
            newCount = run.newCount,
            error = run.error.orEmpty(),
            results = results,
        )
    }

    fun run(searchId: String): CustomSearchRun {
        val search = repository.get(searchId)
            ?: throw NoSuchElementException("Custom search '$searchId' was not found.")
        val startedAt = utcNowIso()
        val run: CustomSearchRunRecord = try {
            val data = searchService.search(
                role = search.role,
                query = search.query.ifBlank { null },
                workplace = search.workplace,
                location = search.location.ifBlank { null },
                employmentType = search.employmentType.ifBlank { null },
                excludeEnglish = search.excludeEnglish,
                maxResults = search.maxResults,
            )
            val rawResults = data.results
            val previous = repository.listRuns(searchId, limit = 100)
                .firstOrNull { it.status == "ok" }
            val previousIds = previous?.jobRefs?.map { it.jobId }?.toSet().orEmpty()
            val jobRefs = rawResults.map { job ->
                JobRef(
                    jobId = job.id,
                    matchScore = job.matchScore,
                    role = job.role.ifBlank { search.role },
                )
            }
            val newCount = jobRefs.count { it.jobId !in previousIds }
            repository.recordRun(
                searchId,
                startedAt = startedAt,
                finishedAt = utcNowIso(),
                status = "ok",
                resultCount = jobRefs.size,
                newCount = newCount,
                error = null,
                jobRefs = jobRefs,
            )
        } catch (exception: Exception) {
            val message = (exception.message ?: exception.toString()).take(500)
            repository.recordRun(
                searchId,
                startedAt = startedAt,
                finishedAt = utcNowIso(),
                status = "error",
                resultCount = 0,
                newCount = 0,
                error = message,
                jobRefs = emptyList(),
            )
        }
        return hydrate(run)
    }

    fun listRuns(searchId: String, limit: Int = 20): List<CustomSearchRun> {
        if (repository.get(searchId) == null) {
            throw NoSuchElementException("Custom search '$searchId' was not found.")
        }
        return repository.listRuns(searchId, limit = limit.coerceIn(1, 100)).map(::hydrate)
    }
}
