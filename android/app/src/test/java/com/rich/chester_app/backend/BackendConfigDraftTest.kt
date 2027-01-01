package com.rich.chester_app.backend

import com.rich.chester_app.ui.screens.BackendConfigDraft
import com.rich.chester_app.ui.screens.ConfigCheckStatus
import com.rich.chester_app.ui.screens.canSaveBackendConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendConfigDraftTest {
    @Test
    fun roundTripsDefaultsAndCustomValues() {
        val environment = BackendEnvironment(
            groqApiKey = "key",
            gmailUser = "user@example.com",
            gmailAppPassword = "app password",
            adzunaAppId = "app",
            adzunaAppKey = "secret",
            adzunaCountry = "CO",
            jobSearchSchedulerEnabled = true,
        ).normalized()
        val roundTripped = BackendConfigDraft.fromEnvironment(environment).toEnvironment()
        assertEquals(environment, roundTripped)
        assertEquals("co", roundTripped.adzunaCountry)
        assertTrue(roundTripped.jobSearchSchedulerEnabled)
    }

    @Test
    fun reportsInvalidNumericField() {
        val error = runCatching {
            BackendConfigDraft(aiMaxTokens = "0").toEnvironment()
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("AI_MAX_TOKENS"))
    }

    @Test
    fun requiresGroqAndGmailCredentialsToSave() {
        val complete = BackendConfigDraft(
            groqApiKey = "key",
            gmailUser = "user@example.com",
            gmailAppPassword = "app password",
        )
        assertTrue(complete.hasRequiredCredentials)
        assertFalse(complete.copy(groqApiKey = " ").hasRequiredCredentials)
        assertFalse(complete.copy(gmailUser = "").hasRequiredCredentials)
        assertFalse(complete.copy(gmailAppPassword = "   ").hasRequiredCredentials)
        listOf(
            complete.copy(groqApiKey = ""),
            complete.copy(gmailUser = ""),
            complete.copy(gmailAppPassword = " "),
        ).forEach { draft ->
            val error = runCatching { draft.toEnvironment() }.exceptionOrNull()
            assertTrue(error is IllegalArgumentException)
        }
    }

    @Test
    fun saveRequiresVerifiedRequiredCredentials() {
        val complete = BackendConfigDraft(
            groqApiKey = "key",
            gmailUser = "user@example.com",
            gmailAppPassword = "app password",
        )
        assertFalse(
            canSaveBackendConfig(
                complete,
                ConfigCheckStatus.IDLE,
                ConfigCheckStatus.IDLE,
                ConfigCheckStatus.IDLE,
            ),
        )
        assertTrue(
            canSaveBackendConfig(
                complete,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.IDLE,
            ),
        )
        assertFalse(
            canSaveBackendConfig(
                complete,
                ConfigCheckStatus.INVALID,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.IDLE,
            ),
        )
        assertFalse(
            canSaveBackendConfig(
                complete,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.UNREACHABLE,
                ConfigCheckStatus.IDLE,
            ),
        )
        assertFalse(
            canSaveBackendConfig(
                complete.copy(gmailUser = ""),
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.IDLE,
            ),
        )
    }

    @Test
    fun saveRequiresVerifiedAdzunaWhenConfigured() {
        val base = BackendConfigDraft(
            groqApiKey = "key",
            gmailUser = "user@example.com",
            gmailAppPassword = "app password",
        )
        val partial = base.copy(adzunaAppId = "app")
        val complete = base.copy(adzunaAppId = "app", adzunaAppKey = "secret")
        assertFalse(
            canSaveBackendConfig(
                partial,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.VALID,
            ),
        )
        assertFalse(
            canSaveBackendConfig(
                complete,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.INVALID,
            ),
        )
        assertTrue(
            canSaveBackendConfig(
                complete,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.VALID,
                ConfigCheckStatus.VALID,
            ),
        )
    }

    @Test
    fun resolvesAdzunaCountryNameToCode() {
        val complete = BackendConfigDraft(
            groqApiKey = "key",
            gmailUser = "user@example.com",
            gmailAppPassword = "app password",
            adzunaCountry = "México",
        )
        assertEquals("mx", complete.toEnvironment().adzunaCountry)
    }
}
