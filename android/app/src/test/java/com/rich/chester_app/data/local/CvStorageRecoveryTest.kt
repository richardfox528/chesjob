package com.rich.chester_app.data.local

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.rich.chester_app.data.DeviceCvRepository
import com.rich.chester_app.data.DuplicateCvException
import com.rich.chester_app.data.PreparedCvPdf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CvStorageRecoveryTest {
    @Test
    fun recoversOrphanedPdfAndPersistsMetadataTimestamps() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = File(context.filesDir, "cvs")
        root.deleteRecursively()
        val roleDir = File(root, "backend").apply { mkdirs() }
        val orphan = File(roleDir, "resume.pdf")
        orphan.writeBytes(SAMPLE_PDF)
        val modifiedAt = 1_700_000_000_000L
        orphan.setLastModified(modifiedAt)
        try {
            val repository = DeviceCvRepository(context)
            val recovered = repository.list().single()
            assertTrue(recovered.availableOnDevice)
            assertEquals("backend", recovered.role)
            assertEquals("es", recovered.language)
            assertEquals(64, recovered.sha256.length)
            assertEquals(Instant.ofEpochMilli(modifiedAt).toString(), recovered.createdAt)
            assertEquals(roleDir.name, File(recovered.devicePath).parentFile?.name)
            assertTrue(File(recovered.devicePath).isFile)

            val indexText = File(root, "cv_index.json").readText()
            assertTrue(indexText.contains("\"created_at\""))
            assertTrue(indexText.contains("\"updated_at\""))

            val duplicateLanguage = runCatching {
                repository.importPrepared(
                    prepared = PreparedCvPdf("b".repeat(64), SAMPLE_PDF),
                    uri = Uri.parse("content://test/cv.pdf"),
                    role = "backend",
                    language = "es",
                    tags = emptyList(),
                    summary = "Duplicate language",
                )
            }
            assertTrue(duplicateLanguage.exceptionOrNull() is DuplicateCvException)

            val duplicateChecksum = runCatching {
                repository.importPrepared(
                    prepared = PreparedCvPdf(recovered.sha256, SAMPLE_PDF),
                    uri = Uri.parse("content://test/cv.pdf"),
                    role = "backend",
                    language = "en",
                    tags = emptyList(),
                    summary = "Duplicate checksum",
                )
            }
            assertTrue(duplicateChecksum.exceptionOrNull() is DuplicateCvException)

            val reloaded = DeviceCvRepository(context).list().single()
            assertEquals(recovered.cvId, reloaded.cvId)
            assertEquals(recovered.sha256, reloaded.sha256)
            assertEquals(recovered.createdAt, reloaded.createdAt)
            assertTrue(reloaded.availableOnDevice)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rebuildsMissingOrCorruptIndexFromStoredPdfs() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = File(context.filesDir, "cvs")
        root.deleteRecursively()
        root.mkdirs()
        val orphan = File(root, "CV_Backend_English.pdf")
        orphan.writeBytes(SAMPLE_PDF)
        val corrupted = File(root, "cv_index.json")
        corrupted.writeText("{not valid json")
        try {
            val recovered = DeviceCvRepository(context).list().single()
            assertTrue(recovered.availableOnDevice)
            assertEquals("en", recovered.language)
            assertTrue(recovered.sha256.isNotBlank())
            assertTrue(
                root.listFiles()?.any { it.name.startsWith("cv_index.json.corrupt-") } == true,
            )
            assertTrue(File(root, "cv_index.json").isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    companion object {
        private val SAMPLE_PDF = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".toByteArray()
    }
}
