package com.rich.chester_app.capture

import android.content.Context
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import com.rich.chester_app.R
import com.rich.chester_app.backend.BackendEnvironment
import com.rich.chester_app.backend.FormAnswerService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FormControlsAndOverlayTest {
    @Test
    fun classifiesWebViewAndMaterialControlTypes() {
        assertEquals(
            FormControlKind.SELECT,
            FormControlClassifier.classifyControl(
                className = "android.view.View",
                roleDescription = "combobox",
                stateDescription = "Collapsed",
                inputType = 0,
                isEditable = false,
                isCheckable = false,
                isClickable = true,
                isEnabled = true,
                isPassword = false,
                labelAndHint = "Country",
            ),
        )
        assertEquals(
            FormControlKind.AUTOCOMPLETE,
            FormControlClassifier.classifyControl(
                className = "android.widget.AutoCompleteTextView",
                roleDescription = "",
                stateDescription = "",
                inputType = InputType.TYPE_CLASS_TEXT,
                isEditable = true,
                isCheckable = false,
                isClickable = true,
                isEnabled = true,
                isPassword = false,
                labelAndHint = "City",
            ),
        )
        assertEquals(
            FormControlKind.AUTOCOMPLETE,
            FormControlClassifier.classifyControl(
                className = "android.widget.EditText",
                roleDescription = "combo box",
                stateDescription = "",
                inputType = InputType.TYPE_CLASS_TEXT,
                isEditable = true,
                isCheckable = false,
                isClickable = true,
                isEnabled = true,
                isPassword = false,
                labelAndHint = "Role",
            ),
        )
        assertEquals(
            FormControlKind.SWITCH,
            FormControlClassifier.classifyControl(
                className = "android.widget.Switch",
                roleDescription = "",
                stateDescription = "",
                inputType = 0,
                isEditable = false,
                isCheckable = true,
                isClickable = true,
                isEnabled = true,
                isPassword = false,
                labelAndHint = "Open to relocation",
            ),
        )
        assertEquals(
            FormControlKind.RADIO,
            FormControlClassifier.classifyControl(
                className = "android.view.View",
                roleDescription = "radio button",
                stateDescription = "",
                inputType = 0,
                isEditable = false,
                isCheckable = true,
                isClickable = true,
                isEnabled = true,
                isPassword = false,
                labelAndHint = "Remote",
            ),
        )
        assertEquals(
            FormControlKind.CHECKBOX,
            FormControlClassifier.classifyControl(
                className = "android.widget.CheckedTextView",
                roleDescription = "",
                stateDescription = "",
                inputType = 0,
                isEditable = false,
                isCheckable = true,
                isClickable = true,
                isEnabled = true,
                isPassword = false,
                labelAndHint = "Kotlin",
            ),
        )
        assertEquals(
            FormControlKind.DATE,
            FormControlClassifier.classifyControl(
                className = "android.widget.EditText",
                roleDescription = "",
                stateDescription = "",
                inputType = InputType.TYPE_CLASS_DATETIME,
                isEditable = true,
                isCheckable = false,
                isClickable = true,
                isEnabled = true,
                isPassword = false,
                labelAndHint = "Start date",
            ),
        )
        assertEquals(
            FormControlKind.SLIDER,
            FormControlClassifier.classifyControl(
                className = "android.widget.SeekBar",
                roleDescription = "slider",
                stateDescription = "",
                inputType = 0,
                isEditable = false,
                isCheckable = false,
                isClickable = false,
                isEnabled = true,
                isPassword = false,
                labelAndHint = "English level",
            ),
        )
    }

    @Test
    fun detectsSensitiveConsentAndDemographicLabels() {
        assertTrue(FormControlClassifier.isSensitiveLabel("I accept the privacy policy"))
        assertTrue(FormControlClassifier.isSensitiveLabel("Acepto términos y condiciones"))
        assertTrue(FormControlClassifier.isSensitiveLabel("Subscribe to marketing emails"))
        assertTrue(FormControlClassifier.isSensitiveLabel("Disability status (optional)"))
        assertTrue(FormControlClassifier.isSensitiveLabel("Race / Ethnicity"))
        assertTrue(FormControlClassifier.isSensitiveLabel("Acepto recibir mensajes por WhatsApp"))
        assertFalse(FormControlClassifier.isSensitiveLabel("Kotlin experience"))
        assertFalse(FormControlClassifier.isSensitiveLabel("Work modality: Remote"))
        assertFalse(FormControlClassifier.isSensitiveLabel("Teléfono / WhatsApp"))
    }

    @Test
    fun detectsPlaceholderDropdownValues() {
        assertTrue(FormControlClassifier.isPlaceholderValue(""))
        assertTrue(FormControlClassifier.isPlaceholderValue("Select an option"))
        assertTrue(FormControlClassifier.isPlaceholderValue("Seleccione un país"))
        assertTrue(FormControlClassifier.isPlaceholderValue("-- Choose --"))
        assertTrue(FormControlClassifier.isPlaceholderValue("you@example.com"))
        assertTrue(FormControlClassifier.isPlaceholderValue("Enter your full name"))
        assertTrue(FormControlClassifier.isPlaceholderValue("Nombre completo"))
        assertTrue(FormControlClassifier.isPlaceholderValue("Escribe tu correo"))
        assertFalse(FormControlClassifier.isPlaceholderValue("Colombia"))
        assertFalse(FormControlClassifier.isPlaceholderValue("Full-time"))
        assertFalse(FormControlClassifier.isPlaceholderValue("alice@example.com"))
    }

    @Test
    fun matchesOptionsWithAccentsPunctuationAndFormattedValues() {
        val options = listOf("España", "México", "United States", "Colombia")
        assertEquals(0, FormOptionMatcher.findBestOptionIndex("Espana", options))
        assertEquals(1, FormOptionMatcher.findBestOptionIndex("• mexico.", options))
        assertEquals(2, FormOptionMatcher.findBestOptionIndex("united states", options))
        assertEquals(-1, FormOptionMatcher.findBestOptionIndex("Japan", options))

        assertEquals(true, FormOptionMatcher.matchesYesNo("Sí"))
        assertEquals(true, FormOptionMatcher.matchesYesNo("yes"))
        assertEquals(false, FormOptionMatcher.matchesYesNo("No"))
        assertNull(FormOptionMatcher.matchesYesNo("Maybe"))

        assertTrue(
            FormOptionMatcher.textMatchesExpected(
                actual = "(612) 345-6789",
                expected = "+1 612 345 6789".replace("+1 ", ""),
                kind = FormFieldKind.PHONE,
            ),
        )
        assertTrue(
            FormOptionMatcher.textMatchesExpected(
                actual = "4,500",
                expected = "4500",
                kind = FormFieldKind.SALARY,
            ),
        )
        assertFalse(
            FormOptionMatcher.textMatchesExpected(
                actual = "alice@example.com",
                expected = "bob@example.com",
                kind = FormFieldKind.EMAIL,
            ),
        )
        assertTrue(
            FormOptionMatcher.textMatchesExpected(
                actual = "15/03/1995",
                expected = "1995-03-15",
                kind = FormFieldKind.DATE,
            ),
        )
        assertTrue(
            FormOptionMatcher.textMatchesExpected(
                actual = "14:30",
                expected = "14:30:00",
                kind = FormFieldKind.TIME,
            ),
        )
    }

    @Test
    fun classifiesFullPageFormWithDropdownsAndCheckboxes() {
        assertEquals(
            FormType.FULL_PAGE,
            FormHeuristics.classify(
                fieldCount = 5,
                hasNext = false,
                hasSubmit = false,
                hasLogin = false,
                hasJobSignal = true,
            ),
        )
        assertEquals(
            FormFieldKind.COUNTRY,
            FormHeuristics.classifyField(
                label = "País",
                viewId = "country",
                inputType = 0,
                className = "android.view.View",
                isPassword = false,
                controlKind = FormControlKind.SELECT,
            ),
        )
        assertEquals(
            FormFieldKind.SWITCH,
            FormHeuristics.classifyField(
                label = "Relocation",
                viewId = "relocation",
                inputType = 0,
                className = "android.widget.Switch",
                isPassword = false,
                controlKind = FormControlKind.SWITCH,
            ),
        )
        assertEquals(
            FormFieldKind.DATE,
            FormHeuristics.classifyField(
                label = "Fecha de disponibilidad",
                viewId = "start_date",
                inputType = InputType.TYPE_CLASS_DATETIME,
                className = "android.widget.EditText",
                isPassword = false,
                controlKind = FormControlKind.DATE,
            ),
        )
        assertEquals(
            FormFieldKind.SLIDER,
            FormHeuristics.classifyField(
                label = "Skill level",
                viewId = "level",
                inputType = 0,
                className = "android.widget.SeekBar",
                isPassword = false,
                controlKind = FormControlKind.SLIDER,
            ),
        )
    }

    @Test
    fun matchesBackendOptionsIgnoringAccentsAndFormatting() {
        val service = FormAnswerService(
            settings = { BackendEnvironment(groqApiKey = "") },
            provider = { throw AssertionError("Groq must not be called in this unit test.") },
        )
        assertEquals(
            "Híbrido",
            service.matchOption("• Hibrido.", listOf("Remoto", "Híbrido", "Presencial")),
        )
        val localResult = service.answer(
            question = "Work mode",
            options = listOf("Remoto", "Híbrido", "Presencial"),
            cvText = "Experiencia trabajando en esquema hibrido con equipos distribuidos.",
            jobTitle = "Developer",
            company = "Acme",
            numeric = false,
        )
        assertFalse(localResult.manual)
        assertEquals("Híbrido", localResult.answer)
    }

    @Test
    fun buildsIconOnlyActionButtonsWithContentDescription() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val themed = ContextThemeWrapper(baseContext, R.style.Theme_JobAssistant)
        val windowManager = themed.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val overlay = FormOverlayController(themed, windowManager)

        var clicked = false
        val button = overlay.iconActionButton(
            iconRes = R.drawable.ic_form_close,
            tintColor = 0xFFFFFFFF.toInt(),
            backgroundColor = 0xFF3B5CCC.toInt(),
            sizeDp = 40,
            contentDescriptionText = themed.getString(R.string.form_fill_cancel),
            onClick = { clicked = true },
        )
        assertEquals(themed.getString(R.string.form_fill_cancel), button.contentDescription)
        assertTrue(button.drawable != null)
        button.performClick()
        assertTrue(clicked)
    }

    @Test
    fun buildsTextOnlyModalActionButtons() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val themed = ContextThemeWrapper(baseContext, R.style.Theme_JobAssistant)
        val windowManager = themed.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val overlay = FormOverlayController(themed, windowManager)

        var clicked = false
        val label = themed.getString(R.string.form_fill_preview_confirm)
        val button = overlay.textActionButton(
            label = label,
            textColor = 0xFFFFFFFF.toInt(),
            backgroundColor = 0xFF3B5CCC.toInt(),
            onClick = { clicked = true },
        )
        assertEquals(label, button.text.toString())
        assertNull(button.compoundDrawables.firstOrNull { it != null })
        button.performClick()
        assertTrue(clicked)
    }

    @Test
    fun treatsPlaceholderAndLabelEchoAsEmptyFieldValues() {
        val field = FormField(
            node = android.view.accessibility.AccessibilityNodeInfo(),
            key = "email#0:email",
            label = "Email",
            hint = "you@example.com",
            viewId = "email",
            className = "android.widget.EditText",
            inputType = InputType.TYPE_CLASS_TEXT,
            kind = FormFieldKind.EMAIL,
            isVisible = true,
            isPassword = false,
        )
        assertFalse(FormFieldValueChecks.hasExistingValue(field, "Email"))
        assertFalse(FormFieldValueChecks.hasExistingValue(field, "you@example.com"))
        assertFalse(FormFieldValueChecks.hasExistingValue(field, "Select an option"))
        assertFalse(FormFieldValueChecks.hasExistingValue(field, ""))
        assertTrue(FormFieldValueChecks.hasExistingValue(field, "alice@example.com"))
    }

    @Test
    fun treatsBrowserPlaceholderTextAsEmptyWhenHintIsMissing() {
        val placeholderField = FormField(
            node = android.view.accessibility.AccessibilityNodeInfo(),
            key = "email#0:email",
            label = "Email",
            hint = "",
            viewId = "",
            className = "android.widget.EditText",
            inputType = InputType.TYPE_CLASS_TEXT,
            kind = FormFieldKind.EMAIL,
            isVisible = true,
            isPassword = false,
        )
        assertFalse(FormFieldValueChecks.hasExistingValue(placeholderField, "you@example.com"))
        assertFalse(FormFieldValueChecks.hasExistingValue(placeholderField, "Enter your email"))
        assertTrue(FormFieldValueChecks.hasExistingValue(placeholderField, "alice@example.com"))

        val staleNode = android.view.accessibility.AccessibilityNodeInfo().apply {
            text = "you@example.com"
        }
        val freshEmptyNode = android.view.accessibility.AccessibilityNodeInfo().apply {
            text = ""
        }
        val staleField = placeholderField.copy(
            node = staleNode,
            currentValue = "stale value",
        )
        assertEquals(
            "",
            FormFieldValueChecks.currentValue(staleField, freshEmptyNode),
        )
    }

    @Test
    fun ignoresHiddenPasswordFieldsWhenDetectingApplicationForms() {
        val node = android.view.accessibility.AccessibilityNodeInfo()
        fun field(
            kind: FormFieldKind,
            visible: Boolean,
            password: Boolean = false,
        ) = FormField(
            node = node,
            key = "${kind.name}#0",
            label = kind.name,
            hint = "",
            viewId = "",
            className = "android.widget.EditText",
            inputType = InputType.TYPE_CLASS_TEXT,
            kind = kind,
            isVisible = visible,
            isPassword = password,
        )
        val hiddenPassword = field(FormFieldKind.PASSWORD, visible = false, password = true)
        val email = field(FormFieldKind.EMAIL, visible = true)
        val phone = field(FormFieldKind.PHONE, visible = true)

        assertFalse(FormTreeScanner.hasVisiblePassword(listOf(hiddenPassword, email, phone)))
        assertTrue(FormTreeScanner.hasVisiblePassword(
            listOf(hiddenPassword.copy(isVisible = true), email),
        ))
        assertEquals(2, FormTreeScanner.countEntryFields(listOf(hiddenPassword, email, phone)))
    }

    @Test
    fun classifiesPlaceholderEmailAndNameFields() {
        assertEquals(
            FormFieldKind.EMAIL,
            FormHeuristics.classifyField(
                label = "you@example.com",
                viewId = "",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "android.widget.EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.FULL_NAME,
            FormHeuristics.classifyField(
                label = "Name",
                viewId = "",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "android.widget.EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.FULL_NAME,
            FormHeuristics.classifyField(
                label = "John Doe",
                viewId = "",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "android.widget.EditText",
                isPassword = false,
            ),
        )
    }
}
