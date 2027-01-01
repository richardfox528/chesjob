package com.rich.chester_app.backend

import android.database.sqlite.SQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchRepositoryTest {
    private val key = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        .chunked(2)
        .map { it.toInt(16).toByte() }
        .toByteArray()

    @Test
    fun upsertsEncryptsAndMergesSearchJobs() {
        withTemporaryDirectory { directory ->
            val file = File(directory, "search_results.sqlite3")
            val cipher = AesGcmFieldCipher(key)
            val repository = SearchRepository(file, cipher)
            val job = SearchResultItem(
                source = "remotive",
                sourceId = "1",
                title = "Backend Developer",
                company = "Acme",
                location = "Remote",
                description = "Build Kotlin backend services",
                url = "https://example.com/jobs/1",
                publishedAt = "2026-01-02T03:04:05+00:00",
                remote = true,
                tags = listOf("kotlin"),
                employmentType = "full_time",
                applicationUrl = "https://example.com/apply/1",
            )

            assertEquals(1, repository.upsertJobs(listOf(job)))
            val duplicate = job.copy(
                source = "arbeitnow",
                sourceId = "2",
                url = "https://example.com/jobs/2",
                applicationUrl = "",
                tags = listOf("remote"),
                publishedAt = "2026-01-03T00:00:00Z",
            )
            assertEquals(0, repository.upsertJobs(listOf(duplicate)))

            val jobs = repository.listJobs()
            assertEquals(1, jobs.size)
            val stored = jobs.single()
            assertEquals(job.source, stored.source)
            assertEquals(job.title, stored.title)
            assertEquals(job.description, stored.description)
            assertEquals(job.applicationUrl, stored.applicationUrl)
            assertEquals("external_application_link", stored.applicationRoute)
            assertEquals(listOf("kotlin", "remote"), stored.tags)
            assertEquals(2, stored.sources.size)
            assertEquals("remotive", stored.sources[0].source)
            assertEquals("arbeitnow", stored.sources[1].source)
            assertEquals("2026-01-02T03:04:05Z", stored.publishedAt)
            assertEquals("2026-01-02T03:04:05Z", repository.getJobsByIds(listOf(stored.id)).single().publishedAt)
            assertTrue(repository.getJobsByIds(listOf("missing")).isEmpty())

            val rawTitle = rawValue(file, "search_jobs", "title")
            assertTrue(rawTitle.startsWith(CIPHERTEXT_PREFIX))
            assertFalse(rawTitle.contains("Backend Developer"))
            assertEquals("Backend Developer", cipher.decrypt(rawTitle))
        }
    }

    @Test
    fun encryptsQueueDraftsAndUpdatesStatus() {
        withTemporaryDirectory { directory ->
            val file = File(directory, "search_results.sqlite3")
            val cipher = AesGcmFieldCipher(key)
            val repository = SearchRepository(file, cipher)
            val job = SearchResultItem(
                source = "remotive",
                sourceId = "1",
                title = "Data Analyst",
                company = "Globex",
                location = "Mexico City",
                description = "Analyze public datasets",
                url = "https://example.com/jobs/1",
                publishedAt = "2026-01-02T03:04:05Z",
                tags = listOf("sql"),
                employmentType = "full_time",
            )
            repository.upsertJobs(listOf(job))
            val jobId = repository.listJobs().single().id

            repository.enqueueApplicationJobs(listOf(jobId to 87), "data", "es")
            val pending = repository.listApplicationQueue(status = "pending_review").single()
            assertEquals(jobId, pending.jobId)
            assertEquals("data", pending.role)
            assertEquals(87, pending.matchScore)
            assertEquals("Data Analyst", pending.title)
            assertNull(pending.draftSubject)
            assertNull(pending.draftBody)

            repository.saveApplicationDraft(jobId, "Application subject", "Application body")
            val drafted = repository.listApplicationQueue(jobIds = listOf(jobId)).single()
            assertEquals("Application subject", drafted.draftSubject)
            assertEquals("Application body", drafted.draftBody)
            assertTrue(
                rawValue(file, "application_queue", "draft_subject")
                    .startsWith(CIPHERTEXT_PREFIX),
            )
            assertTrue(
                rawValue(file, "application_queue", "draft_body")
                    .startsWith(CIPHERTEXT_PREFIX),
            )

            repository.updateApplicationStatus(jobId, "applied")
            assertTrue(repository.listApplicationQueue(status = "pending_review").isEmpty())
            assertEquals(
                "applied",
                repository.listApplicationQueue(status = "applied").single().status,
            )
            assertTrue(
                runCatching {
                    repository.saveApplicationDraft(jobId, "subject", "body")
                }.exceptionOrNull() is NoSuchElementException,
            )
            assertTrue(
                runCatching {
                    repository.enqueueApplicationJobs(listOf(jobId to 1), "data", "fr")
                }.exceptionOrNull() is IllegalArgumentException,
            )
            assertTrue(
                runCatching {
                    repository.updateApplicationStatus(jobId, "pending_review")
                }.exceptionOrNull() is IllegalArgumentException,
            )
        }
    }

    @Test
    fun cachesProviderFetchesAndRecordsFailures() {
        withTemporaryDirectory { directory ->
            val repository = SearchRepository(
                File(directory, "search_results.sqlite3"),
                AesGcmFieldCipher(key),
            )
            assertTrue(repository.claimProviderFetch("remotive", 6))
            assertFalse(repository.claimProviderFetch("remotive", 6))
            repository.markProviderSuccess("remotive")
            val success = repository.providerStates().getValue("remotive")
            assertNotNull(success["last_success"])
            assertNull(success["last_error"])

            assertTrue(repository.claimProviderFetch("arbeitnow", 6))
            val longError = "provider-failure-".repeat(100)
            repository.markProviderFailure("arbeitnow", longError)
            val failure = repository.providerStates().getValue("arbeitnow")
            assertNull(failure["last_success"])
            assertEquals(500, (failure["last_error"] as String).length)
            assertFalse(repository.claimProviderFetch("arbeitnow", 6))
        }
    }

    private fun rawValue(file: File, table: String, column: String): String =
        SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY,
        ).use { database ->
            database.rawQuery("SELECT $column FROM $table LIMIT 1", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            }
        }

    private fun withTemporaryDirectory(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("search-repository-test").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }

}
