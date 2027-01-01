package com.rich.chester_app.backend

import com.rich.chester_app.backend.search.AdzunaProvider
import com.rich.chester_app.backend.search.ArbeitnowProvider
import com.rich.chester_app.backend.search.GetOnBoardProvider
import com.rich.chester_app.backend.search.HimalayasProvider
import com.rich.chester_app.backend.search.JobicyProvider
import com.rich.chester_app.backend.search.RemoteOkProvider
import com.rich.chester_app.backend.search.RemotiveProvider
import com.rich.chester_app.backend.search.SearchProvider
import com.rich.chester_app.backend.search.SearchProviderError
import com.rich.chester_app.backend.search.normalizeQuery
import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.SearchProviderStatus
import java.text.Normalizer
import java.util.Locale

private val ENGLISH_REQUIRED = Regex(
    "\\b(?:fluent|native|advanced|proficient)\\b.{0,40}\\benglish\\b" +
        "|\\benglish\\s+(?:language\\s+)?(?:is\\s+)?(?:required|mandatory|essential)\\b" +
        "|\\benglish\\s+(?:language\\s+)?(?:proficiency|fluency|skills?)\\s+(?:is\\s+)?" +
        "(?:required|mandatory|essential)\\b" +
        "|\\b(?:proficiency|fluency)\\s+in\\s+english\\b" +
        "|\\benglish\\s+(?:at\\s+)?(?:c1|c2)\\b" +
        "|\\b(?:c1|c2)\\s+(?:level\\s+)?english\\b" +
        "|\\bmust\\s+(?:be\\s+)?speak\\s+english\\b" +
        "|\\benglish\\s+only\\b",
    RegexOption.IGNORE_CASE,
)

private val EMPLOYMENT_TYPE_ALIASES = mapOf(
    "full time" to "full_time",
    "fulltime" to "full_time",
    "permanent" to "full_time",
    "part time" to "part_time",
    "parttime" to "part_time",
    "contract" to "contract",
    "contractor" to "contract",
    "contractors" to "contract",
    "contract to hire" to "contract",
    "fixed term" to "contract",
    "freelance" to "freelance",
    "freelancer" to "freelance",
    "temporary" to "temporary",
    "temp" to "temporary",
    "internship" to "internship",
    "intern" to "internship",
    "internships" to "internship",
    "volunteer" to "volunteer",
    "volunteering" to "volunteer",
)

fun normalizeSearchText(value: String): String {
    val decomposed = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
    val ascii = decomposed.replace(Regex("\\p{M}+"), "")
    return ascii.replace(Regex("[^a-z0-9]+"), " ").trim()
}

fun canonicalEmploymentType(value: String): String {
    val normalized = normalizeSearchText(value)
    if (normalized.isEmpty()) return ""
    return EMPLOYMENT_TYPE_ALIASES[normalized] ?: normalized.replace(" ", "_")
}

fun hasExplicitEnglishRequirement(text: String): Boolean =
    ENGLISH_REQUIRED.containsMatchIn(text)

private fun tagsText(job: SearchJobRow): String = job.tags.joinToString(" ")

private fun roleScore(job: SearchJobRow, roleTerms: List<String>, query: String): Int {
    val title = normalizeSearchText(job.title)
    val tags = normalizeSearchText(tagsText(job))
    val description = normalizeSearchText(job.description)
    val allText = "$title $tags $description"
    var best = 0
    for (term in roleTerms) {
        val normalizedTerm = normalizeSearchText(term)
        if (normalizedTerm.isEmpty()) continue
        best = when (normalizedTerm) {
            in title -> maxOf(best, 100)
            in tags -> maxOf(best, 80)
            in allText -> maxOf(best, 50)
            else -> best
        }
    }
    val normalizedQuery = normalizeSearchText(query)
    if (normalizedQuery.isNotEmpty() && normalizedQuery in "$title $tags") {
        best = maxOf(best, 75)
    }
    return best
}

