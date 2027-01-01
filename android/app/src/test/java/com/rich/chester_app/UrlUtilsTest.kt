package com.rich.chester_app

import com.rich.chester_app.data.isAllowedExternalScheme
import com.rich.chester_app.data.isAllowedWebScheme
import com.rich.chester_app.data.normalizeWebUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {
    @Test
    fun normalizesValidWebUrls() {
        assertEquals("https://example.com/jobs", normalizeWebUrl("example.com/jobs"))
        assertEquals("https://example.com/jobs", normalizeWebUrl("  https://example.com/jobs  "))
        assertEquals("http://localhost:8000/docs", normalizeWebUrl("http://localhost:8000/docs"))
    }

    @Test
    fun rejectsBlankMalformedAndUnsafeSchemes() {
        assertNull(normalizeWebUrl(""))
        assertNull(normalizeWebUrl("   "))
        assertNull(normalizeWebUrl("javascript:alert(1)"))
        assertNull(normalizeWebUrl("file:///etc/passwd"))
        assertNull(normalizeWebUrl("intent://example.com"))
        assertNull(normalizeWebUrl("https://"))
    }

    @Test
    fun checksAllowedSchemesCaseInsensitively() {
        assertTrue(isAllowedWebScheme("https"))
        assertTrue(isAllowedWebScheme("HTTP"))
        assertFalse(isAllowedWebScheme("javascript"))
        assertFalse(isAllowedWebScheme(null))

        assertTrue(isAllowedExternalScheme("mailto"))
        assertTrue(isAllowedExternalScheme("TEL"))
        assertFalse(isAllowedExternalScheme("file"))
        assertFalse(isAllowedExternalScheme("intent"))
    }
}
