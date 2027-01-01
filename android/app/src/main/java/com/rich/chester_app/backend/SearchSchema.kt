package com.rich.chester_app.backend

import android.database.Cursor
import org.json.JSONArray
import java.security.MessageDigest
import java.util.Locale

object SearchSchema {
    val statements = listOf(
        """
        CREATE TABLE IF NOT EXISTS search_jobs (
            id TEXT PRIMARY KEY,
            fingerprint TEXT NOT NULL UNIQUE,
            title TEXT NOT NULL,
            company TEXT NOT NULL,
            location TEXT NOT NULL,
            description TEXT NOT NULL,
            url TEXT NOT NULL,
            published_at TEXT NOT NULL,
            remote INTEGER NOT NULL,
            tags_json TEXT NOT NULL,
            employment_type TEXT NOT NULL,
            sources_json TEXT NOT NULL,
            first_seen TEXT NOT NULL,
            last_seen TEXT NOT NULL
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS provider_runs (
            provider_key TEXT PRIMARY KEY,
            last_attempt REAL NOT NULL,
            last_success REAL,
            last_error TEXT
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS application_queue (
            job_id TEXT PRIMARY KEY,
            role TEXT NOT NULL,
            language TEXT NOT NULL CHECK(language IN ('es', 'en')),
            match_score INTEGER NOT NULL,
            status TEXT NOT NULL CHECK(
                status IN ('pending_review', 'applied', 'dismissed')
            ),
            draft_subject TEXT,
            draft_body TEXT,
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL,
            FOREIGN KEY(job_id) REFERENCES search_jobs(id)
        )
        """,
    )

    fun normalized(value: String): String {
        val decomposed = java.text.Normalizer.normalize(
            value.lowercase(Locale.ROOT),
            java.text.Normalizer.Form.NFKD,
        )
        val ascii = decomposed.replace(Regex("\\p{M}+"), "")
        return ascii.replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    fun fingerprint(job: SearchResultItem): String {
        var identity = listOf(job.company, job.title, job.location)
            .joinToString("|") { normalized(it) }
        if (identity.trim('|').isEmpty()) identity = normalized(job.url)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun rowToSearchJob(cursor: Cursor, cipher: FieldCipher): SearchJobRow {
        fun text(column: String): String {
            val raw = cursor.stringOrNull(column)
            return if (raw.isNullOrEmpty()) "" else cipher.decrypt(raw)
        }
        val sources = parseSources(text("sources_json"))
        val applicationUrl = sources.firstOrNull { !it.applicationUrl.isNullOrBlank() }
            ?.applicationUrl.orEmpty()
        val url = text("url")
        return SearchJobRow(
            id = cursor.stringOrNull("id").orEmpty(),
            source = sources.firstOrNull()?.source.orEmpty(),
            title = text("title"),
            company = text("company"),
            location = text("location"),
            description = text("description"),
            url = url,
            applicationUrl = applicationUrl,
            applicationRoute = classifyApplicationRoute(applicationUrl, url),
            publishedAt = cursor.stringOrNull("published_at").orEmpty(),
            remote = cursor.bool("remote"),
            tags = parseTags(text("tags_json")),
            employmentType = cursor.stringOrNull("employment_type").orEmpty(),
            sources = sources,
            firstSeen = cursor.stringOrNull("first_seen").orEmpty(),
            lastSeen = cursor.stringOrNull("last_seen").orEmpty(),
        )
    }

    fun parseSources(raw: String): List<SourceReference> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val source = item.optString("source", "")
                    val url = item.optString("url", "")
                    val appUrl = item.optString("application_url", "")
                        .takeIf { it.isNotBlank() }
                    add(SourceReference(source, url, appUrl))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseTags(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val value = array.optString(index, "").trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
