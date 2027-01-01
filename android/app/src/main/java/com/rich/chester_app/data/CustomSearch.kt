package com.rich.chester_app.data

data class CustomSearch(
    val id: String,
    val name: String,
    val role: String,
    val query: String,
    val workplace: String,
    val location: String,
    val employmentType: String,
    val excludeEnglish: Boolean,
    val maxResults: Int,
    val intervalHours: Int,
    val enabled: Boolean,
    val createdAt: String = "",
    val updatedAt: String = "",
    val lastRunAt: String = "",
    val lastStatus: String = "",
    val lastError: String = "",
    val lastResultCount: Int? = null,
    val lastNewCount: Int? = null,
)

data class CustomSearchDraft(
    val id: String = "",
    val name: String,
    val role: String,
    val query: String,
    val workplace: String,
    val location: String,
    val employmentType: String,
    val excludeEnglish: Boolean,
    val maxResults: Int,
    val intervalHours: Int,
    val enabled: Boolean,
)

data class CustomSearchRun(
    val id: String,
    val searchId: String,
    val startedAt: String,
    val finishedAt: String,
    val status: String,
    val resultCount: Int,
    val newCount: Int,
    val error: String,
    val results: List<SearchJob>,
)

fun CustomSearch.toDraft(): CustomSearchDraft = CustomSearchDraft(
    id = id,
    name = name,
    role = role,
    query = query,
    workplace = workplace,
    location = location,
    employmentType = employmentType,
    excludeEnglish = excludeEnglish,
    maxResults = maxResults,
    intervalHours = intervalHours,
    enabled = enabled,
)

fun CustomSearchDraft.isValid(): Boolean =
    name.isNotBlank() &&
        role.isNotBlank() &&
        intervalHours in MIN_CUSTOM_SEARCH_INTERVAL_HOURS..MAX_CUSTOM_SEARCH_INTERVAL_HOURS &&
        maxResults in 1..100

const val MIN_CUSTOM_SEARCH_INTERVAL_HOURS = 2
const val MAX_CUSTOM_SEARCH_INTERVAL_HOURS = 8
