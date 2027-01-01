package com.rich.chester_app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.EOFException
import java.io.IOException

class ConnectionFailuresTest {
    @Test
    fun detectsBrokenPipeAsStaleConnection() {
        assertTrue("Broken pipe".looksLikeStaleConnectionFailure())
        assertTrue(IOException("Broken pipe").isStaleConnectionFailure())
    }

    @Test
    fun detectsResetAndStreamClosureAsStaleConnections() {
        assertTrue("Connection reset by peer".looksLikeStaleConnectionFailure())
        assertTrue("unexpected end of stream".looksLikeStaleConnectionFailure())
        assertTrue("Stream was reset".looksLikeStaleConnectionFailure())
        assertTrue(EOFException("end of stream").isStaleConnectionFailure())
    }

    @Test
    fun ignoresHttpAndTimeoutErrors() {
        assertFalse(
            "The backend returned HTTP 401: Unauthorized"
                .looksLikeStaleConnectionFailure(),
        )
        assertFalse(IOException("Request timed out").isStaleConnectionFailure())
        assertFalse("Connection refused".looksLikeStaleConnectionFailure())
    }
}
