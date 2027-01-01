package com.rich.chester_app

import com.rich.chester_app.data.CvMetadata
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LegacyJsonParsingTest {
    @Test
    fun roundTripsCvMetadataJson() {
        val original = CvMetadata(
            cvId = "cv-backend-en-12345678",
            role = "backend",
            language = "en",
            filename = "CV_backend_en.pdf",
            originalFilename = "resume.pdf",
            devicePath = "/data/cvs/backend/cv-backend-en-12345678.pdf",
            sha256 = "abcdef",
            tags = listOf("kotlin", "postgres"),
            summary = "Backend engineer",
        )

        val parsed = CvMetadata.fromJson(original.toJson())

        assertEquals(original.cvId, parsed.cvId)
        assertEquals(original.role, parsed.role)
        assertEquals(original.tags, parsed.tags)
        assertEquals(original.summary, parsed.summary)
    }
}
