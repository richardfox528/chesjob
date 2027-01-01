package com.rich.chester_app.backend

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.SearchJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ApplicationQueueServiceTest {
    private val key = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        .chunked(2)
        .map { it.toInt(16).toByte() }
        .toByteArray()

    @Test
    fun enqueuesWithNormalizedCvRoleAndReturnsFilename() {
        withRepositories { searchRepository, vacancyRepository, roleRegistry ->
            val cvLibrary = CvLibraryService(vacancyRepository, roleRegistry)
            val service = ApplicationQueueService(searchRepository, cvLibrary, roleRegistry)
            val jobId = insertJob(searchRepository, "Backend Developer", "Kotlin APIs")
            cvLibrary.upsertMetadata(
                CvMetadata(
                    cvId = "cv-backend-en",
                    role = "backend",
                    language = "en",
                    filename = "CV_backend_en.pdf",
                    originalFilename = "CV_backend_en.pdf",
                    devicePath = "/tmp/CV_backend_en.pdf",
                    sha256 = "a".repeat(64),
                    tags = emptyList(),
                    summary = "",
                ),
            )
            vacancyRepository.connect().use { database ->
                // Simulates a CV row created before role normalization existed.
                database.execSQL(
                    "UPDATE cvs SET role = ? WHERE cv_id = ?",
                    arrayOf<Any?>("Backend", "cv-backend-en"),
                )
            }
            assertEquals(setOf("backend"), service.configuredRoles("en"))
            assertEquals("CV_backend_en.pdf", service.metadataFilename("Backend", "EN"))

            val items = service.enqueue(searchResponse(jobId), "Backend", "en")
            assertEquals(1, items.size)
            assertEquals(jobId, items.single().jobId)
            assertEquals("backend", items.single().role)
            assertEquals("CV_backend_en.pdf", items.single().cvFilename)
        }
    }

    @Test
    fun storesSearchResultInReviewQueueWithoutCvMetadata() {
        withRepositories { searchRepository, vacancyRepository, roleRegistry ->
            val cvLibrary = CvLibraryService(vacancyRepository, roleRegistry)
            val service = ApplicationQueueService(searchRepository, cvLibrary, roleRegistry)
            val jobId = insertJob(searchRepository, "Backend Developer", "Kotlin APIs")
            assertTrue(service.configuredRoles("es").isEmpty())

            val result = enqueueStoredSearchJob(
                searchRepository = searchRepository,
                applicationQueue = service,
                roleRegistry = roleRegistry,
                jobId = jobId,
                requestedRole = "",
                language = "es",
                matchScore = 88,
            )
            assertEquals(1, result.items.size)
            val queued = result.items.single()
            assertEquals(jobId, queued.jobId)
            assertEquals("pending_review", queued.status)
            assertEquals("backend", queued.role)
            assertEquals(88, queued.matchScore)
            assertEquals("", queued.cvFilename)
            assertEquals(1, service.list("pending_review").size)
        }
    }

    @Test
    fun directLookupQueuesJobEvenWhenSearchFiltersWouldNotMatch() {
        withRepositories { searchRepository, vacancyRepository, roleRegistry ->
            val cvLibrary = CvLibraryService(vacancyRepository, roleRegistry)
            val service = ApplicationQueueService(searchRepository, cvLibrary, roleRegistry)
            val jobId = insertJob(searchRepository, "Frontend Developer", "React")
            searchRepository.upsertJobs(
                listOf(
                    SearchResultItem(
                        source = "remotive",
                        sourceId = "other-role",
                        title = "Warehouse Coordinator",
                        company = "Other Co",
                        location = "Madrid",
                        description = "Inventory shifts",
                        url = "https://example.com/jobs/other",
                        publishedAt = "2026-01-03T03:04:05Z",
                        remote = false,
                        tags = listOf("logistics"),
                        employmentType = "full_time",
                    ),
                ),
            )
            assertTrue(
                searchRepository.getJobsByIds(listOf(jobId)).any {
                    it.title == "Frontend Developer"
                },
            )
            val result = enqueueStoredSearchJob(
                searchRepository = searchRepository,
                applicationQueue = service,
                roleRegistry = roleRegistry,
                jobId = jobId,
                requestedRole = "web-frontend",
                language = "en",
                matchScore = 74,
            )
            assertEquals(jobId, result.items.single().jobId)
            assertEquals("web-frontend", result.items.single().role)
            assertEquals(74, result.items.single().matchScore)
        }
    }

    @Test
    fun missingStoredJobReturnsEmptyQueueResult() {
        withRepositories { searchRepository, vacancyRepository, roleRegistry ->
            val cvLibrary = CvLibraryService(vacancyRepository, roleRegistry)
            val service = ApplicationQueueService(searchRepository, cvLibrary, roleRegistry)
            val result = enqueueStoredSearchJob(
                searchRepository = searchRepository,
                applicationQueue = service,
                roleRegistry = roleRegistry,
                jobId = "missing-job",
                requestedRole = "",
                language = "en",
                matchScore = 50,
            )
            assertTrue(result.items.isEmpty())
            assertEquals(0, result.total)
        }
    }

    @Test
    fun createApplicationDraftReturnsDraftAndThrowsWhenNotFoundOrInvalidStatus() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = LocalBackendEngine(context, BackendEnvironment())
        val jobId = insertJob(engine.searchRepository, "Backend Engineer", "Kotlin and APIs")

        enqueueStoredSearchJob(
            searchRepository = engine.searchRepository,
            applicationQueue = engine.components().applicationQueue,
            roleRegistry = engine.roleRegistry,
            jobId = jobId,
            requestedRole = "",
            language = "en",
            matchScore = 80,
        )

        engine.saveApplicationDraft(jobId, "Application Subject", "Application Body")

        val result = engine.createApplicationDraft(jobId)
        assertEquals(jobId, result.jobId)
        assertEquals("Application Subject", result.subject)
        assertEquals("Application Body", result.body)

        val client = JobApiClient(context)
        val apiDraft = runBlocking { client.createApplicationDraft(jobId) }
        assertEquals(jobId, apiDraft.jobId)
        assertEquals("Application Subject", apiDraft.subject)
        assertEquals("Application Body", apiDraft.body)

        engine.updateApplicationStatus(jobId, "applied")
        try {
            engine.createApplicationDraft(jobId)
            fail("Expected BackendApiException 409")
        } catch (e: BackendApiException) {
            assertEquals(409, e.statusCode)
        }

        try {
            engine.createApplicationDraft("non-existent-id")
            fail("Expected BackendApiException 404")
        } catch (e: BackendApiException) {
            assertEquals(404, e.statusCode)
        }
    }

    private fun withRepositories(
        block: (
            SearchRepository,
            VacancyRepository,
            RoleRegistry,
        ) -> Unit,
    ) {
        val directory = Files.createTempDirectory("queue-service-test").toFile()
        try {
            val cipher = AesGcmFieldCipher(key)
            val searchRepository = SearchRepository(
                File(directory, "search_results.sqlite3"),
                cipher,
            )
            val vacancyRepository = VacancyRepository(
                File(directory, "vacancies.sqlite3"),
                cipher,
            )
            vacancyRepository.initialize()
            val roleRegistry = RoleRegistry(vacancyRepository)
            block(searchRepository, vacancyRepository, roleRegistry)
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun insertJob(
        repository: SearchRepository,
        title: String,
        description: String,
    ): String {
        repository.upsertJobs(
            listOf(
                SearchResultItem(
                    source = "remotive",
                    sourceId = title.lowercase().replace(" ", "-"),
                    title = title,
                    company = "Acme",
                    location = "Remote",
                    description = description,
                    url = "https://example.com/jobs/${title.hashCode()}",
                    publishedAt = "2026-01-02T03:04:05Z",
                    remote = true,
                    tags = listOf("kotlin"),
                    employmentType = "full_time",
                ),
            ),
        )
        return repository.listJobs().first { it.title == title }.id
    }

    private fun searchResponse(jobId: String): JobSearchResponse {
        val job = SearchJob(
            id = jobId,
            source = "remotive",
            title = "Backend Developer",
            company = "Acme",
            location = "Remote",
            description = "Kotlin APIs",
            url = "https://example.com/jobs/1",
            applicationUrl = "",
            applicationRoute = "job_listing_page",
            publishedAt = "2026-01-02T03:04:05Z",
            remote = true,
            tags = listOf("kotlin"),
            employmentType = "full_time",
            sources = emptyList(),
            role = "",
            matchScore = 90,
        )
        return JobSearchResponse(
            total = 1,
            availableLocations = listOf("Remote"),
            availableEmploymentTypes = listOf("full_time"),
            providerStatus = emptyList(),
            results = listOf(job),
        )
    }
}
