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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeviceCvRepositoryDuplicateTest {
    @Test
    fun rejectsDuplicateLanguagePerRoleAndDuplicateChecksum() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = File(context.filesDir, "cvs")
        root.deleteRecursively()
        root.mkdirs()
        try {
            val repository = DeviceCvRepository(context)
            val uri = Uri.parse("content://test/cv.pdf")
            val pdf = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".toByteArray()
            val backendSpanish = repository.importPrepared(
                prepared = PreparedCvPdf("a".repeat(64), pdf),
                uri = uri,
                role = "backend",
                language = "es",
                tags = emptyList(),
                summary = "Spanish CV",
            )
            assertEquals("es", backendSpanish.language)
            assertTrue(File(backendSpanish.devicePath).isFile)

            val duplicateLanguage = runCatching {
                repository.importPrepared(
                    prepared = PreparedCvPdf("b".repeat(64), pdf),
                    uri = uri,
                    role = "backend",
                    language = "es",
                    tags = emptyList(),
                    summary = "Another backend Spanish CV",
                )
            }
            assertTrue(duplicateLanguage.exceptionOrNull() is DuplicateCvException)

            val fullstackSpanish = repository.importPrepared(
                prepared = PreparedCvPdf("c".repeat(64), pdf),
                uri = uri,
                role = "fullstack",
                language = "es",
                tags = emptyList(),
                summary = "Fullstack Spanish CV",
            )
            assertEquals("fullstack", fullstackSpanish.role)
            assertEquals("es", fullstackSpanish.language)

            val backendEnglish = repository.importPrepared(
                prepared = PreparedCvPdf("d".repeat(64), pdf),
                uri = uri,
                role = "backend",
                language = "en",
                tags = emptyList(),
                summary = "English CV",
            )
            assertEquals("en", backendEnglish.language)

            val fullstackEnglish = repository.importPrepared(
                prepared = PreparedCvPdf("e".repeat(64), pdf),
                uri = uri,
                role = "fullstack",
                language = "en",
                tags = emptyList(),
                summary = "Fullstack English CV",
            )
            assertEquals("en", fullstackEnglish.language)

            val duplicateChecksum = runCatching {
                repository.importPrepared(
                    prepared = PreparedCvPdf(backendSpanish.sha256, pdf),
                    uri = uri,
                    role = "backend",
                    language = "en",
                    tags = emptyList(),
                    summary = "Same file in English",
                )
            }
            assertTrue(duplicateChecksum.exceptionOrNull() is DuplicateCvException)

            assertEquals(4, repository.list().size)
        } finally {
            root.deleteRecursively()
        }
    }
}
