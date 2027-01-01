package com.rich.chester_app.backend

import com.rich.chester_app.data.SearchJob
import com.rich.chester_app.data.SearchJobSource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

fun utcNowIso(): String = DateTimeFormatter
    .ofPattern("yyyy-MM-dd'T'HH:mm:ss'+00:00'")
    .format(Instant.now().atOffset(ZoneOffset.UTC))

fun normalizeUtcTimestamp(value: Any?): String {
    if (value == null) return ""
    val parsed: OffsetDateTime = when (value) {
        is Boolean -> return ""
        is Number -> runCatching {
            Instant.ofEpochSecond(value.toLong()).atOffset(ZoneOffset.UTC)
        }.getOrNull() ?: return ""
        else -> {
            val text = value.toString().trim()
            if (text.isEmpty()) return ""
            val numeric = text.toDoubleOrNull()
            if (numeric != null) {
                runCatching {
                    Instant.ofEpochSecond(numeric.toLong()).atOffset(ZoneOffset.UTC)
                }.getOrNull() ?: return ""
            } else {
                parseIsoTimestamp(text) ?: return ""
            }
        }
    }
    return DateTimeFormatter
        .ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
        .format(parsed.withOffsetSameInstant(ZoneOffset.UTC))
}

private fun parseIsoTimestamp(text: String): OffsetDateTime? {
    val iso = if (text.endsWith("Z") || text.endsWith("z")) {
        text.dropLast(1) + "+00:00"
    } else {
        text
    }
    try {
        return OffsetDateTime.parse(iso)
    } catch (_: DateTimeParseException) {
        // Try local date-time without offset.
    }
    try {
        return LocalDateTime.parse(iso).atOffset(ZoneOffset.UTC)
    } catch (_: DateTimeParseException) {
        // Try date-only notation.
    }
    return try {
        LocalDate.parse(iso).atStartOfDay().atOffset(ZoneOffset.UTC)
    } catch (_: DateTimeParseException) {
        null
    }
}

fun classifyApplicationRoute(applicationUrl: String, jobUrl: String): String = when {
    applicationUrl.isNotBlank() -> "external_application_link"
    jobUrl.isNotBlank() -> "job_listing_page"
    else -> "unavailable"
}

data class SourceReference(
    val source: String,
    val url: String,
    val applicationUrl: String? = null,
) {
    fun toSearchJobSource(): SearchJobSource =
        SearchJobSource(name = source, url = url, applicationUrl = applicationUrl.orEmpty())
}

data class SearchJobRow(
    val id: String,
    val source: String,
    val title: String,
    val company: String,
    val location: String,
    val description: String,
    val url: String,
    val applicationUrl: String,
    val applicationRoute: String,
    val publishedAt: String,
    val remote: Boolean,
    val tags: List<String>,
    val employmentType: String,
    val sources: List<SourceReference>,
    val firstSeen: String,
    val lastSeen: String,
    val role: String = "",
    val matchScore: Int = 0,
) {
    fun toSearchJob(): SearchJob = SearchJob(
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
        sources = sources.map { it.toSearchJobSource() },
        role = role,
        matchScore = matchScore,
    )
}

data class VacancyRow(
    val id: String,
    val origin: String,
    val sourceApp: String?,
    val sourceName: String?,
    val role: String,
    val company: String,
    val position: String,
    val jobDescription: String,
    val language: String,
    val email: String?,
    val subject: String,
    val jobUrl: String,
    val applicationUrl: String,
    val isSent: Boolean,
    val status: String,
    val extractionConfidence: Double?,
    val contactSource: String,
    val selectedCvId: String,
    val selectedCvFilename: String,
    val selectedCvReason: String,
    val selectedCvConfidence: Double?,
    val draftSubject: String,
    val draftBody: String,
    val createdAt: String,
    val updatedAt: String,
)

data class SearchResultItem(
    val source: String,
    val sourceId: String,
    val title: String,
    val company: String,
    val location: String,
    val description: String,
    val url: String,
    val publishedAt: String = "",
    val remote: Boolean = true,
    val tags: List<String> = emptyList(),
    val employmentType: String = "",
    val applicationUrl: String = "",
) {
    val normalizedPublishedAt: String = normalizeUtcTimestamp(publishedAt)
}

data class JobExtraction(
    val role: String,
    val company: String,
    val position: String,
    val jobDescription: String,
    val language: String,
    val email: String?,
    val subject: String,
    val jobUrl: String,
    val applicationUrl: String,
    val confidence: Double,
)

data class EmailDraft(val subject: String, val body: String)

data class EmailVacancySummary(
    val id: String,
    val role: String,
    val company: String,
    val position: String,
    val language: String,
    val email: String,
    val origin: String,
    val hasContact: Boolean,
    val isSent: Boolean,
    val sendStatus: String?,
    val status: String,
    val selectedCvFilename: String,
    val selectedCvReason: String,
)

data class EmailDraftResult(
    val jobId: String,
    val recipient: String,
    val cvFilename: String,
    val subject: String,
    val body: String,
    val cvId: String,
    val selectedCvReason: String,
    val selectedCvConfidence: Double?,
)

data class ApplicationDraftResult(
    val jobId: String,
    val cvFilename: String,
    val subject: String,
    val body: String,
)

data class QueueItem(
    val jobId: String,
    val role: String,
    val language: String,
    val status: String,
    val matchScore: Int,
    val source: String,
    val title: String,
    val company: String,
    val location: String,
    val description: String,
    val url: String,
    val applicationUrl: String,
    val applicationRoute: String,
    val cvFilename: String,
    val publishedAt: String,
    val remote: Boolean,
    val tags: List<String>,
    val employmentType: String,
    val draftSubject: String?,
    val draftBody: String?,
)

data class ApplicationQueueResult(
    val total: Int,
    val items: List<QueueItem>,
)

fun trimCollapse(value: String): String =
    value.trim().replace(Regex("\\s+"), " ")

fun lowercase(value: String): String = value.lowercase(Locale.ROOT)
