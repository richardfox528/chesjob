package com.rich.chester_app.capture

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormProfileAndAddressTest {
    @Test
    fun extractsCityAndCountryFromProfileLocation() {
        val profile = FormCvProfile.fromCvText(
            """
            Carlos Pérez
            carlos@example.com
            Ubicación: Bogotá, Colombia
            """.trimIndent(),
        )
        assertEquals("Bogotá", profile.city())
        assertEquals("Colombia", profile.country())
        assertEquals("Bogotá", profile.localAnswer(FormFieldKind.CITY))
        assertEquals("Colombia", profile.localAnswer(FormFieldKind.COUNTRY))
        assertNull(profile.localAnswer(FormFieldKind.ADDRESS))
    }

    @Test
    fun doesNotUseInferredCountryAsCityOrAddress() {
        val profile = FormCvProfile.fromCvText(
            """
            Carlos Pérez
            carlos@example.com
            Teléfono: +57 300 123 4567
            """.trimIndent(),
        )
        assertEquals("", profile.city())
        assertNull(profile.localAnswer(FormFieldKind.CITY))
        assertEquals("Colombia", profile.country())
        assertEquals("Colombia", profile.localAnswer(FormFieldKind.COUNTRY))
        assertNull(profile.localAnswer(FormFieldKind.ADDRESS))
    }

    @Test
    fun extractsExplicitAddressWithoutReplacingLocation() {
        val profile = FormCvProfile.fromCvText(
            """
            Carlos Pérez
            carlos@example.com
            Dirección: Calle 123 #45-67, Bogotá, Colombia
            Ubicación: Bogotá, Colombia
            """.trimIndent(),
        )
        assertEquals("Calle 123 #45-67, Bogotá, Colombia", profile.address)
        assertEquals("Calle 123 #45-67, Bogotá, Colombia", profile.localAnswer(FormFieldKind.ADDRESS))
        assertEquals("Bogotá", profile.city())
        assertEquals("Colombia", profile.country())
    }

    @Test
    fun validatesProfileFieldAnswersAgainstTheFieldShape() {
        assertEquals(
            "ana@example.com",
            FormAnswerGuard.sanitize(FormFieldKind.EMAIL, " ana@example.com "),
        )
        assertNull(
            FormAnswerGuard.sanitize(
                FormFieldKind.EMAIL,
                "Soy desarrolladora backend con experiencia en Kotlin.",
            ),
        )
        assertEquals(
            "Isnos",
            FormAnswerGuard.sanitize(FormFieldKind.CITY, "Isnos"),
        )
        assertNull(
            FormAnswerGuard.sanitize(
                FormFieldKind.CITY,
                "Soy una profesional con amplia experiencia y disponibilidad.",
            ),
        )
        assertEquals(
            "+57 321 460 5321",
            FormAnswerGuard.sanitize(FormFieldKind.PHONE, "+57 321 460 5321"),
        )
        assertNull(FormAnswerGuard.sanitize(FormFieldKind.PHONE, "No disponible"))
        assertEquals(
            "https://linkedin.com/in/analopez",
            FormAnswerGuard.sanitize(FormFieldKind.LINKEDIN, "linkedin.com/in/analopez"),
        )
        assertNull(
            FormAnswerGuard.sanitize(FormFieldKind.LINKEDIN, "Mi perfil está disponible."),
        )
        assertNull(
            FormAnswerGuard.sanitize(FormFieldKind.SHORT_TEXT, "Una respuesta muy larga\ncon salto"),
        )
    }

    @Test
    fun normalizesDateAndTimeAnswersForHtmlInputs() {
        assertEquals(
            "2026-02-15",
            FormAnswerGuard.sanitize(FormFieldKind.DATE, "15/02/2026"),
        )
        assertEquals(
            "2026-02-15",
            FormAnswerGuard.sanitize(FormFieldKind.DATE, "2026-02-15"),
        )
        assertEquals(
            "15:05",
            FormAnswerGuard.sanitize(FormFieldKind.TIME, "3:05 pm"),
        )
        assertEquals(
            "2026-02-15T09:30",
            FormAnswerGuard.sanitize(FormFieldKind.DATETIME, "2026-02-15 09:30"),
        )
        assertNull(FormAnswerGuard.sanitize(FormFieldKind.DATE, "próximamente"))
    }

    @Test
    fun classifiesAddressAndWebViewShortNameIds() {
        assertEquals(
            FormFieldKind.ADDRESS,
            FormHeuristics.classifyField(
                label = "Dirección",
                viewId = "address",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "android.widget.EditText",
                isPassword = false,
                controlKind = FormControlKind.EDITABLE,
            ),
        )
        assertEquals(
            FormFieldKind.FIRST_NAME,
            FormHeuristics.classifyField(
                label = "OutlinedTextField",
                viewId = "first",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "android.widget.EditText",
                isPassword = false,
                controlKind = FormControlKind.EDITABLE,
            ),
        )
        assertEquals(
            FormFieldKind.LAST_NAME,
            FormHeuristics.classifyField(
                label = "OutlinedTextField",
                viewId = "last",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "android.widget.EditText",
                isPassword = false,
                controlKind = FormControlKind.EDITABLE,
            ),
        )
        assertEquals(
            FormControlKind.SELECT,
            FormControlClassifier.classifyControl(
                className = "android.view.View",
                roleDescription = "",
                stateDescription = "",
                inputType = 0,
                isEditable = false,
                isCheckable = false,
                isClickable = true,
                isEnabled = true,
                isPassword = false,
                labelAndHint = "Seleccione un país",
                viewId = "country",
            ),
        )
    }
}
