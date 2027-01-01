package com.rich.chester_app

import com.rich.chester_app.data.CvLanguageDetector
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.DeviceCvRepository
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.hasUsableCvForVacancy
import com.rich.chester_app.data.usableCvsForVacancy
import com.rich.chester_app.ui.screens.groupCvsByRoleAndLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CvImportHelpersTest {
    @Test
    fun detectsLanguageFromFilenameTokens() {
        assertEquals("en", CvLanguageDetector.detectFromFilename("CV_fullstack_en.pdf"))
        assertEquals("es", CvLanguageDetector.detectFromFilename("curriculum_ES.pdf"))
        assertEquals("en", CvLanguageDetector.detectFromFilename("Richard_English.pdf"))
        assertNull(CvLanguageDetector.detectFromFilename("backend_cv.pdf"))
        assertNull(CvLanguageDetector.detectFromFilename("example.pdf"))
    }

    @Test
    fun detectsLanguageFromTextSignals() {
        assertEquals(
            "es",
            CvLanguageDetector.detectFromText(
                "Desarrollador con experiencia en gestión de proyectos y formación",
            ),
        )
        assertEquals(
            "en",
            CvLanguageDetector.detectFromText(
                "Software engineer with experience building projects and skills",
            ),
        )
        assertNull(CvLanguageDetector.detectFromText("Kotlin Python SQL"))
    }

    @Test
    fun createsUniqueFilenamesForSameRoleAndLanguage() {
        val existing = listOf(
            baseCv(cvId = "cv-a", filename = "CV_fullstack_es.pdf"),
        )
        assertEquals(
            "CV_fullstack_es.pdf",
            DeviceCvRepository.uniqueFilename(
                baseFilename = "CV_fullstack_es.pdf",
                cvId = "cv-a",
                existingRecords = existing,
            ),
        )
        assertEquals(
            "CV_fullstack_es_2.pdf",
            DeviceCvRepository.uniqueFilename(
                baseFilename = "CV_fullstack_es.pdf",
                cvId = "cv-b",
                existingRecords = existing,
            ),
        )
    }

    @Test
    fun groupsCvsByRoleAndLanguage() {
        val roles = listOf(
            RoleDefinition(
                id = "backend",
                displayNameEs = "Backend",
                displayNameEn = "Backend",
                profession = "Backend",
                category = "technology",
                searchQuery = "Backend",
                keywords = emptyList(),
                aliases = emptyList(),
                custom = false,
            ),
            RoleDefinition(
                id = "fullstack",
                displayNameEs = "Full stack",
                displayNameEn = "Full stack",
                profession = "Full stack",
                category = "technology",
                searchQuery = "Full stack",
                keywords = emptyList(),
                aliases = emptyList(),
                custom = false,
            ),
        )
        val cvs = listOf(
            baseCv("cv-en", "CV_fullstack_en.pdf", role = "fullstack", language = "en"),
            baseCv("cv-es", "CV_fullstack_es.pdf", role = "fullstack", language = "es"),
            baseCv("cv-back", "CV_backend_es.pdf", role = "backend", language = "es"),
        )
        val groups = groupCvsByRoleAndLanguage(cvs, roles)
        assertEquals(listOf("backend", "fullstack"), groups.map { it.role })
        assertEquals(2, groups[1].totalCount)
        assertEquals(listOf("es", "en"), groups[1].languageGroups.map { it.language })
    }

    @Test
    fun requiresAvailableCvForVacancyRoleAndLanguage() {
        val cvs = listOf(
            baseCv("cv-en", "CV_fullstack_en.pdf", language = "en").copy(
                availableOnDevice = true,
            ),
            baseCv("cv-es-missing", "CV_fullstack_es.pdf", language = "es").copy(
                availableOnDevice = false,
            ),
        )
        assertEquals(1, cvs.usableCvsForVacancy("fullstack", "en").size)
        assertEquals(0, cvs.usableCvsForVacancy("fullstack", "es").size)
        assertEquals(0, cvs.usableCvsForVacancy("backend", "en").size)
        assertEquals(true, cvs.hasUsableCvForVacancy("fullstack", "en"))
        assertEquals(false, cvs.hasUsableCvForVacancy("fullstack", "es"))
    }

    private fun baseCv(
        cvId: String,
        filename: String,
        role: String = "fullstack",
        language: String = "es",
    ) = CvMetadata(
        cvId = cvId,
        role = role,
        language = language,
        filename = filename,
        originalFilename = filename,
        devicePath = "",
        sha256 = "",
        tags = emptyList(),
        summary = "",
    )
}
