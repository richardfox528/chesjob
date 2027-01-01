package com.rich.chester_app

import com.rich.chester_app.data.JobApiClient
import org.junit.Assert.assertEquals
import org.junit.Test

class JobApiClientEncodingTest {
    @Test
    fun encodesPathSegmentsSafely() {
        assertEquals("job%20with%20spaces", JobApiClient.encodePathSegment("job with spaces"))
        assertEquals("a%2Fb%3Fc%23d", JobApiClient.encodePathSegment("a/b?c#d"))
        assertEquals("cv-backend-es-12345678", JobApiClient.encodePathSegment("cv-backend-es-12345678"))
    }

    @Test
    fun encodesQueryValues() {
        assertEquals("pending+review", JobApiClient.encodeQuery("pending review"))
        assertEquals("backend%2Fjava", JobApiClient.encodeQuery("backend/java"))
    }
}
