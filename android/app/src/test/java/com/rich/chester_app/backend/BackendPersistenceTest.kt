package com.rich.chester_app.backend

import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.RoleDefinition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackendPersistenceTest {
    private val key = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        .chunked(2)
        .map { it.toInt(16).toByte() }
        .toByteArray()

    @Test
    fun reopensAllBackendDatabasesWithoutLosingEncryptedData() {
        withTemporaryDirectory { directory ->
            val vacancyFile = File(directory, "vacancies.sqlite3")
            val searchFile = File(directory, "search_results.sqlite3")
            val applicationsFile = File(directory, "applications.sqlite3")
            val cipher = AesGcmFieldCipher(key)

            val vacancyRepository = VacancyRepository(vacancyFile, cipher)
            vacancyRepository.initialize()
            val savedVacancy = vacancyRepository.saveCapture(
                sourceApp = "Chrome",
                role = "backend",
                company = "Acme",
                position = "Senior Kotlin Engineer",
                jobDescription = "Build reliable backend services",
                language = "en",
                email = "jobs@acme.test",
                subject = "Kotlin role",
                jobUrl = "https://acme.test/jobs/1",
                applicationUrl = "",
                confidence = 0.9,
                contactSource = "post",
            )
            val customRole = RoleDefinition(
                id = "custom-support",
                displayNameEs = "Soporte",
                displayNameEn = "Support",
                profession = "Technical support",
                category = "technology",
                searchQuery = "technical support",
                keywords = listOf("helpdesk"),
                aliases = listOf("soporte"),
                custom = true,
            )
            vacancyRepository.saveCustomRole(customRole)
            val cvLibrary = CvLibraryService(
                vacancyRepository,
                RoleRegistry(vacancyRepository),
            )
            cvLibrary.upsertMetadata(
                CvMetadata(
                    cvId = "cv-backend-en",
                    role = "backend",
                    language = "en",
                    filename = "CV_backend_en.pdf",
                    originalFilename = "CV_backend_en.pdf",
                    devicePath = "/storage/cvs/backend/cv-backend-en.pdf",
                    sha256 = "a".repeat(64),
                    tags = listOf("kotlin"),
                    summary = "Backend engineer",
                ),
            )

            val searchRepository = SearchRepository(searchFile, cipher)
            searchRepository.upsertJobs(
                listOf(
                    SearchResultItem(
                        source = "remotive",
                        sourceId = "job-1",
                        title = "Backend Developer",
                        company = "Globex",
                        location = "Remote",
                        description = "Kotlin APIs",
                        url = "https://globex.test/jobs/1",
                        publishedAt = "2026-01-02T03:04:05Z",
                        remote = true,
                        tags = listOf("kotlin"),
                        employmentType = "full_time",
                    ),
                ),
            )
            val jobId = searchRepository.listJobs().single().id
            searchRepository.enqueueApplicationJobs(listOf(jobId to 91), "backend", "en")
            searchRepository.saveApplicationDraft(jobId, "Application", "Application body")

            val customRepository = CustomSearchRepository(searchFile, cipher)
            val createdSearch = customRepository.create(
                CustomSearch(
                    id = "",
                    name = "Remote backend",
                    role = "backend",
                    query = "kotlin backend",
                    workplace = "remote",
                    location = "Remote",
                    employmentType = "full_time",
                    excludeEnglish = false,
                    maxResults = 40,
                    intervalHours = 6,
                    enabled = true,
                ),
            )
            customRepository.recordRun(
                searchId = createdSearch.id,
                startedAt = "2026-01-02T03:00:00Z",
                finishedAt = "2026-01-02T03:01:00Z",
                status = "ok",
                resultCount = 1,
                newCount = 1,
                error = "temporary warning",
                jobRefs = listOf(JobRef(jobId, 91, "backend")),
            )

            val sendGuard = SQLiteSendGuard(applicationsFile, 10, 5)
            sendGuard.ensureSchema()
            sendGuard.reserve(jobId)
            sendGuard.complete(jobId, sent = true)

            // Recreate every repository with a fresh cipher instance, as on a
            // new process start after an app update.
            val reopenedCipher = AesGcmFieldCipher(key)
            val reopenedVacancies = VacancyRepository(vacancyFile, reopenedCipher)
            val vacancy = reopenedVacancies.getVacancy(savedVacancy.id)
            assertNotNull(vacancy)
            assertEquals("Acme", vacancy?.company)
            assertEquals("Senior Kotlin Engineer", vacancy?.position)
            assertEquals("Build reliable backend services", vacancy?.description)
            assertEquals("jobs@acme.test", vacancy?.email)
            assertEquals("backend", vacancy?.role)

            val reopenedRole = reopenedVacancies.listCustomRoles()
                .single { it.id == "custom-support" }
            assertEquals("Technical support", reopenedRole.profession)
            assertEquals(listOf("helpdesk"), reopenedRole.keywords)
            assertEquals(listOf("soporte"), reopenedRole.aliases)

            val reopenedCv = CvLibraryService(
                reopenedVacancies,
                RoleRegistry(reopenedVacancies),
            ).listMetadata().single { it.cvId == "cv-backend-en" }
            assertEquals("CV_backend_en.pdf", reopenedCv.filename)
            assertEquals("Backend engineer", reopenedCv.summary)
            assertEquals(listOf("kotlin"), reopenedCv.tags)

            val reopenedSearch = SearchRepository(searchFile, reopenedCipher)
            val reopenedJob = reopenedSearch.listJobs().single()
            assertEquals(jobId, reopenedJob.id)
            assertEquals("Backend Developer", reopenedJob.title)
            assertEquals("Kotlin APIs", reopenedJob.description)
            val queued = reopenedSearch.listApplicationQueue(jobIds = listOf(jobId)).single()
            assertEquals("backend", queued.role)
            assertEquals(91, queued.matchScore)
            assertEquals("Application", queued.draftSubject)
            assertEquals("Application body", queued.draftBody)

            val reopenedCustom = CustomSearchRepository(searchFile, reopenedCipher)
            val reopenedSearchRecord = reopenedCustom.get(createdSearch.id)
            assertNotNull(reopenedSearchRecord)
            assertEquals("Remote backend", reopenedSearchRecord?.name)
            assertEquals("kotlin backend", reopenedSearchRecord?.query)
            assertEquals("Remote", reopenedSearchRecord?.location)
            val run = reopenedCustom.listRuns(createdSearch.id).single()
            assertEquals("temporary warning", run.error)
            assertEquals(listOf(JobRef(jobId, 91, "backend")), run.jobRefs)

            val reopenedGuard = SQLiteSendGuard(applicationsFile, 10, 5)
            assertEquals(mapOf(jobId to "sent"), reopenedGuard.statuses())
        }
    }

    @Test
    fun legacyPlaintextCustomSearchesAreEncryptedOnUpgradeStartup() {
        withTemporaryDirectory { directory ->
            val searchFile = File(directory, "search_results.sqlite3")
            val cipher = AesGcmFieldCipher(key)

            // Create the full current schema first so the legacy rows only need
            // to be inserted rather than duplicating every table definition.
            CustomSearchRepository(searchFile, cipher).connect().use { }
            val raw = BackendDatabase.open(searchFile)
            raw.execSQL("DROP TABLE data_migrations")
            raw.execSQL(
                """
                INSERT INTO custom_searches (
                    id, name, role, "query", workplace, location,
                    employment_type, exclude_english, max_results,
                    interval_hours, enabled, created_at, updated_at
                ) VALUES (
                    'legacy-search', 'Legacy search', 'backend', 'legacy query',
                    'all', 'Legacy location', 'full_time', 0, 40, 6, 1,
                    '2025-01-01T00:00:00Z', '2025-01-01T00:00:00Z'
                )
                """.trimIndent(),
            )
            raw.execSQL(
                """
                INSERT INTO custom_search_runs (
                    id, search_id, started_at, finished_at, status,
                    result_count, new_count, error, results_json
                ) VALUES (
                    'legacy-run', 'legacy-search', '2025-01-01T00:00:00Z',
                    '2025-01-01T00:01:00Z', 'error', 0, 0,
                    'legacy error', '[]'
                )
                """.trimIndent(),
            )
            raw.close()

            // Startup opens the shared search database through both
            // repositories; the custom-search migration must still run even
            // though the search repository already recorded its own marker.
            SearchRepository(searchFile, cipher).connect().use { }
            CustomSearchRepository(searchFile, cipher).connect().use { }

            val verify = BackendDatabase.open(searchFile)
            val rawName = verify.rawQuery(
                "SELECT name FROM custom_searches WHERE id = 'legacy-search'",
                null,
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }
            val rawError = verify.rawQuery(
                "SELECT error FROM custom_search_runs WHERE id = 'legacy-run'",
                null,
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }
            verify.close()

            assertTrue(rawName.startsWith(CIPHERTEXT_PREFIX))
            assertEquals("Legacy search", cipher.decrypt(rawName))
            assertTrue(rawError.startsWith(CIPHERTEXT_PREFIX))
            assertEquals("legacy error", cipher.decrypt(rawError))

            val repository = CustomSearchRepository(searchFile, cipher)
            val search = repository.get("legacy-search")
            assertEquals("Legacy search", search?.name)
            assertEquals("legacy query", search?.query)
            val run = repository.listRuns("legacy-search").single()
            assertEquals("legacy error", run.error)
        }
    }

    private fun withTemporaryDirectory(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("backend-persistence-test").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
