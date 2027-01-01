package com.rich.chester_app.backend.search

import com.rich.chester_app.backend.AdzunaCountries
import com.rich.chester_app.backend.SearchResultItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

class RemotiveProvider : SearchProvider {
    override val name = "remotive"
    private val endpoint = "https://remotive.com/api/remote-jobs"

    override fun cacheKey(query: String): String = name

    override fun fetch(query: String, pageLimit: Int): List<SearchResultItem> {
        val normalized = normalizeQuery(query)
        val params = if (normalized.isNotEmpty()) mapOf("search" to normalized) else emptyMap()
        val payload = ProviderHttp.getJson(name, endpoint, params)
        val objectPayload = payload as? JsonObject
            ?: throw SearchProviderError("Remotive returned an unrecognized format.")
        val jobs = objectPayload.array("jobs")
            ?: throw SearchProviderError("Remotive returned an unrecognized format.")
        val results = mutableListOf<SearchResultItem>()
        for (element in jobs) {
            val job = element as? JsonObject ?: continue
            val url = job.string("url") ?: ""
            val result = SearchResultItem(
                source = name,
                sourceId = job.primitiveText("id").ifBlank { url },
                title = cleanText(job.string("title"), 300),
                company = cleanText(job.string("company_name"), 300),
                location = cleanText(job.string("candidate_required_location"), 500),
                description = cleanText(job.string("description")),
                url = url,
                publishedAt = job.string("publication_date") ?: "",
                remote = true,
                tags = asTags(job["tags"]),
                employmentType = cleanText(job.string("job_type"), 100),
            )
            if (resultIsValid(result)) results.add(result)
        }
        return results
    }
}

class ArbeitnowProvider : SearchProvider {
    override val name = "arbeitnow"
    private val endpoint = "https://www.arbeitnow.com/api/job-board-api"

    override fun cacheKey(query: String): String = name

    override fun fetch(query: String, pageLimit: Int): List<SearchResultItem> {
        val results = mutableListOf<SearchResultItem>()
        for (page in 1..pageLimit.coerceIn(1, 3)) {
            val payload = ProviderHttp.getJson(name, endpoint, mapOf("page" to page.toString()))
            val objectPayload = payload as? JsonObject
                ?: throw SearchProviderError("Arbeitnow returned an unrecognized format.")
            val data = objectPayload.array("data")
                ?: throw SearchProviderError("Arbeitnow returned an unrecognized format.")
            if (data.isEmpty()) break
            for (element in data) {
                val job = element as? JsonObject ?: continue
                val remote = when (val value = job["remote"]) {
                    is JsonPrimitive -> when {
                        value.content == "true" && !value.isString -> true
                        value.isString -> value.content.trim().lowercase(Locale.ROOT) in
                            setOf("true", "yes", "remote")
                        else -> false
                    }
                    else -> false
                }
                val result = SearchResultItem(
                    source = name,
                    sourceId = (job.string("slug") ?: "").ifBlank {
                        job.primitiveText("url")
                    },
                    title = cleanText(job.string("title"), 300),
                    company = cleanText(job.string("company_name"), 300),
                    location = cleanText(job.string("location"), 500),
                    description = cleanText(job.string("description")),
                    url = job.string("url") ?: "",
                    publishedAt = job.string("created_at") ?: "",
                    remote = remote,
                    tags = asTags(job["tags"]),
                    employmentType = cleanText(job.string("job_types"), 200),
                )
                if (resultIsValid(result)) results.add(result)
            }
            val meta = objectPayload.obj("meta")
            if (meta != null) {
                val lastPage = meta.int("last_page")
                if (lastPage != null && page >= lastPage) break
            }
            val links = objectPayload.obj("links")
            if (links != null && links.hasJsonNull("next")) break
        }
        return results
    }
}

class RemoteOkProvider : SearchProvider {
    override val name = "remoteok"
    private val endpoint = "https://remoteok.com/api"

    override fun cacheKey(query: String): String = name

