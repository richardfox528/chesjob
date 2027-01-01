package com.rich.chester_app.backend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendConfigTest {
    @Test
    fun defaultsMatchStoredConfiguration() {
        val environment = BackendEnvironment().normalized()
        assertEquals("qwen/qwen3.8-27b", environment.groqModelPrimary)
        assertEquals("openai/gpt-oss-20b", environment.groqModelFallback)
        assertEquals(800, environment.aiMaxTokens)
        assertEquals(0.3, environment.aiTemperature, 0.0001)
        assertEquals("smtp.gmail.com", environment.smtpHost)
        assertEquals(465, environment.smtpPort)
        assertEquals(50, environment.maxEmailsPerDay)
        assertEquals(2, environment.maxEmailsPerMinute)
        assertEquals("all", environment.adzunaCountry)
        assertEquals(6, environment.jobSearchCacheHours)
        assertEquals(2, environment.jobSearchMaxPages)
        assertEquals(40, environment.jobSearchMaxResults)
        assertEquals(30, environment.jobSearchMaxAgeDays)
        assertTrue(environment.jobSearchRemoteOnly)
        assertTrue(environment.jobSearchExcludeExplicitEnglish)
        assertFalse(environment.jobSearchSchedulerEnabled)
        assertEquals(6, environment.jobSearchIntervalHours)
        assertFalse(environment.adzunaConfigured)
    }

    @Test
    fun adzunaRequiresBothCredentials() {
        assertFalse(BackendEnvironment(adzunaAppId = "id").adzunaConfigured)
        assertTrue(
            BackendEnvironment(adzunaAppId = "id", adzunaAppKey = "key").adzunaConfigured,
        )
    }

    @Test
    fun enforcesFixedJobSearchSettings() {
        val environment = BackendEnvironment(
            jobSearchCacheHours = 2,
            jobSearchMaxPages = 9,
            jobSearchMaxResults = 100,
            jobSearchMaxAgeDays = 90,
            jobSearchIntervalHours = 12,
        ).normalized()
        assertEquals(BackendEnvironment.FIXED_JOB_SEARCH_CACHE_HOURS, environment.jobSearchCacheHours)
        assertEquals(BackendEnvironment.FIXED_JOB_SEARCH_MAX_PAGES, environment.jobSearchMaxPages)
        assertEquals(
            BackendEnvironment.FIXED_JOB_SEARCH_MAX_RESULTS,
            environment.jobSearchMaxResults,
        )
        assertEquals(
            BackendEnvironment.FIXED_JOB_SEARCH_MAX_AGE_DAYS,
            environment.jobSearchMaxAgeDays,
        )
        assertEquals(
            BackendEnvironment.FIXED_JOB_SEARCH_INTERVAL_HOURS,
            environment.jobSearchIntervalHours,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidAdzunaCountry() {
        BackendEnvironment(adzunaCountry = "mex").normalized()
    }

    @Test
    fun acceptsAdzunaCountryCodeOrFullName() {
        assertEquals(
            "mx",
            BackendEnvironment(adzunaCountry = "México").normalized().adzunaCountry,
        )
        assertEquals(
            "cr",
            BackendEnvironment(adzunaCountry = "Costa Rica").normalized().adzunaCountry,
        )
        assertEquals(
            "us",
            BackendEnvironment(adzunaCountry = "United States").normalized().adzunaCountry,
        )
        assertEquals(
            "ar",
            BackendEnvironment(adzunaCountry = "AR").normalized().adzunaCountry,
        )
    }

    @Test
    fun listsAmericasCountriesFromCanadaToArgentina() {
        val countries = AdzunaCountries.allAmericas
        assertEquals("ca", countries.first().code)
        assertEquals("ar", countries.last().code)
        assertEquals(countries.size, countries.map { it.code }.distinct().size)
        assertEquals(countries.size, countries.map { it.nameEnglish }.distinct().size)
        assertEquals(countries.size, countries.map { it.nameSpanish }.distinct().size)
        assertEquals("México", AdzunaCountries.resolve("mx")?.nameSpanish)
        assertEquals("Mexico", AdzunaCountries.resolve("México")?.nameEnglish)
    }

    @Test
    fun listsOnlyPrincipalCountriesForTheSelector() {
        val codes = AdzunaCountries.principalCountries.map { it.code }.toSet()
        assertTrue("ca" in codes)
        assertTrue("us" in codes)
        assertTrue("mx" in codes)
        assertTrue("ar" in codes)
        assertFalse("cu" in codes)
        assertFalse("ht" in codes)
        assertFalse("jm" in codes)
        assertEquals(
            "all",
            BackendEnvironment(adzunaCountry = "Todos").normalized().adzunaCountry,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidTemperature() {
        BackendEnvironment(aiTemperature = 3.0).normalized()
    }
}