class SearchService(
    val settings: BackendEnvironment,
    val repository: SearchRepository,
    val roleRegistry: RoleRegistry,
    private val providers: List<SearchProvider>? = null,
) {
    private val configuredProviders: List<SearchProvider> by lazy {
        providers ?: defaultProviders()
    }

    private fun defaultProviders(): List<SearchProvider> = buildList {
        add(RemotiveProvider())
        add(ArbeitnowProvider())
        add(RemoteOkProvider())
        add(HimalayasProvider())
        add(JobicyProvider())
        add(GetOnBoardProvider())
        if (settings.adzunaConfigured) {
            add(
                AdzunaProvider(
                    appId = settings.adzunaAppId,
                    appKey = settings.adzunaAppKey,
                    country = settings.adzunaCountry,
                ),
            )
        }
    }

    fun search(
        role: String? = null,
        query: String? = null,
        remoteOnly: Boolean? = null,
        workplace: String? = null,
        location: String? = null,
        employmentType: String? = null,
        excludeEnglish: Boolean? = null,
        maxResults: Int? = null,
    ): JobSearchResponse {
        val roleValue = role.orEmpty().trim()
        val roleDefinition = if (roleValue.isNotEmpty()) {
            roleRegistry.resolve(roleValue)
                ?: throw IllegalArgumentException("Role '$role' is not supported for search.")
        } else {
            null
        }
        val normalizedRole = roleDefinition?.id ?: ""
        if (workplace != null && workplace !in setOf("all", "remote", "onsite")) {
            throw IllegalArgumentException("workplace must be all, remote, or onsite.")
        }
        val customQuery = normalizeQuery(query.orEmpty())
        val defaultQuery = roleDefinition?.let {
            it.searchQuery.ifBlank { it.keywords.firstOrNull().orEmpty() }
        }.orEmpty()
        val searchQuery = customQuery.ifEmpty { defaultQuery }
        val queryTerms = normalizeSearchText(customQuery)
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (roleDefinition != null && searchQuery.isEmpty()) {
            throw IllegalArgumentException("The search query cannot be empty.")
        }
        val useRemoteOnly = if (workplace != null) {
            workplace == "remote"
        } else {
            remoteOnly ?: settings.jobSearchRemoteOnly
        }
        val useOnsiteOnly = workplace == "onsite"
        val normalizedLocation = normalizeSearchText(location.orEmpty())
        val normalizedEmploymentType = canonicalEmploymentType(employmentType.orEmpty())
        val omitEnglish = excludeEnglish ?: settings.jobSearchExcludeExplicitEnglish
        val resultLimit = maxResults ?: settings.jobSearchMaxResults
        if (resultLimit !in 1..100) {
            throw IllegalArgumentException("max_results must be between 1 and 100.")
        }

        val providerStatus = mutableListOf<SearchProviderStatus>()
        val configuredNames = configuredProviders.map { it.name }.toSet()
        val priorStates = repository.providerStates()
        for (provider in configuredProviders) {
            val providerKey = provider.cacheKey(searchQuery)
            if (!repository.claimProviderFetch(providerKey, settings.jobSearchCacheHours)) {
                val previousError = priorStates[providerKey]?.get("last_error") as? String
                providerStatus.add(
                    SearchProviderStatus(
                        provider = provider.name,
                        status = if (!previousError.isNullOrEmpty()) "cached_error" else "cached",
                        message = previousError?.takeIf { it.isNotEmpty() },
                        received = null,
                        new = null,
                    ),
                )
                continue
            }
            try {
                val fetched = provider.fetch(searchQuery, settings.jobSearchMaxPages)
                val inserted = repository.upsertJobs(fetched)
                repository.markProviderSuccess(providerKey)
                providerStatus.add(
                    SearchProviderStatus(
                        provider = provider.name,
                        status = "updated",
                        message = null,
                        received = fetched.size,
                        new = inserted,
                    ),
                )
            } catch (exception: SearchProviderError) {
                repository.markProviderFailure(providerKey, exception.message.orEmpty())
                providerStatus.add(
                    SearchProviderStatus(
                        provider = provider.name,
                        status = "error",
                        message = exception.message,
                        received = null,
                        new = null,
                    ),
                )
            }
        }
        if ("adzuna" !in configuredNames) {
            providerStatus.add(
                SearchProviderStatus(
                    provider = "adzuna",
                    status = "disabled",
                    message = "Set ADZUNA_APP_ID and ADZUNA_APP_KEY in the " +
                        "configuration after creating an account.",
                    received = null,
                    new = null,
                ),
            )
        }

        val roleMatches = mutableListOf<SearchJobRow>()
        for (job in repository.listJobs(maxAgeDays = settings.jobSearchMaxAgeDays)) {
            val jobTags = tagsText(job)
            val searchable = normalizeSearchText(
                "${job.title} $jobTags ${job.description}",
            )
            if (queryTerms.isNotEmpty() && !queryTerms.all { it in searchable }) continue
            if (omitEnglish && hasExplicitEnglishRequirement(
                    "${job.title} ${job.description} $jobTags",
                )
            ) {
                continue
            }
            val score = if (roleDefinition != null) {
                val roleTerms = roleDefinition.allTerms().ifEmpty { listOf(searchQuery) }
                roleScore(job, roleTerms, searchQuery)
            } else if (queryTerms.isNotEmpty()) {
                roleScore(job, queryTerms, customQuery)
            } else {
                60
            }
            if (score == 0) continue
            roleMatches.add(job.copy(matchScore = score, role = normalizedRole))
        }

        val availableLocations = roleMatches
            .map { it.location.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedBy { it.lowercase(Locale.ROOT) }
        val availableEmploymentTypes = roleMatches
            .map { canonicalEmploymentType(it.employmentType) }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()

        val matches = roleMatches.filter { job ->
            if (useRemoteOnly && !job.remote) return@filter false
            if (useOnsiteOnly && job.remote) return@filter false
            if (normalizedLocation.isNotEmpty() &&
                normalizedLocation !in normalizeSearchText(job.location)
            ) {
                return@filter false
            }
            if (normalizedEmploymentType.isNotEmpty() &&
                normalizedEmploymentType != canonicalEmploymentType(job.employmentType)
            ) {
                return@filter false
            }
            true
        }.sortedWith(
            compareByDescending<SearchJobRow> { it.matchScore }
                .thenByDescending { it.publishedAt }
                .thenByDescending { it.lastSeen },
        )

        return JobSearchResponse(
            total = minOf(matches.size, resultLimit),
            availableLocations = availableLocations,
            availableEmploymentTypes = availableEmploymentTypes,
            providerStatus = providerStatus,
            results = matches.take(resultLimit).map { it.toSearchJob() },
        )
    }
}
