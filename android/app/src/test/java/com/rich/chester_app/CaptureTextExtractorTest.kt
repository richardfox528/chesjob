package com.rich.chester_app

import com.rich.chester_app.data.CaptureTextExtractor
import com.rich.chester_app.data.extractPublishedEmail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureTextExtractorTest {
    @Test
    fun extractsJobPostWithoutFeedNavigationChrome() {
        val raw = """
            Menu button: Access my profile and other navigation links
            My Profile and Communities
            Search for people, jobs, posts, and more
            Search
            Post
            messaging
            Laura Obregón Córdoba likes this
            📢 ¡Estamos buscando talento!

            Vacante: Auxiliar de Desarrollo Humano
            📍 Ubicación: Yumbo, Valle del Cauca.

            🎓 Formación académica:
            Técnico o tecnólogo en Gestión Documental, Calidad, Sistemas de Gestión, Gestión del Talento Humano, Asistencia Administrativa o carreras afines.

            💼 Experiencia laboral
            Mínimo un (1) año de experiencia en cargos o actividades relacionadas con gestión del talento humano, gestión documental, gestión de calidad o sistemas de gestión.

            Deseable experiencia en:
            Apoyo a procesos de formación, inducción, capacitación y entrenamiento.
            Gestión y control documental.
            Seguimiento y actualización de registros.
            Apoyo en procesos de auditoría y sistemas de gestión.
            Actividades administrativas relacionadas con Talento Humano.

            💰Condiciones laborales
            Salario: A convenir, de acuerdo con la experiencia laboral.
            Horario: Lunes a jueves: 7:00 a. m. a 4:45 p. m.
            Viernes: 7:00 a. m. a 4:00 p. m.
            Lugar de trabajo: Yumbo.
            📩 ¿Te interesa esta oportunidad?

            Envía tu hoja de vida al siguiente correo: luisa.quintero@darayuda.com.co
            ¡Nos encantaría conocerte y contar con tu talento!

            Si conoces a alguien que pueda estar interesado, ¡comparte esta oportunidad!
            #OfertaLaboral #Empleo #Yumbo #TalentoHumano #DesarrolloHumano
            Reaction button state: no reaction
            Comment
            Repost
            Send
            24 reactions
            Home 1 of 5
            Home
            Jobs 2 of 5
            Jobs
            Network 3 of 5
            Network
            Notifications 4 of 5, 12 new notifications available
            12
            Notifications
            More 5 of 5
            More
        """.trimIndent()

        val expected = raw
            .lineSequence()
            .drop(7)
            .takeWhile { !it.startsWith("Reaction button state") }
            .filter { it.isNotBlank() }
            .joinToString("\n")

        assertEquals(expected, CaptureTextExtractor.extractPostText(raw))
    }

    @Test
    fun rebuildsFragmentedWrappedLinesIntoSentences() {
        val raw = """
            Se
            busca
            un
            Desarrollador
            de software
            con experiencia en
            Kotlin
            y
            Android
            .
            Envía tu hoja de vida a talento@example.com
        """.trimIndent()

        assertEquals(
            "Se busca un Desarrollador de software con experiencia en Kotlin y Android.\n" +
                "Envía tu hoja de vida a talento@example.com",
            CaptureTextExtractor.extractPostText(raw),
        )
    }

    @Test
    fun joinsCapitalizedRoleNamesAfterIntroductoryFragments() {
        val raw = """
            Se
            busca
            Analista
            de datos
            con experiencia
            en SQL
            y Python.
        """.trimIndent()

        assertEquals(
            "Se busca Analista de datos con experiencia en SQL y Python.",
            CaptureTextExtractor.extractPostText(raw),
        )
    }

    @Test
    fun keepsBulletsAndPunctuationWhileJoiningWrappedItems() {
        val raw = """
            Requisitos:
            - Técnico o tecnólogo en Gestión Documental,
            Calidad o Sistemas de Gestión.
            - Mínimo
            un (1) año de experiencia.
            Envía tu CV a talento@example.com.
        """.trimIndent()

        assertEquals(
            "Requisitos:\n" +
                "- Técnico o tecnólogo en Gestión Documental, Calidad o Sistemas de Gestión.\n" +
                "- Mínimo un (1) año de experiencia.\n" +
                "Envía tu CV a talento@example.com.",
            CaptureTextExtractor.extractPostText(raw),
        )
    }

    @Test
    fun preservesParagraphBreaksFromTheOriginalPost() {
        val raw = """
            Primera línea de la oferta,

            segunda línea con el correo talento@example.com.
        """.trimIndent()

        assertEquals(
            "Primera línea de la oferta,\nsegunda línea con el correo talento@example.com.",
            CaptureTextExtractor.extractPostText(raw),
        )
    }

    @Test
    fun joinsAbbreviatedScheduleLinesWithoutDroppingPunctuation() {
        val raw = """
            Horario: Lunes a viernes de 8:00 a. m.
            a 5:00 p. m.
            Lugar de trabajo: Yumbo.
        """.trimIndent()

        assertEquals(
            "Horario: Lunes a viernes de 8:00 a. m. a 5:00 p. m.\nLugar de trabajo: Yumbo.",
            CaptureTextExtractor.extractPostText(raw),
        )
    }

    @Test
    fun extractsOnlyThePublishedEmail() {
        val text = "Envía tu hoja de vida a luisa.quintero@darayuda.com.co o visita la empresa."
        assertEquals("luisa.quintero@darayuda.com.co", extractPublishedEmail(text))
        assertNull(extractPublishedEmail("No contact address is published here."))
    }

    @Test
    fun repairsSpacesAroundOcrEmailTokens() {
        val text = "Envía tu hoja de vida a luisa.quintero @ darayuda . com.co"
        assertEquals("luisa.quintero@darayuda.com.co", extractPublishedEmail(text))
    }

    @Test
    fun repairsCommonOcrAtTokenVariants() {
        val text = "Postúlate en luisa.quintero (at) darayuda . com.co"
        assertEquals("luisa.quintero@darayuda.com.co", extractPublishedEmail(text))
    }

    @Test
    fun joinsFragmentedLinesEvenWhenFeedChromeAppearsBetweenThem() {
        val raw = """
            Buscamos
            Comment
            Home
            Auxiliar
            Administrativo
            con experiencia
            en Excel
            y Word.
        """.trimIndent()

        assertEquals(
            "Buscamos Auxiliar Administrativo con experiencia en Excel y Word.",
            CaptureTextExtractor.extractPostText(raw),
        )
    }

    @Test
    fun joinsWrappedSentencesThatContinueWithCapitalizedWords() {
        val raw = """
            Desarrollador de software
            Kotlin y Android
            con experiencia en
            APIs REST
            y SQL.
        """.trimIndent()

        assertEquals(
            "Desarrollador de software Kotlin y Android con experiencia en APIs REST y SQL.",
            CaptureTextExtractor.extractPostText(raw),
        )
    }

    @Test
    fun keepsShortSectionHeadingsOnTheirOwnLine() {
        val raw = """
            Experiencia laboral
            Mínimo
            un (1) año
            de experiencia.
            Manejo de herramientas de oficina
            Requisitos:
            Manejo avanzado de Excel y herramientas de oficina.
        """.trimIndent()

        assertEquals(
            "Experiencia laboral\n" +
                "Mínimo un (1) año de experiencia.\n" +
                "Manejo de herramientas de oficina\n" +
                "Requisitos:\n" +
                "Manejo avanzado de Excel y herramientas de oficina.",
            CaptureTextExtractor.extractPostText(raw),
        )
    }

    @Test
    fun keepsPostTextStartingWithItsHeading() {
        val raw = """
            Home
            Jobs
            Analista de datos
            Envía tu CV a talento@example.com
            Comment
            Send
        """.trimIndent()

        assertEquals(
            "Analista de datos\nEnvía tu CV a talento@example.com",
            CaptureTextExtractor.extractPostText(raw),
        )
    }
}
