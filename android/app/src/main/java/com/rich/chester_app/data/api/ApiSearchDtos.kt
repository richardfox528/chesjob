package com.rich.chester_app.data.api

import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.SearchJob
import com.rich.chester_app.data.SearchJobSource
import com.rich.chester_app.data.SearchProviderStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class SearchJobSourceDto(
    val source: String = "",
    val url: String = "",
    @SerialName("application_url") val applicationUrl: String = "",
)

@Serializable
internal data class SearchJobDto(
    val id: String = "",
    val source: String = "",
    val title: String = "",
    val company: String = "",
    val location: String = "",
    val description: String = "",
    val url: String = "",
    @SerialName("application_url") val applicationUrl: String = "",
    @SerialName("application_route") val applicationRoute: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val remote: Boolean = false,
    val tags: List<String> = emptyList(),
    @SerialName("employment_type") val employmentType: String = "",
    val sources: List<SearchJobSourceDto> = emptyList(),
    val role: String = "",
    @SerialName("match_score") val matchScore: Int = 0,
) {
    fun toDomain() = SearchJob(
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
        tags = tags.map(String::trim).filter(String::isNotEmpty),
        employmentType = employmentType,
        sources = sources.map { SearchJobSource(it.source, it.url, it.applicationUrl) },
        role = role,
        matchScore = matchScore,
    )
}

@Serializable
internal data class SearchProviderStatusDto(
    val provider: String = "",
    val status: String = "",
    val message: String? = null,
    val received: Int? = null,
    val new: Int? = null,
)

@Serializable
internal data class JobSearchResponseDto(
    val total: Int = 0,
    @SerialName("available_locations") val availableLocations: List<String> = emptyList(),
    @SerialName("available_employment_types") val availableEmploymentTypes: List<String> = emptyList(),
    @SerialName("provider_status") val providerStatus: List<SearchProviderStatusDto> = emptyList(),
    val results: List<SearchJobDto> = emptyList(),
) {
    fun toDomain() = JobSearchResponse(
        total = total,
        availableLocations = availableLocations.map(String::trim).filter(String::isNotEmpty),
        availableEmploymentTypes = availableEmploymentTypes
            .map(String::trim)
            .filter(String::isNotEmpty),
        providerStatus = providerStatus.map { status ->
            SearchProviderStatus(
                provider = status.provider,
                status = status.status,
                message = status.message?.takeIf(String::isNotBlank),
                received = status.received,
                new = status.new,
            )
        },
        results = results.map(SearchJobDto::toDomain),
    )
}
