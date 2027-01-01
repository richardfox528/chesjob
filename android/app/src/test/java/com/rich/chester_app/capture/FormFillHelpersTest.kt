package com.rich.chester_app.capture

import android.text.InputType
import com.rich.chester_app.backend.BackendEnvironment
import com.rich.chester_app.backend.FormAnswerService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormFillHelpersTest {
    @Test
    fun classifiesFullPageStepByStepAndMixedForms() {
        assertEquals(
            FormType.FULL_PAGE,
            FormHeuristics.classify(
                fieldCount = 4,
                hasNext = false,
                hasSubmit = true,
                hasLogin = false,
                hasJobSignal = true,
            ),
        )
        assertEquals(
            FormType.STEP_BY_STEP,
            FormHeuristics.classify(
                fieldCount = 2,
                hasNext = true,
                hasSubmit = false,
                hasLogin = false,
                hasJobSignal = true,
            ),
        )
        assertEquals(
            FormType.MIXED,
            FormHeuristics.classify(
                fieldCount = 4,
                hasNext = true,
                hasSubmit = false,
                hasLogin = false,
                hasJobSignal = true,
            ),
        )
        assertEquals(
            FormType.STEP_BY_STEP,
            FormHeuristics.classify(
                fieldCount = 2,
                hasNext = true,
                hasSubmit = false,
                hasLogin = false,
                hasJobSignal = false,
            ),
        )
        assertEquals(
            FormType.FULL_PAGE,
            FormHeuristics.classify(
                fieldCount = 2,
                hasNext = false,
                hasSubmit = true,
                hasLogin = false,
                hasJobSignal = false,
            ),
        )
        assertEquals(
            FormType.NONE,
            FormHeuristics.classify(
                fieldCount = 1,
                hasNext = false,
                hasSubmit = true,
                hasLogin = false,
                hasJobSignal = false,
            ),
        )
        assertEquals(
            FormType.NONE,
            FormHeuristics.classify(
                fieldCount = 4,
                hasNext = false,
                hasSubmit = true,
                hasLogin = false,
                hasJobSignal = true,
                hasPassword = true,
            ),
        )
        assertEquals(
            FormType.NONE,
            FormHeuristics.classify(
                fieldCount = 2,
                hasNext = true,
                hasSubmit = false,
                hasLogin = true,
                hasJobSignal = true,
            ),
        )
    }

    @Test
    fun separatesNextFromSubmitLabels() {
        assertTrue(FormHeuristics.isNextLabel("Siguiente"))
        assertTrue(FormHeuristics.isNextLabel("Continuar"))
        assertTrue(FormHeuristics.isNextLabel("Next"))
        assertFalse(FormHeuristics.isSubmitLabel("Siguiente"))
        assertTrue(FormHeuristics.isSubmitLabel("Enviar"))
        assertTrue(FormHeuristics.isSubmitLabel("Enviar solicitud"))
        assertTrue(FormHeuristics.isSubmitLabel("Aplicar"))
        assertTrue(FormHeuristics.isSubmitLabel("Submit"))
        assertTrue(FormHeuristics.isSubmitLabel("Postular"))
        assertFalse(FormHeuristics.isNextLabel("Enviar solicitud"))
        assertTrue(FormHeuristics.isLoginScreen("Sign in to your account"))
        assertTrue(FormHeuristics.isLoginScreen("Iniciar sesión"))
    }

    @Test
    fun classifiesCommonApplicationFields() {
        assertEquals(
            FormFieldKind.EMAIL,
            FormHeuristics.classifyField(
                label = "Correo electrónico",
                viewId = "email",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.PHONE,
            FormHeuristics.classifyField(
                label = "Teléfono",
                viewId = "phone",
                inputType = InputType.TYPE_CLASS_PHONE,
                className = "EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.PASSWORD,
            FormHeuristics.classifyField(
                label = "Password",
                viewId = "password",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "EditText",
                isPassword = true,
            ),
        )
        assertEquals(
            FormFieldKind.NUMBER,
            FormHeuristics.classifyField(
                label = "Años de experiencia",
                viewId = "years",
                inputType = InputType.TYPE_CLASS_NUMBER,
                className = "EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.FULL_NAME,
            FormHeuristics.classifyField(
                label = "Nombre completo",
                viewId = "fullName",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.FIRST_NAME,
            FormHeuristics.classifyField(
                label = "Nombre",
                viewId = "firstName",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.LAST_NAME,
            FormHeuristics.classifyField(
                label = "Apellido",
                viewId = "lastName",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.FULL_NAME,
            FormHeuristics.classifyField(
                label = "Nombre y apellido",
                viewId = "applicantName",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.OPEN_TEXT,
            FormHeuristics.classifyField(
                label = "¿Por qué quieres trabajar aquí?",
                viewId = "question",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.COUNTRY,
            FormHeuristics.classifyField(
                label = "País",
                viewId = "country",
                inputType = 0,
                className = "android.widget.Spinner",
                isPassword = false,
            ),
        )
    }

    @Test
    fun extractsCandidateContactDataFromCvText() {
        val profile = FormCvProfile.fromCvText(
            """
            Ana María López
            Desarrolladora Backend
            ana.lopez@example.com | +34 612 345 678
            LinkedIn: linkedin.com/in/analopez
            GitHub: github.com/analopez
            Ubicación: Madrid, España
            """.trimIndent(),
        )
        assertEquals("Ana María López", profile.fullName)
        assertEquals("Ana", profile.firstName)
        assertEquals("María López", profile.lastName)
        assertEquals("ana.lopez@example.com", profile.email)
        assertEquals("+34 612 345 678", profile.phone)
        assertEquals("https://linkedin.com/in/analopez", profile.linkedin)
        assertEquals("https://github.com/analopez", profile.website)
        assertEquals("Madrid, España", profile.location)
        assertEquals("ana.lopez@example.com", profile.localAnswer(FormFieldKind.EMAIL))
    }

    @Test
    fun ignoresJobTitleAndDateRangesWhenExtractingProfile() {
        val profile = FormCvProfile.fromCvText(
            """
            Desarrolladora Backend
            Ana María López
            Experiencia 2019 - 2023
            ana.lopez@mail.io
            Ubicación: Madrid, España
            """.trimIndent(),
        )
        assertEquals("Ana María López", profile.fullName)
        assertEquals("", profile.phone)
        assertEquals("ana.lopez@mail.io", profile.email)
        assertEquals("", profile.website)
    }

    @Test
    fun avoidsAnsweringAmbiguousYesNoOptionsLocally() {
        val service = FormAnswerService(
            settings = { BackendEnvironment(groqApiKey = "") },
            provider = { throw AssertionError("Groq must not be called without an API key.") },
        )
        val result = service.answer(
            question = "¿Tienes disponibilidad para viajar?",
            options = listOf("Sí", "No"),
            cvText = "No tengo restricciones de viaje.",
            jobTitle = "Backend",
            company = "Acme",
            numeric = false,
        )
        assertTrue(result.manual)
        assertEquals("", result.answer)
    }

    @Test
    fun matchesOptionMentionedInsideShortModelAnswer() {
        val service = FormAnswerService(
            settings = { BackendEnvironment(groqApiKey = "") },
            provider = { throw AssertionError("Groq must not be called.") },
        )
        assertEquals(
            "Remoto",
            service.matchOption("La mejor opción es Remoto.", listOf("Remoto", "Híbrido")),
        )
        assertNull(service.matchOption("Prefiero responder manualmente.", listOf("Remoto", "Híbrido")))
    }

    @Test
    fun sanitizesAnswersAndDetectsManualSentinels() {
        assertEquals("Hola mundo", FormValueSanitizer.clean("  Hola\u0000 mundo \n"))
        assertTrue(FormValueSanitizer.isManualSentinel("PREFIERO_RESPONDER_MANUALMENTE"))
        assertTrue(FormValueSanitizer.isManualSentinel("ninguna_aplica"))
        assertFalse(FormValueSanitizer.isManualSentinel("Kotlin y SQL"))
    }

    @Test
    fun answersNumericAndOptionQuestionsLocallyWithoutCallingGroq() {
        val service = FormAnswerService(
            settings = { BackendEnvironment(groqApiKey = "") },
            provider = { throw AssertionError("Groq must not be called without an API key.") },
        )
        val cvText = "Desarrolladora con 5 años de experiencia en Kotlin y Madrid."
        val years = service.answer(
            question = "¿Cuántos años de experiencia tienes?",
            options = emptyList(),
            cvText = cvText,
            jobTitle = "Backend",
            company = "Acme",
            numeric = true,
        )
        assertEquals("5", years.answer)
        assertFalse(years.manual)
        assertEquals("local", years.source)

        val option = service.answer(
            question = "¿Dónde resides?",
            options = listOf("Barcelona", "Madrid"),
            cvText = cvText,
            jobTitle = "Backend",
            company = "Acme",
            numeric = false,
        )
        assertEquals("Madrid", option.answer)
        assertFalse(option.manual)

        val open = service.answer(
            question = "Describe un proyecto complejo",
            options = emptyList(),
            cvText = cvText,
            jobTitle = "Backend",
            company = "Acme",
            numeric = false,
        )
        assertTrue(open.manual)
        assertEquals("", open.answer)
    }

    @Test
    fun fallsBackToLocalRulesWithoutGroqCredentials() {
        val service = FormAnswerService(
            settings = { BackendEnvironment(groqApiKey = "") },
            provider = { throw AssertionError("Groq must not be called without credentials.") },
        )
        val result = service.answer(
            question = "Why do you want this role?",
            options = emptyList(),
            cvText = "Kotlin backend engineer.",
            jobTitle = "Backend",
            company = "Acme",
            numeric = false,
        )
        assertTrue(result.manual)
    }

    @Test
    fun selectsMultipleOptionsLocallyForCheckboxGroups() {
        val service = FormAnswerService(
            settings = { BackendEnvironment(groqApiKey = "") },
            provider = { throw AssertionError("Groq must not be called without credentials.") },
        )
        val options = listOf("Kotlin", "Java", "SQL", "Diseño")
        val result = service.answer(
            question = "¿Qué lenguajes usas?",
            options = options,
            cvText = "Experiencia con Kotlin, SQL y trabajo en equipo.",
            jobTitle = "Backend",
            company = "Acme",
            numeric = false,
            multiSelect = true,
        )
        assertFalse(result.manual)
        assertEquals("Kotlin, SQL", result.answer)
        assertEquals(listOf("Kotlin", "SQL"), result.selectedOptions)
        assertEquals(
            listOf("Kotlin", "SQL"),
            service.matchOptions("Kotlin\nSQL", options),
        )
    }

    @Test
    fun leavesSingleChoiceOptionsAmbiguousInTheCvForManualReview() {
        val service = FormAnswerService(
            settings = { BackendEnvironment(groqApiKey = "") },
            provider = { throw AssertionError("Groq must not be called without credentials.") },
        )
        val result = service.answer(
            question = "Modalidad preferida",
            options = listOf("Remoto", "Híbrido", "Presencial"),
            cvText = "Experiencia en modalidad remoto, híbrido y presencial.",
            jobTitle = "Backend",
            company = "Acme",
            numeric = false,
        )
        assertTrue(result.manual)
        assertEquals("", result.answer)
    }

    @Test
    fun matchesYesNoAnswersAcrossLanguages() {
        val service = FormAnswerService(
            settings = { BackendEnvironment(groqApiKey = "") },
            provider = { throw AssertionError("Groq must not be called without credentials.") },
        )
        assertEquals("Yes", service.matchOption("Sí", listOf("Yes", "No")))
        assertEquals("No", service.matchOption("no", listOf("Sí", "No")))
        assertEquals("Sí", service.matchOption("true", listOf("No", "Sí")))
        assertEquals("No", service.matchOption("falso", listOf("Sí", "No")))
    }
}
