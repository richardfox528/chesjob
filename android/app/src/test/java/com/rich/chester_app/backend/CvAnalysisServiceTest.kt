package com.rich.chester_app.backend

import com.rich.chester_app.data.CvMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CvAnalysisServiceTest {
    private val key = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        .chunked(2)
        .map { it.toInt(16).toByte() }
        .toByteArray()

    @Test
    fun detectsLanguageFromExcerptAndRejectsDuplicateChecksumsOrLanguages() {
        withService { service, cvLibrary ->
            val spanishExcerpt =
                "Desarrollador backend con experiencia en Kotlin, gestión de proyectos " +
                    "y formación. Habilidades: SQL, Docker."
            val spanish = service.analyze(
                excerpt = spanishExcerpt,
                filename = "curriculum.pdf",
                role = "backend",
                preferredLanguage = "en",
                sha256 = "a".repeat(64),
            )
            assertEquals("es", spanish.language)
            assertFalse(spanish.duplicate)
            assertTrue("Kotlin" in spanish.tags)
            assertTrue(spanish.summary.contains("español"))
            cvLibrary.upsertMetadata(
                CvMetadata(
                    cvId = "cv-backend-es",
                    role = "backend",
                    language = spanish.language,
                    filename = "CV_backend_es.pdf",
                    originalFilename = "curriculum.pdf",
                    devicePath = "/tmp/CV_backend_es.pdf",
                    sha256 = "a".repeat(64),
                    tags = spanish.tags,
                    summary = spanish.summary,
                ),
            )

            val sameFile = service.analyze(
                excerpt = spanishExcerpt,
                filename = "curriculum.pdf",
                role = "backend",
                preferredLanguage = "en",
                sha256 = "a".repeat(64),
            )
            assertTrue(sameFile.duplicate)
            assertEquals("checksum", sameFile.duplicateReason)

            val english = service.analyze(
                excerpt = "Software engineer with experience building Kotlin services and SQL APIs.",
                filename = "resume.pdf",
                role = "backend",
                preferredLanguage = "es",
                sha256 = "b".repeat(64),
            )
            assertEquals("en", english.language)
            assertFalse(english.duplicate)
            cvLibrary.upsertMetadata(
                CvMetadata(
                    cvId = "cv-backend-en",
                    role = "backend",
                    language = english.language,
                    filename = "CV_backend_en.pdf",
                    originalFilename = "resume.pdf",
                    devicePath = "/tmp/CV_backend_en.pdf",
                    sha256 = "b".repeat(64),
                    tags = english.tags,
                    summary = english.summary,
                ),
            )

            val fullstackEnglish = service.analyze(
                excerpt = "Another English CV with experience in backend development and skills.",
                filename = "resume-two.pdf",
                role = "fullstack",
                preferredLanguage = "es",
                sha256 = "c".repeat(64),
            )
            assertFalse(fullstackEnglish.duplicate)
            assertEquals("en", fullstackEnglish.language)
            cvLibrary.upsertMetadata(
                CvMetadata(
                    cvId = "cv-fullstack-en",
                    role = "fullstack",
                    language = fullstackEnglish.language,
                    filename = "CV_fullstack_en.pdf",
                    originalFilename = "resume-two.pdf",
                    devicePath = "/tmp/CV_fullstack_en.pdf",
                    sha256 = "c".repeat(64),
                    tags = fullstackEnglish.tags,
                    summary = fullstackEnglish.summary,
                ),
            )

            val duplicateFullstackEnglish = service.analyze(
                excerpt = "A second English CV for the same fullstack role and language.",
                filename = "resume-three.pdf",
                role = "fullstack",
                preferredLanguage = "es",
                sha256 = "e".repeat(64),
            )
            assertTrue(duplicateFullstackEnglish.duplicate)
            assertEquals("language", duplicateFullstackEnglish.duplicateReason)
        }
    }

    @Test
    fun backendUpsertRejectsDuplicateLanguageAndChecksumButAllowsUpdates() {
        withService { _, cvLibrary ->
            val first = CvMetadata(
                cvId = "cv-backend-es",
                role = "backend",
                language = "es",
                filename = "CV_backend_es.pdf",
                originalFilename = "CV_backend_es.pdf",
                devicePath = "/tmp/CV_backend_es.pdf",
                sha256 = "a".repeat(64),
                tags = emptyList(),
                summary = "",
            )
            cvLibrary.upsertMetadata(first)
            val updated = cvLibrary.upsertMetadata(
                first.copy(summary = "Updated summary"),
            )
            assertEquals("Updated summary", updated.summary)

            val fullstackSpanish = cvLibrary.upsertMetadata(
                first.copy(
                    cvId = "cv-fullstack-es",
                    role = "fullstack",
                    sha256 = "b".repeat(64),
                ),
            )
            assertEquals("fullstack", fullstackSpanish.role)

            val duplicateLanguage = runCatching {
                cvLibrary.upsertMetadata(
                    first.copy(
                        cvId = "cv-backend-es-two",
                        role = "backend",
                        sha256 = "c".repeat(64),
                    ),
                )
            }
            assertTrue(duplicateLanguage.isFailure)

            val duplicateChecksum = runCatching {
                cvLibrary.upsertMetadata(
                    first.copy(
                        cvId = "cv-backend-en",
                        language = "en",
                        sha256 = "a".repeat(64),
                    ),
                )
            }
            assertTrue(duplicateChecksum.isFailure)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsExcerptLongerThanAllowed() {
        withService { service, _ ->
            service.analyze(
                excerpt = "a".repeat(CV_EXCERPT_MAX_CHARS + 1),
                filename = "cv.pdf",
                role = "backend",
                preferredLanguage = "es",
                sha256 = "a".repeat(64),
            )
        }
    }

    @Test
    fun usesFilenameHintWhenExcerptIsEmpty() {
        withService { service, _ ->
            val result = service.analyze(
                excerpt = "",
                filename = "CV_backend_EN.pdf",
                role = "backend",
                preferredLanguage = "es",
                sha256 = "d".repeat(64),
            )
            assertEquals("en", result.language)
        }
    }

    private fun withService(block: (CvAnalysisService, CvLibraryService) -> Unit) {
        val directory = Files.createTempDirectory("cv-analysis-test").toFile()
        try {
            val repository = VacancyRepository(
                File(directory, "vacancies.sqlite3"),
                AesGcmFieldCipher(key),
            )
            repository.initialize()
            val roles = RoleRegistry(repository)
            val cvLibrary = CvLibraryService(repository, roles)
            val service = CvAnalysisService(
                roleRegistry = roles,
                cvLibrary = cvLibrary,
                settings = { BackendEnvironment() },
                provider = { throw AssertionError("Groq should not be called without an API key.") },
            )
            block(service, cvLibrary)
        } finally {
            directory.deleteRecursively()
        }
    }
}
