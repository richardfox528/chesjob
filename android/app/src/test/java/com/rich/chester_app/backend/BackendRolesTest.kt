package com.rich.chester_app.backend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendRolesTest {
    @Test
    fun exposesAllPredefinedRolesWithAliases() {
        assertEquals(28, PREDEFINED_ROLES.size)
        assertEquals("backend", normalizeRoleId("Backend developer"))
        assertEquals("data-analyst", normalizeRoleId("Análisis de datos"))
        assertEquals("web-frontend", normalizeRoleId("frontend"))
        assertEquals("mobile-developer", normalizeRoleId("Android Developer"))
        assertEquals("", normalizeRoleId("!!!"))
    }

    @Test
    fun resolvesRoleTermsForMatching() {
        val role = resolvePredefinedRole("backend")
        assertNotNull(role)
        assertTrue(role!!.allTerms().contains("backend developer"))
        assertTrue(role.matches("Back-End"))
        assertEquals("backend", normalizeRoleId(role.id))
    }

    @Test
    fun ranksRolesFromListingContent() {
        val backendJob = com.rich.chester_app.data.SearchJob(
            id = "1",
            source = "remotive",
            title = "Senior Backend Developer",
            company = "Acme",
            location = "Remote",
            description = "Build Kotlin APIs",
            url = "https://example.com/1",
            applicationUrl = "",
            applicationRoute = "job_listing_page",
            publishedAt = "",
            remote = true,
            tags = listOf("kotlin"),
            employmentType = "full_time",
            sources = emptyList(),
        )
        val backend = rankRolesForJob(backendJob, PREDEFINED_ROLES).firstOrNull()
        assertEquals("backend", backend?.id)

        val analyst = rankRolesForJob(
            backendJob.copy(
                title = "Data Analyst",
                description = "SQL and business intelligence reporting",
                tags = listOf("sql"),
            ),
            PREDEFINED_ROLES,
        ).firstOrNull()
        assertEquals("data-analyst", analyst?.id)
        assertTrue(
            rankRolesForJob(
                backendJob.copy(
                    title = "",
                    description = "",
                    tags = emptyList(),
                ),
                PREDEFINED_ROLES,
            ).isEmpty(),
        )
    }
}
