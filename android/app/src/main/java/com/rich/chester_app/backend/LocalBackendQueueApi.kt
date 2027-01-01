package com.rich.chester_app.backend

import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.SearchJob

private fun requireQueuePage(limit: Int?, offset: Int) {
    if (limit != null && limit !in 1..500) {
        throw IllegalArgumentException("limit must be between 1 and 500.")
    }
    if (offset < 0) {
        throw IllegalArgumentException("offset must be greater than or equal to 0.")
    }
}

private fun requireRequestLength(field: String, value: String?, maxLength: Int) {
    if (value != null && value.length > maxLength) {
        throw IllegalArgumentException(
            "$field must be at most $maxLength characters.",
        )
    }
}

fun LocalBackendEngine.listApplicationQueue(
    status: String? = null,
    limit: Int? = null,
    offset: Int = 0,
): ApplicationQueueResult {
    requireQueuePage(limit, offset)
    val items = components().applicationQueue.list(status)
    val page = items.drop(offset).let { shifted ->
        if (limit == null) shifted else shifted.take(limit)
    }
    return ApplicationQueueResult(total = items.size, items = page)
}

fun LocalBackendEngine.addToApplicationQueue(
    role: String,
    query: String?,
    language: String,
    workplace: String,
    location: String?,
    employmentType: String?,
    excludeEnglish: Boolean,
    jobId: String?,
    maxItems: Int = 10,
    matchScore: Int = 0,
): ApplicationQueueResult {
    val requestedRole = role.trim()
    if (requestedRole.length > 60) {
        throw IllegalArgumentException("role must contain at most 60 characters.")
    }
    requireRequestLength("query", query, 120)
    if (language !in setOf("es", "en")) {
        throw IllegalArgumentException("language must be 'es' or 'en'.")
    }
    if (workplace !in setOf("all", "remote", "onsite")) {
        throw IllegalArgumentException("workplace must be all, remote, or onsite.")
    }
    requireRequestLength("location", location, 120)
    requireRequestLength("employment_type", employmentType, 100)
    if (jobId != null && jobId.length !in 1..200) {
        throw IllegalArgumentException("job_id must contain between 1 and 200 characters.")
    }
    if (maxItems !in 1..10) {
        throw IllegalArgumentException("max_items must be between 1 and 10.")
    }
    if (jobId != null) {
        val current = components()
        return enqueueStoredSearchJob(
            searchRepository = current.searchService.repository,
            applicationQueue = current.applicationQueue,
            roleRegistry = roleRegistry,
            jobId = jobId,
            requestedRole = requestedRole,
            language = language,
            matchScore = matchScore,
        )
    }
    val current = components()
    val searchData = current.searchService.search(
        role = requestedRole.ifEmpty { null },
        query = query,
        workplace = workplace,
        location = location,
        employmentType = employmentType,
        excludeEnglish = excludeEnglish,
        maxResults = maxItems,
    )
    if (searchData.results.isEmpty()) {
        return ApplicationQueueResult(total = 0, items = emptyList())
    }
    val queueRole = if (requestedRole.isNotEmpty()) {
        searchData.results.first().role.ifBlank { requestedRole }
    } else {
        resolveQueueRoleForListing(
            searchData.results.first(),
            language,
            current.applicationQueue,
            roleRegistry,
        )
    }
    val items = try {
        current.applicationQueue.enqueue(searchData, queueRole, language)
    } catch (exception: NoSuchElementException) {
        throw BackendApiException(404, exception.message.orEmpty())
    }
    return ApplicationQueueResult(total = items.size, items = items)
}

