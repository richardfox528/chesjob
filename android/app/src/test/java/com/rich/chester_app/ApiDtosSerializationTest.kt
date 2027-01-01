package com.rich.chester_app

import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.api.ApplicationQueueResponseDto
import com.rich.chester_app.data.api.CvMetadataDto
import com.rich.chester_app.data.api.EmailDraftDto
import com.rich.chester_app.data.api.EmailVacancyDto
import com.rich.chester_app.data.api.ErrorResponseDto
import com.rich.chester_app.data.api.JobSearchResponseDto
import com.rich.chester_app.data.api.RoleDefinitionDto
import com.rich.chester_app.data.api.VacancyDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiDtosSerializationTest {
    private val json = JobApiClient.json

    @Test
    fun parsesVacancyDtoWithFallbackCompletenessAndUnknownKeys() {
        val raw = """
            {
                "id": "vac-1",
                "role": "backend",
                "company": "Acme",
                "position": "Kotlin Engineer",
                "job_description": "Build APIs",
                "language": "en",
                "email": "jobs@acme.com",
                "unexpected_field": 123
            }
        """.trimIndent()

        val vacancy = json.decodeFromString<VacancyDto>(raw).toDomain()

        assertEquals("vac-1", vacancy.id)
        assertTrue(vacancy.emailValid)
        assertTrue(vacancy.isComplete)
        assertEquals(1.0, vacancy.completeness, 0.001)
        assertTrue(vacancy.missingFields.isEmpty())
    }

    @Test
    fun parsesVacancyDtoWithMissingFields() {
        val raw = """
            {
                "id": "vac-2",
                "role": "backend",
                "email": "not-an-email",
                "language": "fr"
            }
        """.trimIndent()

        val vacancy = json.decodeFromString<VacancyDto>(raw).toDomain()

        assertFalse(vacancy.emailValid)
        assertFalse(vacancy.isComplete)
        assertTrue("company" in vacancy.missingFields)
        assertTrue("position" in vacancy.missingFields)
        assertTrue("email" in vacancy.missingFields)
        assertTrue("language" in vacancy.missingFields)
    }

    @Test
    fun parsesSearchResponseAndFiltersBlankTags() {
        val raw = """
            {
                "total": 1,
                "available_locations": [" Remote ", ""],
                "available_employment_types": ["Full-time"],
                "provider_status": [
                    {"provider": "remotive", "status": "updated", "received": 5, "new": 2}
                ],
                "results": [
                    {
                        "id": "job-1",
                        "source": "remotive",
                        "title": "Android Developer",
                        "company": "Corp",
                        "tags": [" kotlin ", " ", "compose"],
                        "sources": [{"source": "remotive", "url": "https://example.com", "application_url": "https://example.com/apply"}]
                    }
                ]
            }
        """.trimIndent()

        val response = json.decodeFromString<JobSearchResponseDto>(raw).toDomain()

        assertEquals(1, response.total)
        assertEquals(listOf("Remote"), response.availableLocations)
        assertEquals(listOf("kotlin", "compose"), response.results.first().tags)
        assertEquals(2, response.providerStatus.first().new)
    }

    @Test
    fun parsesEmailQueueRoleCvAndErrorDtos() {
        val emailVacancy = json.decodeFromString<EmailVacancyDto>(
            """{"id":"v1","has_contact":true,"send_status":""}""",
        ).toDomain()
        assertTrue(emailVacancy.hasContact)
        assertEquals(null, emailVacancy.sendStatus)

        val draft = json.decodeFromString<EmailDraftDto>(
            """{"job_id":"v1","recipient":"hr@co.com","selected_cv_confidence":0.85}""",
        ).toDomain()
        assertEquals("v1", draft.jobId)
        assertEquals(0.85, draft.selectedCvConfidence ?: 0.0, 0.001)

        val queue = json.decodeFromString<ApplicationQueueResponseDto>(
            """{"total":1,"items":[{"job_id":"q1","publishedAt":"2026-01-01","draft_subject":"  "}]}""",
        ).toDomain()
        assertEquals("2026-01-01", queue.items.first().publishedAt)
        assertEquals(null, queue.items.first().draftSubject)

        val role = json.decodeFromString<RoleDefinitionDto>(
            """{"id":"android","display_name_en":"Android","keywords":[" kotlin ",""]}""",
        ).toDomain()
        assertEquals(listOf("kotlin"), role.keywords)

        val cv = json.decodeFromString<CvMetadataDto>(
            """{"cv_id":"cv-1","role":"backend","tags":[" java ",""]}""",
        ).toDomain()
        assertEquals(listOf("java"), cv.tags)

        val error = json.decodeFromString<ErrorResponseDto>("""{"detail":"Invalid token"}""")
        assertEquals("Invalid token", error.detail)
    }
}
