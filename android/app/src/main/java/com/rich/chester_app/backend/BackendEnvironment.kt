package com.rich.chester_app.backend

import java.util.Locale

/**
 * Runtime configuration stored in the app's encrypted backend configuration.
 * Defaults and validation rules are shared by the embedded backend services.
 */
data class BackendEnvironment(
    val groqApiKey: String = "",
    val groqModelPrimary: String = "qwen/qwen3.8-27b",
    val groqModelFallback: String = "openai/gpt-oss-20b",
    val aiMaxTokens: Int = 800,
    val aiTemperature: Double = 0.3,
    val gmailUser: String = "",
    val gmailAppPassword: String = "",
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 465,
    val smtpTimeoutSeconds: Int = 20,
    val maxEmailsPerDay: Int = 50,
    val maxEmailsPerMinute: Int = 2,
    val groqTimeoutSeconds: Int = 30,
    val adzunaAppId: String = "",
    val adzunaAppKey: String = "",
    val adzunaCountry: String = AdzunaCountries.ALL,
    val jobSearchCacheHours: Int = FIXED_JOB_SEARCH_CACHE_HOURS,
    val jobSearchMaxPages: Int = FIXED_JOB_SEARCH_MAX_PAGES,
    val jobSearchMaxResults: Int = FIXED_JOB_SEARCH_MAX_RESULTS,
    val jobSearchMaxAgeDays: Int = FIXED_JOB_SEARCH_MAX_AGE_DAYS,
    val jobSearchRemoteOnly: Boolean = true,
    val jobSearchExcludeExplicitEnglish: Boolean = true,
    val jobSearchSchedulerEnabled: Boolean = false,
    val jobSearchIntervalHours: Int = FIXED_JOB_SEARCH_INTERVAL_HOURS,
) {
    val adzunaConfigured: Boolean
        get() = adzunaAppId.isNotBlank() && adzunaAppKey.isNotBlank()

    fun normalized(): BackendEnvironment = copy(
        groqApiKey = groqApiKey.trim(),
        groqModelPrimary = groqModelPrimary.trim(),
        groqModelFallback = groqModelFallback.trim(),
        gmailUser = gmailUser.trim(),
        gmailAppPassword = gmailAppPassword.replace(" ", ""),
        smtpHost = smtpHost.trim(),
        adzunaAppId = adzunaAppId.trim(),
        adzunaAppKey = adzunaAppKey.trim(),
        adzunaCountry = when {
            AdzunaCountries.isAll(adzunaCountry) -> AdzunaCountries.ALL
            else -> AdzunaCountries.resolve(adzunaCountry)?.code
                ?: adzunaCountry.trim().lowercase(Locale.ROOT)
        },
        jobSearchCacheHours = FIXED_JOB_SEARCH_CACHE_HOURS,
        jobSearchMaxPages = FIXED_JOB_SEARCH_MAX_PAGES,
        jobSearchMaxResults = FIXED_JOB_SEARCH_MAX_RESULTS,
        jobSearchMaxAgeDays = FIXED_JOB_SEARCH_MAX_AGE_DAYS,
        jobSearchIntervalHours = FIXED_JOB_SEARCH_INTERVAL_HOURS,
    ).also { it.validate() }

    fun validate() {
        positive("AI_MAX_TOKENS", aiMaxTokens)
        if (!aiTemperature.isFinite() || aiTemperature < 0.0 || aiTemperature > 2.0) {
            throw IllegalArgumentException("AI_TEMPERATURE must be between 0 and 2.")
        }
        positive("SMTP_PORT", smtpPort)
        positive("SMTP_TIMEOUT_SECONDS", smtpTimeoutSeconds)
        positive("EMAILS_PER_DAY_MAX", maxEmailsPerDay)
        positive("EMAILS_PER_MINUTE_MAX", maxEmailsPerMinute)
        positive("GROQ_TIMEOUT_SECONDS", groqTimeoutSeconds)
        positive("JOB_SEARCH_CACHE_HOURS", jobSearchCacheHours)
        if (jobSearchCacheHours < 6) {
            throw IllegalArgumentException(
                "JOB_SEARCH_CACHE_HOURS must be at least 6 to avoid " +
                    "requesting Remotive too frequently.",
            )
        }
        if (jobSearchCacheHours > 24) {
            throw IllegalArgumentException(
                "JOB_SEARCH_CACHE_HOURS must be at most 24 so Get on Board " +
                    "listings refresh at least every 24 hours.",
            )
        }
        positive("JOB_SEARCH_MAX_PAGES", jobSearchMaxPages)
        positive("JOB_SEARCH_MAX_RESULTS", jobSearchMaxResults)
        positive("JOB_SEARCH_MAX_AGE_DAYS", jobSearchMaxAgeDays)
        positive("JOB_SEARCH_INTERVAL_HOURS", jobSearchIntervalHours)
        if (jobSearchIntervalHours < 6) {
            throw IllegalArgumentException(
                "JOB_SEARCH_INTERVAL_HOURS must be at least 6 to respect " +
                    "Remotive's recommended request frequency.",
            )
        }
        if (jobSearchIntervalHours > 24) {
            throw IllegalArgumentException(
                "JOB_SEARCH_INTERVAL_HOURS must be at most 24 so Get on " +
                    "Board listings refresh at least every 24 hours.",
            )
        }
        if (adzunaCountry != AdzunaCountries.ALL &&
            !Regex("[a-z]{2}").matches(adzunaCountry)
        ) {
            throw IllegalArgumentException(
                "ADZUNA_COUNTRY must be 'all', a two-letter country code, or a country name.",
            )
        }
    }

    fun requireGroqCredentials() {
        if (groqApiKey.isBlank()) {
            throw IllegalArgumentException("Set GROQ_API_KEY in the configuration.")
        }
    }

    fun requireEmailCredentials() {
        if (gmailUser.isBlank() || gmailAppPassword.isBlank()) {
            throw IllegalArgumentException(
                "Set GMAIL_USER and GMAIL_APP_PASSWORD in the configuration.",
            )
        }
    }

    private fun positive(name: String, value: Int) {
        if (value < 1) throw IllegalArgumentException("$name must be a positive integer.")
    }

    companion object {
        const val FIXED_JOB_SEARCH_CACHE_HOURS = 6
        const val FIXED_JOB_SEARCH_MAX_PAGES = 2
        const val FIXED_JOB_SEARCH_MAX_RESULTS = 40
        const val FIXED_JOB_SEARCH_MAX_AGE_DAYS = 30
        const val FIXED_JOB_SEARCH_INTERVAL_HOURS = 6
    }
}
