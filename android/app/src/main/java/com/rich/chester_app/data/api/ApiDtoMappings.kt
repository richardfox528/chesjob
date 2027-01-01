package com.rich.chester_app.data.api

import com.rich.chester_app.data.JobApiClient.ApplicationQueueEntry
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.SearchJob
import com.rich.chester_app.data.SearchProviderStatus
import com.rich.chester_app.data.Vacancy

internal fun Vacancy.toDto() = VacancyDto(
    id = id,
    origin = origin,
    sourceApp = sourceApp,
    role = role,
    company = company,
    position = position,
    jobDescription = description,
    language = language,
    email = email,
    subject = subject,
    jobUrl = jobUrl,
    applicationUrl = applicationUrl,
    isSent = isSent,
    status = status,
    extractionConfidence = extractionConfidence,
    createdAt = createdAt,
    updatedAt = updatedAt,
    publishedAt = publishedAt,
    completeness = completeness,
    missingFields = missingFields,
    isComplete = isComplete,
    emailValid = emailValid,
    selectedCvId = selectedCvId,
    selectedCvFilename = selectedCvFilename,
    selectedCvReason = selectedCvReason,
    selectedCvConfidence = selectedCvConfidence,
)

internal fun EmailVacancy.toDto() = EmailVacancyDto(
    id = id,
    role = role,
    company = company,
    position = position,
    language = language,
    email = email,
    origin = origin,
    hasContact = hasContact,
    isSent = isSent,
    sendStatus = sendStatus,
    status = status,
    selectedCvFilename = selectedCvFilename,
    selectedCvReason = selectedCvReason,
)

internal fun ApplicationQueueEntry.toDto() = ApplicationQueueEntryDto(
    jobId = jobId,
    role = role,
    language = language,
    status = status,
    matchScore = matchScore,
    source = source,
    title = title,
    company = company,
    location = location,
    description = description,
    url = url,
    applicationUrl = applicationUrl,
    applicationRoute = applicationRoute,
    cvFilename = cvFilename,
    remote = remote,
    employmentType = employmentType,
    draftSubject = draftSubject,
    draftBody = draftBody,
    publishedAt = publishedAt,
)

internal fun RoleDefinition.toDto() = RoleDefinitionDto(
    id = id,
    displayNameEs = displayNameEs,
    displayNameEn = displayNameEn,
    profession = profession,
    category = category,
    searchQuery = searchQuery,
    keywords = keywords,
    aliases = aliases,
    custom = custom,
)

internal fun SearchJob.toDto() = SearchJobDto(
    id = id,
    source = source,
    title = title,
    company = company,
    location = location,
    description = description,
    url = url,
    applicationUrl = applicationUrl,
    applicationRoute = applicationRoute,
    publishedAt = publishedAt,
    remote = remote,
    tags = tags,
    employmentType = employmentType,
    sources = sources.map { SearchJobSourceDto(it.name, it.url, it.applicationUrl) },
    role = role,
    matchScore = matchScore,
)

internal fun SearchProviderStatus.toDto() = SearchProviderStatusDto(
    provider = provider,
    status = status,
    message = message,
    received = received,
    new = new,
)

internal fun JobSearchResponse.toDto() = JobSearchResponseDto(
    total = total,
    availableLocations = availableLocations,
    availableEmploymentTypes = availableEmploymentTypes,
    providerStatus = providerStatus.map(SearchProviderStatus::toDto),
    results = results.map(SearchJob::toDto),
)
