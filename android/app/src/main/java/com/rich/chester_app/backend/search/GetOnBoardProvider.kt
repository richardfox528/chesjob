package com.rich.chester_app.backend.search

import com.rich.chester_app.backend.SearchResultItem
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class GetOnBoardProvider : SearchProvider {
    override val name = "getonbrd"
    private val endpoint = "https://getonbrd.com/jobs/feed.xml"

    override fun cacheKey(query: String): String = name

    override fun fetch(query: String, pageLimit: Int): List<SearchResultItem> {
        val payload = ProviderHttp.getText(
            name,
            endpoint,
            headers = mapOf("Accept" to "application/xml"),
        )
        val root = try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                setFeatureSafely("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeatureSafely("http://xml.org/sax/features/external-general-entities", false)
                setFeatureSafely("http://xml.org/sax/features/external-parameter-entities", false)
            }
            factory.newDocumentBuilder()
                .parse(InputSource(StringReader(payload)))
                .documentElement
        } catch (_: Exception) {
            throw SearchProviderError("Get on Board returned invalid XML.")
        }
        if (root.tagName != "source") {
            throw SearchProviderError("Get on Board returned an unrecognized format.")
        }
        val today = Instant.now().atOffset(ZoneOffset.UTC).toLocalDate()
        val results = mutableListOf<SearchResultItem>()
        val children = root.childNodes
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node.nodeType != Node.ELEMENT_NODE || node.nodeName != "job") continue
            val job = node as Element
            if (isExpired(nodeText(job, "expire"), today)) continue
            val jobUrl = validJobUrl(nodeText(job, "url"))
            val reference = nodeText(job, "referencenumber").ifBlank { nodeText(job, "id") }
            val category = cleanText(nodeText(job, "category"), 100)
            val experience = cleanText(nodeText(job, "experience"), 100)
            val result = SearchResultItem(
                source = name,
                sourceId = reference.ifBlank { jobUrl },
                title = cleanText(nodeText(job, "title"), 300),
                company = cleanText(nodeText(job, "company"), 300),
                location = location(job),
                description = cleanText(
                    nodeText(job, "description").ifBlank { nodeText(job, "content") },
                ),
                url = jobUrl,
                publishedAt = normalizeFeedDate(nodeText(job, "date")),
                remote = isRemote(
                    nodeText(job, "country"),
                    reference,
                    jobUrl,
                ),
                tags = listOf(category, experience).filter { it.isNotEmpty() },
                employmentType = cleanText(
                    nodeText(job, "jobtype").ifBlank { nodeText(job, "working_hours") },
                    100,
                ),
            )
            if (resultIsValid(result)) results.add(result)
        }
        return results
    }

    private fun DocumentBuilderFactory.setFeatureSafely(name: String, value: Boolean) {
        try {
            setFeature(name, value)
        } catch (_: Exception) {
            // Some Android XML providers do not expose every hardening feature.
        }
    }

    private fun nodeText(job: Element, tag: String): String {
        val children = job.childNodes
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node.nodeType == Node.ELEMENT_NODE && node.nodeName == tag) {
                return (node.textContent ?: "").trim()
            }
        }
        return ""
    }

    private fun normalizeFeedDate(value: String): String {
        val cleaned = value.trim()
        if (cleaned.endsWith(" UTC")) {
            return "${cleaned.dropLast(4).trim()}+00:00"
        }
        return cleaned
    }

    private fun isExpired(value: String, today: LocalDate): Boolean {
        val cleaned = value.trim()
        return cleaned.isNotEmpty() && try {
            val expire = LocalDate.parse(
                cleaned,
                DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT),
            )
            expire.isBefore(today)
        } catch (_: DateTimeParseException) {
            false
        }
    }

    private fun location(job: Element): String {
        val parts = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (tag in listOf("city", "region", "country")) {
            val value = cleanText(nodeText(job, tag), 500)
            val key = value.lowercase(Locale.ROOT)
            if (value.isNotEmpty() && key !in seen) {
                seen.add(key)
                parts.add(value)
            }
        }
        return parts.joinToString(", ").take(500)
    }

    private val remoteToken = Regex("(?:^|[^a-z0-9])remote(?:[^a-z0-9]|$)")

    private fun isRemote(vararg values: String): Boolean =
        values.any { value ->
            value.isNotEmpty() && remoteToken.containsMatchIn(value.lowercase(Locale.ROOT))
        }
}
