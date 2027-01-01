package com.rich.chester_app

import com.rich.chester_app.data.DeviceCvRepository
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.containsPublishedEmail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainHelpersTest {
    @Test
    fun detectsPublishedEmails() {
        assertTrue(containsPublishedEmail("Send CV to hr@example.com today"))
        assertFalse(containsPublishedEmail("Apply via the company portal"))
    }

    @Test
    fun slugifiesRolesAndCleansTags() {
        assertEquals("analisis_de_datos", DeviceCvRepository.slugifyRole("Análisis de Datos!"))
        assertEquals("general", DeviceCvRepository.slugifyRole("   "))
        assertEquals(
            listOf("kotlin", "compose"),
            DeviceCvRepository.cleanTags(listOf(" kotlin ", "", "compose", "kotlin")),
        )
    }

    @Test
    fun providesFallbackRolesWithLocalizedLabels() {
        val roles = RoleDefinition.fallbackRoles()
        assertTrue(roles.isNotEmpty())
        val dataRole = roles.first { it.id == "data-analyst" }
        assertEquals("Análisis de datos", dataRole.label("es"))
        assertEquals("Análisis de datos", dataRole.label("en"))
    }
}
