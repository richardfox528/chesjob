package com.rich.chester_app.data

import android.net.Uri
import kotlin.math.roundToInt

private val EMAIL_PATTERN = Regex(
    "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
)

private const val REQUIRED_FIELD_COUNT = 6

fun extractPublishedEmail(text: String): String? =
    CaptureTextExtractor.extractPublishedEmail(text)

fun containsPublishedEmail(text: String): Boolean =
    extractPublishedEmail(text) != null

data class Vacancy(
    val id: String,
    val origin: String,
    val sourceApp: String,
    val role: String,
    val company: String,
    val position: String,
    val description: String,
    val language: String,
    val email: String?,
    val subject: String,
    val jobUrl: String,
    val applicationUrl: String,
    val isSent: Boolean,
    val status: String,
    val extractionConfidence: Double?,
    val createdAt: String,
    val updatedAt: String = "",
    val publishedAt: String = "",
    val completeness: Double = 0.0,
    val missingFields: List<String> = emptyList(),
    val isComplete: Boolean = false,
    val emailValid: Boolean = false,
    val selectedCvId: String = "",
    val selectedCvFilename: String = "",
    val selectedCvReason: String = "",
    val selectedCvConfidence: Double? = null,
)

data class VacancyEdit(
    val role: String? = null,
    val company: String? = null,
    val position: String? = null,
    val description: String? = null,
    val language: String? = null,
    val email: String? = null,
    val subject: String? = null,
    val jobUrl: String? = null,
    val applicationUrl: String? = null,
    val publishedAt: String? = null,
)

data class CapturedPost(
    val text: String,
    val sourceApp: String,
    val imageUri: Uri? = null,
)

fun Vacancy.applyEdit(edit: VacancyEdit): Vacancy {
    val updated = copy(
        role = edit.role ?: role,
        company = edit.company ?: company,
        position = edit.position ?: position,
        description = edit.description ?: description,
        language = edit.language ?: language,
        email = edit.email?.trim()?.takeIf(String::isNotBlank) ?: if (edit.email != null) null else email,
        subject = edit.subject ?: subject,
        jobUrl = edit.jobUrl ?: jobUrl,
        applicationUrl = edit.applicationUrl ?: applicationUrl,
    )
    val emailValid = updated.email?.let { EMAIL_PATTERN.matches(it) } == true
    val missing = buildList {
        if (updated.role.isBlank()) add("role")
        if (updated.company.isBlank()) add("company")
        if (updated.position.isBlank()) add("position")
        if (updated.description.isBlank()) add("job_description")
        if (!emailValid) add("email")
        if (updated.language != "es" && updated.language != "en") add("language")
    }
    val completeness = ((REQUIRED_FIELD_COUNT - missing.size) /
        REQUIRED_FIELD_COUNT.toDouble() * 100).roundToInt() / 100.0
    return updated.copy(
        emailValid = emailValid,
        missingFields = missing,
        isComplete = missing.isEmpty(),
        completeness = completeness,
    )
}