internal fun enqueueStoredSearchJob(
    searchRepository: SearchRepository,
    applicationQueue: ApplicationQueueService,
    roleRegistry: RoleRegistry,
    jobId: String,
    requestedRole: String,
    language: String,
    matchScore: Int,
): ApplicationQueueResult {
    val row = searchRepository.getJobsByIds(listOf(jobId)).firstOrNull()
        ?: return ApplicationQueueResult(total = 0, items = emptyList())
    val job = row.copy(matchScore = matchScore.coerceIn(0, 100)).toSearchJob()
    val queueRole = requestedRole.ifEmpty {
        resolveQueueRoleForListing(job, language, applicationQueue, roleRegistry)
    }
    val searchData = JobSearchResponse(
        total = 1,
        availableLocations = listOf(job.location).filter(String::isNotBlank),
        availableEmploymentTypes = listOf(job.employmentType)
            .filter(String::isNotBlank),
        providerStatus = emptyList(),
        results = listOf(job),
    )
    val items = try {
        applicationQueue.enqueue(searchData, queueRole, language)
    } catch (exception: NoSuchElementException) {
        throw BackendApiException(404, exception.message.orEmpty())
    }
    return ApplicationQueueResult(total = items.size, items = items)
}

internal fun resolveQueueRoleForListing(
    job: SearchJob,
    language: String,
    applicationQueue: ApplicationQueueService,
    roleRegistry: RoleRegistry,
): String {
    val configuredRoles = applicationQueue.configuredRoles(language)
    val ranked = rankRolesForJob(job, roleRegistry.listRoles())
    val matchedWithCv = ranked.firstOrNull { it.id in configuredRoles }
    if (matchedWithCv != null) return matchedWithCv.id
    if (configuredRoles.size == 1) return configuredRoles.single()
    val bestMatch = ranked.firstOrNull()
    if (bestMatch != null) return bestMatch.id
    if (job.role.isNotBlank()) return job.role
    return configuredRoles.minOrNull().orEmpty()
}

fun LocalBackendEngine.createApplicationDraft(jobId: String): ApplicationDraftResult {
    val item = components().applicationQueue.get(jobId)
        ?: throw BackendApiException(
            404,
            "Queued application '$jobId' was not found.",
        )
    if (item.status != "pending_review") {
        throw BackendApiException(
            409,
            "Only applications pending review can have a new draft.",
        )
    }
    if (!item.draftSubject.isNullOrBlank() && !item.draftBody.isNullOrBlank()) {
        return ApplicationDraftResult(
            jobId = jobId,
            cvFilename = item.cvFilename,
            subject = item.draftSubject,
            body = item.draftBody,
        )
    }
    val draft = provider().createOnlineApplicationDraft(
        position = item.title,
        company = item.company,
        description = item.description,
        language = item.language,
    )
    searchRepository.saveApplicationDraft(jobId, draft.subject, draft.body)
    return ApplicationDraftResult(
        jobId = jobId,
        cvFilename = item.cvFilename,
        subject = draft.subject,
        body = draft.body,
    )
}

fun LocalBackendEngine.saveApplicationDraft(
    jobId: String,
    subject: String,
    body: String,
): ApplicationDraftResult {
    val item = components().applicationQueue.get(jobId)
        ?: throw BackendApiException(404, "Queued application was not found.")
    if (item.status != "pending_review") {
        throw BackendApiException(
            409,
            "Only applications pending review can update a draft.",
        )
    }
    Validator.validateSubject(subject)
    if (body.trim().isEmpty()) {
        throw BackendApiException(422, "The message body cannot be blank.")
    }
    searchRepository.saveApplicationDraft(
        jobId,
        subject = subject,
        body = body,
    )
    return ApplicationDraftResult(
        jobId = jobId,
        cvFilename = item.cvFilename,
        subject = subject,
        body = body,
    )
}

fun LocalBackendEngine.updateApplicationStatus(jobId: String, status: String): QueueItem {
    try {
        searchRepository.updateApplicationStatus(jobId, status)
    } catch (exception: NoSuchElementException) {
        throw BackendApiException(404, exception.message.orEmpty())
    }
    val item = components().applicationQueue.get(jobId)
        ?: throw BackendApiException(
            404,
            "Queued application '$jobId' was not found.",
        )
    return item
}
