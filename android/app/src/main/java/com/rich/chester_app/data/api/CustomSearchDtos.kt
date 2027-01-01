package com.rich.chester_app.data.api

import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchRun
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class CustomSearchDto(
    val id: String = "",
    val name: String = "",
    val role: String = "",
    val query: String = "",
    val workplace: String = "all",
    val location: String = "",
    @SerialName("employment_type") val employmentType: String = "",
    @SerialName("exclude_english") val excludeEnglish: Boolean = false,
    @SerialName("max_results") val maxResults: Int = 40,
    @SerialName("interval_hours") val intervalHours: Int = 6,
    val enabled: Boolean = true,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("last_run_at") val lastRunAt: String? = null,
    @SerialName("last_status") val lastStatus: String? = null,
    @SerialName("last_error") val lastError: String? = null,
    @SerialName("last_result_count") val lastResultCount: Int? = null,
    @SerialName("last_new_count") val lastNewCount: Int? = null,
) {
    fun toDomain() = CustomSearch(
        id = id,
        name = name,
        role = role,
        query = query,
        workplace = workplace.ifBlank { "all" },
        location = location,
        employmentType = employmentType,
        excludeEnglish = excludeEnglish,
        maxResults = maxResults,
        intervalHours = intervalHours.coerceIn(2, 8),
        enabled = enabled,
        createdAt = createdAt,
        updatedAt = updatedAt,
        lastRunAt = lastRunAt.orEmpty(),
        lastStatus = lastStatus.orEmpty(),
        lastError = lastError.orEmpty(),
        lastResultCount = lastResultCount,
        lastNewCount = lastNewCount,
    )

    companion object {
        fun fromDomain(search: CustomSearch) = CustomSearchDto(
            id = search.id,
            name = search.name,
            role = search.role,
            query = search.query,
            workplace = search.workplace,
            location = search.location,
            employmentType = search.employmentType,
            excludeEnglish = search.excludeEnglish,
            maxResults = search.maxResults,
            intervalHours = search.intervalHours,
            enabled = search.enabled,
            createdAt = search.createdAt,
            updatedAt = search.updatedAt,
            lastRunAt = search.lastRunAt.takeIf(String::isNotBlank),
            lastStatus = search.lastStatus.takeIf(String::isNotBlank),
            lastError = search.lastError.takeIf(String::isNotBlank),
            lastResultCount = search.lastResultCount,
            lastNewCount = search.lastNewCount,
        )
    }
}

@Serializable
internal data class CustomSearchCreateRequestDto(
    val id: String? = null,
    val name: String,
    val role: String,
    val query: String = "",
    val workplace: String = "all",
    val location: String = "",
    @SerialName("employment_type") val employmentType: String = "",
    @SerialName("exclude_english") val excludeEnglish: Boolean = false,
    @SerialName("max_results") val maxResults: Int = 40,
    @SerialName("interval_hours") val intervalHours: Int = 6,
    val enabled: Boolean = true,
) {
    companion object {
        fun fromSearch(search: CustomSearch) = CustomSearchCreateRequestDto(
            id = search.id.ifBlank { null },
            name = search.name,
            role = search.role,
            query = search.query,
            workplace = search.workplace,
            location = search.location,
            employmentType = search.employmentType,
            excludeEnglish = search.excludeEnglish,
            maxResults = search.maxResults,
            intervalHours = search.intervalHours,
            enabled = search.enabled,
        )
    }
}

@Serializable
internal data class CustomSearchUpdateRequestDto(
    val name: String? = null,
    val role: String? = null,
    val query: String? = null,
    val workplace: String? = null,
    val location: String? = null,
    @SerialName("employment_type") val employmentType: String? = null,
    @SerialName("exclude_english") val excludeEnglish: Boolean? = null,
    @SerialName("max_results") val maxResults: Int? = null,
    @SerialName("interval_hours") val intervalHours: Int? = null,
    val enabled: Boolean? = null,
) {
    companion object {
        fun fromSearch(search: CustomSearch) = CustomSearchUpdateRequestDto(
            name = search.name,
            role = search.role,
            query = search.query,
            workplace = search.workplace,
            location = search.location,
            employmentType = search.employmentType,
            excludeEnglish = search.excludeEnglish,
            maxResults = search.maxResults,
            intervalHours = search.intervalHours,
            enabled = search.enabled,
        )
    }
}

@Serializable
internal data class CustomSearchRunDto(
    val id: String = "",
    @SerialName("search_id") val searchId: String = "",
    @SerialName("started_at") val startedAt: String = "",
    @SerialName("finished_at") val finishedAt: String = "",
    val status: String = "ok",
    @SerialName("result_count") val resultCount: Int = 0,
    @SerialName("new_count") val newCount: Int = 0,
    val error: String? = null,
    val results: List<SearchJobDto> = emptyList(),
) {
    fun toDomain() = CustomSearchRun(
        id = id,
        searchId = searchId,
        startedAt = startedAt,
        finishedAt = finishedAt,
        status = status,
        resultCount = resultCount,
        newCount = newCount,
        error = error.orEmpty(),
        results = results.map(SearchJobDto::toDomain),
    )
}
