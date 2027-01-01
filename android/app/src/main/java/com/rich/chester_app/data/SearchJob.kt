package com.rich.chester_app.data

data class SearchJobSource(
    val name: String,
    val url: String,
    val applicationUrl: String,
)

data class SearchJob(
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
    val sources: List<SearchJobSource>,
    val role: String = "",
    val matchScore: Int = 0,
)

data class SearchProviderStatus(
    val provider: String,
    val status: String,
    val message: String?,
    val received: Int?,
    val new: Int?,
)

data class JobSearchResponse(
    val total: Int,
    val availableLocations: List<String>,
    val availableEmploymentTypes: List<String>,
    val providerStatus: List<SearchProviderStatus>,
    val results: List<SearchJob>,
)
