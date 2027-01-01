package com.rich.chester_app.backend

fun LocalBackendEngine.createEmailDraft(jobId: String): EmailDraftResult {
    val provider = provider()
    val [vacancy, repository] = getEmailVacancy(jobId)
    if (vacancy.email.orEmpty().trim().isEmpty()) {
        throw BackendApiException(422, "The vacancy has no published contact email.")
    }
    if (jobId in sendGuard().statuses()) {
        throw BackendApiException(409, "This vacancy already has a recorded email attempt.")
    }
    val selection = try {
        cvSelection.resolveOrSelectCv(provider, vacancy)
    } catch (exception: CvSelectionError) {
        throw IllegalArgumentException(exception.message, exception)
    }
    val updatedVacancy = vacancy.copy(
        selectedCvId = selection.cvId,
        selectedCvFilename = selection.filename,
        selectedCvReason = selection.reason,
        selectedCvConfidence = selection.confidence,
    )
    Validator.validateVacancy(updatedVacancy, roleRegistry)
    val draft = provider.createDraft(updatedVacancy)
    repository.saveEmailDraft(jobId, subject = draft.subject, body = draft.body)
    return EmailDraftResult(
        jobId = vacancy.id,
        recipient = vacancy.email.orEmpty(),
        cvFilename = selection.filename,
        subject = draft.subject,
        body = draft.body,
        cvId = selection.cvId,
        selectedCvReason = selection.reason,
        selectedCvConfidence = selection.confidence,
    )
}

fun LocalBackendEngine.sendEmail(
    jobId: String,
    confirmation: String,
    subject: String,
    body: String,
    cvId: String?,
    cvFilename: String?,
    cvPdf: ByteArray,
) {
    if (confirmation != "SEND $jobId") {
        throw BackendApiException(
            400,
            "Explicit confirmation for this vacancy is required.",
        )
    }
    try {
        settings.requireEmailCredentials()
    } catch (_: IllegalArgumentException) {
        throw BackendApiException(
            503,
            "Email delivery is not configured on the server.",
        )
    }
    var [vacancy, repository] = getEmailVacancy(jobId)
    if (vacancy.email.orEmpty().trim().isEmpty()) {
        throw BackendApiException(422, "The vacancy has no published contact email.")
    }
    if (body.trim().isEmpty()) {
        throw BackendApiException(422, "The email message cannot be blank.")
    }
    var resolvedCvFilename = cvFilename.orEmpty().trim()
    val resolvedCvId = cvId?.trim().orEmpty()
    if (resolvedCvId.isNotEmpty()) {
        val metadata = cvLibrary.getMetadata(resolvedCvId)
            ?: throw BackendApiException(404, "CV was not found.")
        val metadataFilename = metadata.filename
        if (metadataFilename.isNotEmpty()) resolvedCvFilename = metadataFilename
        if (resolvedCvId == vacancy.selectedCvId && vacancy.selectedCvFilename.isNotEmpty()) {
            vacancy = vacancy.copy(
                selectedCvFilename = metadataFilename.ifEmpty {
                    vacancy.selectedCvFilename
                },
            )
        } else {
            repository.saveCvSelection(
                jobId,
                cvId = resolvedCvId,
                cvFilename = metadataFilename,
                reason = "Manually selected by the user",
                confidence = null,
            )
            vacancy = vacancy.copy(
                selectedCvId = resolvedCvId,
                selectedCvFilename = metadataFilename,
                selectedCvReason = "Manually selected by the user",
                selectedCvConfidence = null,
            )
        }
    }
    if (resolvedCvFilename.isEmpty()) resolvedCvFilename = vacancy.selectedCvFilename
    if (cvPdf.isEmpty()) {
        throw BackendApiException(
            422,
            "A validated CV PDF must be included in the send request.",
        )
    }
    val emailService = EmailService(
        SmtpEmailProvider(
            username = settings.gmailUser,
            appPassword = settings.gmailAppPassword,
            host = settings.smtpHost,
            port = settings.smtpPort,
            timeoutSeconds = settings.smtpTimeoutSeconds,
        ),
    )
    val attachment = try {
        Validator.validateSubject(subject)
        emailService.validateAttachment(
            resolvedCvFilename.ifEmpty { "CV.pdf" },
            cvPdf,
        )
    } catch (_: IllegalArgumentException) {
        throw BackendApiException(
            422,
            "The recipient, subject, or CV attachment is invalid.",
        )
    }

    val guard = sendGuard()
    try {
        guard.reserve(jobId)
    } catch (exception: ReservationException) {
        val message = exception.message.orEmpty()
        val status = if ("limit" in message) 429 else 409
        throw BackendApiException(status, message)
    } catch (_: Exception) {
        throw BackendApiException(
            503,
            "Email delivery is unavailable because attempt storage failed.",
        )
    }

    try {
        emailService.sendApplication(
            vacancy,
            EmailDraft(subject = subject, body = body),
            attachment.first,
            attachment.second,
        )
    } catch (_: Exception) {
        try {
            guard.complete(jobId, sent = false)
        } catch (_: Exception) {
            // The failed attempt cannot be finalized; the reservation remains recorded.
        }
        throw BackendApiException(
            502,
            "Email delivery failed. This attempt is recorded and will not be " +
                "retried automatically.",
        )
    }

    try {
        guard.complete(jobId, sent = true)
    } catch (_: Exception) {
        throw BackendApiException(
            503,
            "Email was sent, but its attempt status could not be saved.",
        )
    }
    val markedSent = try {
        repository.markEmailSent(jobId)
    } catch (_: Exception) {
        false
    }
    if (!markedSent) {
        throw BackendApiException(
            503,
            "Email was sent, but its vacancy status could not be updated. Do not retry.",
        )
    }
}
