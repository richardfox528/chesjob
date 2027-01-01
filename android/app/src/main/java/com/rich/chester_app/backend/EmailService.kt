package com.rich.chester_app.backend

import com.rich.chester_app.data.PdfSecurityValidator
import com.rich.chester_app.data.Vacancy

class EmailService(private val provider: SmtpEmailProvider) {
    fun validateAttachment(filename: String, content: ByteArray): Pair<String, ByteArray> {
        val safeFilename = CvLibraryService.safePdfFilename(filename)
        if (safeFilename.isEmpty()) {
            throw IllegalArgumentException("The CV attachment filename is invalid.")
        }
        try {
            PdfSecurityValidator.validate(content)
        } catch (exception: IllegalArgumentException) {
            throw IllegalArgumentException(exception.message, exception)
        }
        return safeFilename to content.copyOf()
    }

    fun sendApplication(
        vacancy: Vacancy,
        draft: EmailDraft,
        attachmentFilename: String,
        attachmentContent: ByteArray,
    ) {
        Validator.validateEmail(vacancy.email.orEmpty())
        Validator.validateSubject(draft.subject)
        val [filename, content] = validateAttachment(attachmentFilename, attachmentContent)
        provider.send(vacancy, draft, filename, content)
    }
}