    override fun fetch(query: String, pageLimit: Int): List<SearchResultItem> {
        val payload = ProviderHttp.getJson(
            name,
            endpoint,
            headers = mapOf("Accept" to "application/json"),
        )
        val array = payload as? JsonArray
            ?: throw SearchProviderError("RemoteOK returned an unrecognized format.")
        val results = mutableListOf<SearchResultItem>()
        for (element in array) {
            val job = element as? JsonObject ?: continue
            if ("position" !in job) continue
            val applicationUrl = validJobUrl(job["apply_url"])
            val result = SearchResultItem(
                source = name,
                sourceId = job.primitiveText("id").ifBlank {
                    job.primitiveText("slug").ifBlank {
                        job.primitiveText("url")
                    }
                },
                title = cleanText(job.string("position"), 300),
                company = cleanText(job.string("company"), 300),
                location = cleanText(job.string("location") ?: "Remote", 500),
                description = cleanText(job.string("description")),
                url = validJobUrl(job["url"]).ifEmpty { applicationUrl },
                publishedAt = job.primitiveText("date"),
                remote = true,
                tags = asTags(job["tags"]),
                employmentType = cleanText(job.string("type"), 100),
                applicationUrl = applicationUrl,
            )
            if (resultIsValid(result)) results.add(result)
        }
        return results
    }
}

class HimalayasProvider : SearchProvider {
    override val name = "himalayas"
    private val endpoint = "https://himalayas.app/jobs/api"

    override fun cacheKey(query: String): String = name

    override fun fetch(query: String, pageLimit: Int): List<SearchResultItem> {
        var cursor = ""
        val results = mutableListOf<SearchResultItem>()
        repeat(pageLimit.coerceIn(1, 3)) {
            val params = mutableMapOf("limit" to "100")
            if (cursor.isNotEmpty()) params["cursor"] = cursor
            val payload = ProviderHttp.getJson(name, endpoint, params)
            val objectPayload = payload as? JsonObject
                ?: throw SearchProviderError("Himalayas returned an unrecognized format.")
            val jobs = objectPayload.array("jobs")
                ?: throw SearchProviderError("Himalayas returned an unrecognized format.")
            for (element in jobs) {
                val job = element as? JsonObject ?: continue
                val companySlug = job.primitiveText("companySlug")
                val applicationUrl = validJobUrl(job["applicationLink"])
                val location = when (val restrictions = job["locationRestrictions"]) {
                    is JsonArray -> restrictions.mapNotNull { item ->
                        (item as? JsonPrimitive)?.content?.trim()
                    }.filter { it.isNotEmpty() }.joinToString(", ")
                    is JsonPrimitive -> if (restrictions.isString) restrictions.content else null
                    else -> null
                }
                val url = validJobUrl(job["url"]).ifEmpty { applicationUrl }
                val result = SearchResultItem(
                    source = name,
                    sourceId = job.primitiveText("guid").ifBlank {
                        applicationUrl.ifBlank {
                            "$companySlug:${job.primitiveText("title")}"
                        }
                    },
                    title = cleanText(job.string("title"), 300),
                    company = cleanText(job.string("companyName"), 300),
                    location = cleanText(location, 500),
                    description = cleanText(
                        job.string("description") ?: job.string("excerpt"),
                    ),
                    url = url,
                    publishedAt = job.primitiveText("pubDate"),
                    remote = true,
                    tags = asTags(job["categories"]),
                    employmentType = cleanText(job.string("employmentType"), 100),
                    applicationUrl = applicationUrl,
                )
                if (resultIsValid(result)) results.add(result)
            }
            val next = objectPayload["nextCursor"]
            cursor = if (next is JsonPrimitive && next.isString) next.content else ""
            if (cursor.isEmpty()) return results
        }
        return results
    }
}

class JobicyProvider : SearchProvider {
    override val name = "jobicy"
    private val endpoint = "https://jobicy.com/api/jobs"

    override fun cacheKey(query: String): String = name

    override fun fetch(query: String, pageLimit: Int): List<SearchResultItem> {
        val normalized = normalizeQuery(query)
        val tag = if (normalized.length >= 2) normalized else ""
        var cursor = ""
        val results = mutableListOf<SearchResultItem>()
        repeat(pageLimit.coerceIn(1, 3)) {
            val params = mutableMapOf("count" to "100", "order" to "newest")
            if (tag.isNotEmpty()) params["tag"] = tag
            if (cursor.isNotEmpty()) params["cursor"] = cursor
            val payload = ProviderHttp.getJson(
                name,
                endpoint,
                params,
                headers = mapOf("Accept" to "application/json"),
            )
            val objectPayload = payload as? JsonObject
                ?: throw SearchProviderError("Jobicy returned an unrecognized format.")
            val jobs = objectPayload.array("jobs")
                ?: throw SearchProviderError("Jobicy returned an unrecognized format.")
            if (objectPayload.isFalse("success")) {
                throw SearchProviderError(
                    objectPayload.string("error") ?: "Jobicy reported an error.",
                )
            }
            for (element in jobs) {
                val job = element as? JsonObject ?: continue
                val jobUrl = validJobUrl(job["url"])
                val result = SearchResultItem(
                    source = name,
                    sourceId = job.primitiveText("id").ifBlank { jobUrl },
                    title = cleanText(job.string("jobTitle"), 300),
                    company = cleanText(job.string("companyName"), 300),
                    location = cleanText(job.string("jobGeo") ?: "Remote", 500),
                    description = cleanText(
                        job.string("jobDescription") ?: job.string("jobExcerpt"),
                    ),
                    url = jobUrl,
                    publishedAt = job.primitiveText("pubDate"),
                    remote = true,
                    tags = asTags(job["jobIndustry"]),
                    employmentType = cleanText(joinedValues(job["jobType"]), 200),
                )
                if (resultIsValid(result)) results.add(result)
            }
            val next = objectPayload["nextCursor"]
            cursor = if (next is JsonPrimitive && next.isString) next.content.trim() else ""
            if (cursor.isEmpty()) return results
        }
        return results
    }

