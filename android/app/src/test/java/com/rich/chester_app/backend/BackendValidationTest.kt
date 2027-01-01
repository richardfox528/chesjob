package com.rich.chester_app.backend

import com.rich.chester_app.backend.search.cleanText
import com.rich.chester_app.backend.search.normalizeQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackendValidationTest {
    @Test
    fun validatesAndExtractsPublishedEmails() {
        assertEquals("hr@example.com", Validator.extractPublishedEmail("Send CV to hr@example.com."))
        assertEquals(
            "jobs@example.com",
            Validator.extractPublishedEmail("Contact jobs (at) example.com"),
        )
        assertNull(Validator.extractPublishedEmail("Apply through the portal"))
    }

    @Test
    fun rejectsSubjectLineBreaks() {
        var failed = false
        try {
            Validator.validateSubject("Hello\nWorld")
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertEquals(true, failed)
    }

    @Test
    fun cleansProviderHtmlAndWhitespace() {
        val html = "<p>Hello <b>world</b></p><script>evil()</script><div>Second &amp; more</div>"
        assertEquals("Hello world Second & more", cleanText(html))
        assertEquals("backend developer", normalizeQuery("  backend   developer  "))
    }

    @Test
    fun normalizesTimestamps() {
        assertEquals("2026-01-02T03:04:05Z", normalizeUtcTimestamp("2026-01-02T03:04:05Z"))
        assertEquals("2026-01-02T03:04:05Z", normalizeUtcTimestamp(1767323045))
        assertEquals("", normalizeUtcTimestamp("not-a-date"))
    }
}
