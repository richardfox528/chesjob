package com.rich.chester_app

import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchDraft
import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.api.CustomSearchCreateRequestDto
import com.rich.chester_app.data.api.CustomSearchDto
import com.rich.chester_app.data.api.CustomSearchRunDto
import com.rich.chester_app.data.api.CustomSearchUpdateRequestDto
import com.rich.chester_app.data.isValid
import com.rich.chester_app.data.toDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomSearchTest {
    private val json = JobApiClient.json

    @Test
    fun parsesCustomSearchDtoWithDefaultsAndUnknownFields() {
        val raw = """
            {
                "id": "search-1",
                "name": "Backend remote",
                "role": "backend",
                "query": "kotlin",
                "workplace": "remote",
                "location": "MX",
                "employment_type": "full-time",
                "exclude_english": true,
                "max_results": 25,
                "interval_hours": 4,
                "enabled": true,
                "last_run_at": "2026-12-20T10:00:00+00:00",
                "last_status": "ok",
                "last_result_count": 12,
                "last_new_count": 3,
                "unexpected": "ignored"
            }
        """.trimIndent()

        val search = json.decodeFromString<CustomSearchDto>(raw).toDomain()

        assertEquals("search-1", search.id)
        assertEquals("Backend remote", search.name)
        assertEquals("remote", search.workplace)
        assertEquals("full-time", search.employmentType)
        assertTrue(search.excludeEnglish)
        assertEquals(4, search.intervalHours)
        assertEquals("ok", search.lastStatus)
        assertEquals(12, search.lastResultCount)
        assertEquals(3, search.lastNewCount)
        assertEquals("", search.lastError)
    }

    @Test
    fun clampsOutOfRangeIntervalWhenDecoding() {
        val raw = """{"id":"s1","name":"Clamped","role":"backend","interval_hours":1}"""
        val low = json.decodeFromString<CustomSearchDto>(raw).toDomain()
        assertEquals(2, low.intervalHours)

        val high = json.decodeFromString<CustomSearchDto>(
            """{"id":"s2","name":"Clamped","role":"backend","interval_hours":12}""",
        ).toDomain()
        assertEquals(8, high.intervalHours)
    }

    @Test
    fun serializesCreateAndUpdatePayloadsWithSnakeCaseFields() {
        val search = CustomSearch(
            id = "offline-uuid",
            name = "Data jobs",
            role = "data",
            query = "sql",
            workplace = "all",
            location = "CO",
            employmentType = "contract",
            excludeEnglish = true,
            maxResults = 30,
            intervalHours = 5,
            enabled = false,
        )

        val createJson = json.encodeToString(CustomSearchCreateRequestDto.fromSearch(search))
        assertTrue(createJson.contains("\"id\":\"offline-uuid\""))
        assertTrue(createJson.contains("\"exclude_english\":true"))
        assertTrue(createJson.contains("\"max_results\":30"))
        assertTrue(createJson.contains("\"interval_hours\":5"))

        val updateJson = json.encodeToString(CustomSearchUpdateRequestDto.fromSearch(search))
        assertTrue(updateJson.contains("\"employment_type\":\"contract\""))
        assertTrue(updateJson.contains("\"enabled\":false"))

        val withoutId = json.encodeToString(
            CustomSearchCreateRequestDto.fromSearch(search.copy(id = "")),
        )
        assertFalse(withoutId.contains("\"id\""))
    }

    @Test
    fun parsesRunHistoryWithJobDetails() {
        val raw = """
            {
                "id": "run-1",
                "search_id": "search-1",
                "started_at": "2026-12-20T10:00:00+00:00",
                "finished_at": "2026-12-20T10:00:05+00:00",
                "status": "ok",
                "result_count": 1,
                "new_count": 1,
                "results": [
                    {
                        "id": "job-1",
                        "title": "Kotlin Developer",
                        "role": "backend",
                        "match_score": 87
                    }
                ]
            }
        """.trimIndent()

        val run = json.decodeFromString<CustomSearchRunDto>(raw).toDomain()

        assertEquals("search-1", run.searchId)
        assertEquals(1, run.resultCount)
        assertEquals("", run.error)
        assertEquals(1, run.results.size)
        assertEquals("backend", run.results.first().role)
        assertEquals(87, run.results.first().matchScore)
    }

    @Test
    fun validatesDraftBoundaries() {
        val base = CustomSearch(
            id = "s1",
            name = "Search",
            role = "backend",
            query = "",
            workplace = "all",
            location = "",
            employmentType = "",
            excludeEnglish = false,
            maxResults = 40,
            intervalHours = 6,
            enabled = true,
        ).toDraft()
        assertTrue(base.isValid())
        assertTrue(base.copy(intervalHours = 2).isValid())
        assertTrue(base.copy(intervalHours = 8).isValid())
        assertFalse(base.copy(intervalHours = 1).isValid())
        assertFalse(base.copy(intervalHours = 9).isValid())
        assertTrue(base.copy(maxResults = 1).isValid())
        assertTrue(base.copy(maxResults = 100).isValid())
        assertFalse(base.copy(maxResults = 0).isValid())
        assertFalse(base.copy(maxResults = 101).isValid())
        assertFalse(base.copy(name = "   ").isValid())
        assertFalse(base.copy(role = "  ").isValid())
        assertFalse(
            CustomSearchDraft(
                name = "Search",
                role = "backend",
                query = "",
                workplace = "all",
                location = "",
                employmentType = "",
                excludeEnglish = false,
                maxResults = 20,
                intervalHours = 3,
                enabled = true,
            ).copy(name = "").isValid(),
        )
    }
}
