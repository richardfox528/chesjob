package com.rich.chester_app.ui.screens

import com.rich.chester_app.backend.AdzunaCountries
import com.rich.chester_app.backend.BackendEnvironment

data class BackendConfigDraft(
    val groqApiKey: String = "",
    val groqModelPrimary: String = "qwen/qwen3.8-27b",
    val groqModelFallback: String = "openai/gpt-oss-20b",
    val aiMaxTokens: String = "800",
    val aiTemperature: String = "0.3",
    val groqTimeoutSeconds: String = "30",
    val gmailUser: String = "",
    val gmailAppPassword: String = "",
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: String = "465",
    val smtpTimeoutSeconds: String = "20",
    val maxEmailsPerDay: String = "50",
    val maxEmailsPerMinute: String = "2",
    val adzunaAppId: String = "",
    val adzunaAppKey: String = "",
    val adzunaCountry: String = AdzunaCountries.ALL,
    val jobSearchRemoteOnly: Boolean = true,
    val jobSearchExcludeExplicitEnglish: Boolean = true,
    val jobSearchSchedulerEnabled: Boolean = false,
) {
    val hasRequiredCredentials: Boolean
        get() = groqApiKey.isNotBlank() &&
            gmailUser.isNotBlank() &&
            gmailAppPassword.replace(" ", "").isNotBlank()

    val hasAnyAdzunaCredentials: Boolean
        get() = adzunaAppId.isNotBlank() || adzunaAppKey.isNotBlank()

    val hasCompleteAdzunaCredentials: Boolean
        get() = adzunaAppId.isNotBlank() && adzunaAppKey.isNotBlank()

    fun toEnvironment(): BackendEnvironment {
        val environment = BackendEnvironment(
            groqApiKey = groqApiKey.trim(),
            groqModelPrimary = groqModelPrimary.trim(),
            groqModelFallback = groqModelFallback.trim(),
            aiMaxTokens = positiveInt("AI_MAX_TOKENS", aiMaxTokens),
            aiTemperature = temperature(aiTemperature),
            gmailUser = gmailUser.trim(),
            gmailAppPassword = gmailAppPassword.replace(" ", ""),
            smtpHost = smtpHost.trim(),
            smtpPort = positiveInt("SMTP_PORT", smtpPort),
            smtpTimeoutSeconds = positiveInt("SMTP_TIMEOUT_SECONDS", smtpTimeoutSeconds),
            maxEmailsPerDay = positiveInt("EMAILS_PER_DAY_MAX", maxEmailsPerDay),
            maxEmailsPerMinute = positiveInt("EMAILS_PER_MINUTE_MAX", maxEmailsPerMinute),
            groqTimeoutSeconds = positiveInt("GROQ_TIMEOUT_SECONDS", groqTimeoutSeconds),
            adzunaAppId = adzunaAppId.trim(),
            adzunaAppKey = adzunaAppKey.trim(),
            adzunaCountry = adzunaCountry.trim().lowercase(),
            jobSearchRemoteOnly = jobSearchRemoteOnly,
            jobSearchExcludeExplicitEnglish = jobSearchExcludeExplicitEnglish,
            jobSearchSchedulerEnabled = jobSearchSchedulerEnabled,
        ).normalized()
        environment.requireGroqCredentials()
        environment.requireEmailCredentials()
        return environment
    }

    private fun positiveInt(name: String, value: String): Int {
        val parsed = value.trim().toIntOrNull()
        if (parsed == null || parsed < 1) {
            throw IllegalArgumentException("$name must be a positive integer.")
        }
        return parsed
    }

    private fun temperature(value: String): Double {
        val parsed = value.trim().toDoubleOrNull()
        if (parsed == null || !parsed.isFinite() || parsed !in 0.0..2.0) {
            throw IllegalArgumentException("AI_TEMPERATURE must be between 0 and 2.")
        }
        return parsed
    }

    companion object {
        fun fromEnvironment(environment: BackendEnvironment) = BackendConfigDraft(
            groqApiKey = environment.groqApiKey,
            groqModelPrimary = environment.groqModelPrimary,
            groqModelFallback = environment.groqModelFallback,
            aiMaxTokens = environment.aiMaxTokens.toString(),
            aiTemperature = environment.aiTemperature.toString(),
            groqTimeoutSeconds = environment.groqTimeoutSeconds.toString(),
            gmailUser = environment.gmailUser,
            gmailAppPassword = environment.gmailAppPassword,
            smtpHost = environment.smtpHost,
            smtpPort = environment.smtpPort.toString(),
            smtpTimeoutSeconds = environment.smtpTimeoutSeconds.toString(),
            maxEmailsPerDay = environment.maxEmailsPerDay.toString(),
            maxEmailsPerMinute = environment.maxEmailsPerMinute.toString(),
            adzunaAppId = environment.adzunaAppId,
            adzunaAppKey = environment.adzunaAppKey,
            adzunaCountry = environment.adzunaCountry,
            jobSearchRemoteOnly = environment.jobSearchRemoteOnly,
            jobSearchExcludeExplicitEnglish = environment.jobSearchExcludeExplicitEnglish,
            jobSearchSchedulerEnabled = environment.jobSearchSchedulerEnabled,
        )
    }
}