    private fun joinedValues(value: JsonElement?): String = when (value) {
        is JsonArray -> value.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> item.content.trim().takeIf { it.isNotEmpty() }
                else -> null
            }
        }.joinToString(", ")
        is JsonPrimitive -> if (value.isString) value.content.trim() else ""
        else -> ""
    }
}

class AdzunaProvider(
    private val appId: String,
    private val appKey: String,
    country: String,
    resultsPerPage: Int = 50,
) : SearchProvider {
    override val name = "adzuna"
    private val countryKey = when {
        AdzunaCountries.isAll(country) -> AdzunaCountries.ALL
        else -> AdzunaCountries.resolve(country)?.code
            ?: country.trim().lowercase(Locale.ROOT)
    }
    private val countryCodes = if (countryKey == AdzunaCountries.ALL) {
        AdzunaCountries.adzunaMarketCodes
    } else {
        listOf(countryKey)
    }
    private val resultsPerPage = resultsPerPage.coerceIn(1, 100)

    override fun cacheKey(query: String): String =
        "$name:$countryKey:${normalizeQuery(query).lowercase(Locale.ROOT)}"

    override fun fetch(query: String, pageLimit: Int): List<SearchResultItem> {
        val normalized = normalizeQuery(query)
        if (normalized.isEmpty()) {
            throw SearchProviderError("Adzuna requires a search query.")
        }
        val results = mutableListOf<SearchResultItem>()
        var lastError: SearchProviderError? = null
        var succeededMarkets = 0
        for (countryCode in countryCodes) {
            try {
                results.addAll(fetchMarket(countryCode, normalized))
                succeededMarkets += 1
            } catch (error: SearchProviderError) {
                lastError = error
            }
        }
        if (succeededMarkets == 0 && lastError != null) throw lastError
        return results
    }

    private fun fetchMarket(
        countryCode: String,
        normalizedQuery: String,
    ): List<SearchResultItem> {
        val url = "https://api.adzuna.com/v1/api/jobs/$countryCode/search/1"
        val payload = ProviderHttp.getJson(
            name,
            url,
            mapOf(
                "app_id" to appId,
                "app_key" to appKey,
                "results_per_page" to resultsPerPage.toString(),
                "what" to normalizedQuery,
                "content-type" to "application/json",
            ),
        )
        val objectPayload = payload as? JsonObject
            ?: throw SearchProviderError("Adzuna returned an unrecognized format.")
        val jobs = objectPayload.array("results")
            ?: throw SearchProviderError("Adzuna returned an unrecognized format.")
        val results = mutableListOf<SearchResultItem>()
        for (element in jobs) {
            val job = element as? JsonObject ?: continue
            val company = job.obj("company")?.string("display_name") ?: ""
            val location = job.obj("location")?.string("display_name") ?: ""
            val jobUrl = validJobUrl(job["redirect_url"])
            val title = cleanText(job.string("title"), 300)
            val description = cleanText(job.string("description"))
            val remoteText = "$location $title $description".lowercase(Locale.ROOT)
            val contractType = job.string("contract_type").orEmpty()
            val contractTime = job.string("contract_time").orEmpty()
            val result = SearchResultItem(
                source = name,
                sourceId = job.primitiveText("id").ifBlank { jobUrl },
                title = title,
                company = cleanText(company, 300),
                location = cleanText(location, 500),
                description = description,
                url = jobUrl,
                publishedAt = job.primitiveText("created"),
                remote = "remote" in remoteText,
                tags = emptyList(),
                employmentType = cleanText(
                    contractType.ifBlank { contractTime },
                    100,
                ),
                applicationUrl = jobUrl,
            )
            if (resultIsValid(result)) results.add(result)
        }
        return results
    }
}
