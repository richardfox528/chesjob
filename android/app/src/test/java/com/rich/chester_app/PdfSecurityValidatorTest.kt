package com.rich.chester_app

import com.rich.chester_app.data.PdfSecurityValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfSecurityValidatorTest {
    private val validPdf =
        "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF\n".toByteArray()

    @Test
    fun acceptsPlainPdf() {
        assertTrue(PdfSecurityValidator.isValid(validPdf))
    }

    @Test
    fun rejectsNonPdfAndIncompleteFiles() {
        assertFalse(PdfSecurityValidator.isValid(ByteArray(0)))
        assertFalse(
            PdfSecurityValidator.isValid(
                "<html><script>alert(1)</script></html>".toByteArray(),
            ),
        )
        assertFalse(
            PdfSecurityValidator.isValid(
                "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\n".toByteArray(),
            ),
        )
        assertFalse(
            PdfSecurityValidator.isValid(
                ("%PDF-1.4\n%%EOF\n" + "x".repeat(2000)).toByteArray(),
            ),
        )
    }

    @Test
    fun rejectsActiveContentAndEncryption() {
        val blockedTokens = listOf(
            "/OpenAction 1 0 R",
            "/AA << /O 1 0 R >>",
            "/JavaScript",
            "/JS (alert(1))",
            "/Launch",
            "/EmbeddedFile",
            "/Filespec",
            "/XFA",
            "/Encrypt 1 0 R",
            "/#4A#53 (alert(1))",
        )
        blockedTokens.forEach { token ->
            val payload =
                "%PDF-1.4\n1 0 obj\n<< $token >>\nendobj\n%%EOF\n".toByteArray()
            assertFalse(token, PdfSecurityValidator.isValid(payload))
        }
    }
}
