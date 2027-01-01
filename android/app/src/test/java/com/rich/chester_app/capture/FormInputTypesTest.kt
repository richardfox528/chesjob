package com.rich.chester_app.capture

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormInputTypesTest {
    @Test
    fun classifiesEverySupportedInputControlKind() {
        assertEquals(FormControlKind.EDITABLE, control(label = "Full name", inputType = InputType.TYPE_CLASS_TEXT, editable = true))
        assertEquals(FormControlKind.EDITABLE, control(label = "Email", inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, editable = true))
        assertEquals(FormControlKind.EDITABLE, control(label = "Phone", inputType = InputType.TYPE_CLASS_PHONE, editable = true))
        assertEquals(FormControlKind.EDITABLE, control(label = "Password", editable = true, password = true))
        assertEquals(FormControlKind.EDITABLE, control(label = "Years", inputType = InputType.TYPE_CLASS_NUMBER, editable = true))
        assertEquals(FormControlKind.SEARCH, control(label = "Search jobs", role = "searchbox", editable = true))
        assertEquals(
            FormControlKind.URL,
            control(
                label = "Application URL",
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
                editable = true,
            ),
        )
        assertEquals(
            FormControlKind.DATE,
            control(label = "Start date", inputType = InputType.TYPE_CLASS_DATETIME, editable = true),
        )
        assertEquals(
            FormControlKind.TIME,
            control(
                label = "Start time",
                inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME,
                editable = true,
            ),
        )
        assertEquals(
            FormControlKind.DATETIME,
            control(label = "Fecha y hora", inputType = InputType.TYPE_CLASS_DATETIME, editable = true),
        )
        assertEquals(
            FormControlKind.CHECKBOX,
            control(className = "android.widget.CheckBox", checkable = true, clickable = true),
        )
        assertEquals(
            FormControlKind.RADIO,
            control(role = "radio button", checkable = true, clickable = true),
        )
        assertEquals(
            FormControlKind.FILE,
            control(className = "android.widget.Button", role = "button", label = "Upload CV", clickable = true),
        )
        assertEquals(FormControlKind.SLIDER, control(role = "slider", clickable = true))
        assertEquals(FormControlKind.HIDDEN, control(role = "hidden input", editable = true))
        assertEquals(
            FormControlKind.SUBMIT,
            control(className = "android.widget.Button", role = "button", label = "Enviar solicitud", clickable = true),
        )
        assertEquals(
            FormControlKind.RESET,
            control(className = "android.widget.Button", role = "button", label = "Reset", clickable = true),
        )
        assertEquals(
            FormControlKind.BUTTON,
            control(className = "android.widget.Button", role = "button", label = "Add experience", clickable = true),
        )
    }

    @Test
    fun mapsAllDetectedControlKindsToFieldKinds() {
        assertEquals(FormFieldKind.SEARCH, fieldKind(label = "Search jobs", controlKind = FormControlKind.SEARCH))
        assertEquals(FormFieldKind.WEBSITE, fieldKind(label = "Website", controlKind = FormControlKind.URL))
        assertEquals(FormFieldKind.URL, fieldKind(label = "Application URL", controlKind = FormControlKind.URL))
        assertEquals(FormFieldKind.TIME, fieldKind(label = "Hora de inicio", controlKind = FormControlKind.TIME))
        assertEquals(FormFieldKind.DATETIME, fieldKind(label = "Fecha y hora", controlKind = FormControlKind.DATETIME))
        assertEquals(FormFieldKind.DATE, fieldKind(label = "Fecha", controlKind = FormControlKind.DATE))
        assertEquals(FormFieldKind.FILE, fieldKind(label = "Upload CV", controlKind = FormControlKind.FILE))
        assertEquals(FormFieldKind.HIDDEN, fieldKind(label = "Hidden", controlKind = FormControlKind.HIDDEN))
        assertEquals(FormFieldKind.SUBMIT, fieldKind(label = "Enviar", controlKind = FormControlKind.SUBMIT))
        assertEquals(FormFieldKind.RESET, fieldKind(label = "Limpiar", controlKind = FormControlKind.RESET))
        assertEquals(FormFieldKind.BUTTON, fieldKind(label = "Add another", controlKind = FormControlKind.BUTTON))
        assertEquals(FormFieldKind.SLIDER, fieldKind(label = "Skill level", controlKind = FormControlKind.SLIDER))
        assertEquals(
            FormFieldKind.EMAIL,
            FormHeuristics.classifyField(
                label = "Contact",
                viewId = "contact",
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                className = "android.widget.EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.PASSWORD,
            FormHeuristics.classifyField(
                label = "Secret",
                viewId = "secret",
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                className = "android.widget.EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.TIME,
            FormHeuristics.classifyField(
                label = "Hora de inicio",
                viewId = "start_time",
                inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME,
                className = "android.widget.EditText",
                isPassword = false,
            ),
        )
        assertEquals(
            FormFieldKind.OPEN_TEXT,
            FormHeuristics.classifyField(
                label = "¿Cuál es tu mayor logro profesional?",
                viewId = "question",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "android.widget.EditText",
                isPassword = false,
            ),
        )
    }

    @Test
    fun classifiesGenericHtmlInputsFromRolesPlaceholdersAndLabels() {
        assertEquals(
            FormControlKind.DATE,
            control(label = "dd/mm/aaaa", editable = true),
        )
        assertEquals(
            FormControlKind.TIME,
            control(label = "hh:mm", editable = true),
        )
        assertEquals(
            FormControlKind.DATETIME,
            control(label = "dd/mm/aaaa --:--", editable = true),
        )
        assertEquals(
            FormControlKind.SEARCH,
            control(label = "Buscar empleos", editable = true),
        )
        assertEquals(
            FormControlKind.FILE,
            control(
                className = "android.widget.Button",
                role = "button",
                label = "Elegir archivo",
                clickable = true,
            ),
        )
        assertEquals(
            FormControlKind.SUBMIT,
            control(
                className = "android.widget.Button",
                role = "button",
                label = "Send",
                clickable = true,
            ),
        )
        assertEquals(
            FormFieldKind.FULL_NAME,
            fieldKind(label = "Name", controlKind = FormControlKind.EDITABLE, viewId = "name"),
        )
        assertEquals(
            FormFieldKind.ADDRESS,
            fieldKind(
                label = "Mailing address",
                controlKind = FormControlKind.EDITABLE,
                viewId = "mailing_address",
            ),
        )
        assertEquals(
            FormFieldKind.OPEN_TEXT,
            fieldKind(
                label = "Describe tu experiencia",
                controlKind = FormControlKind.EDITABLE,
                viewId = "experience",
            ),
        )
        assertEquals(
            FormFieldKind.SHORT_TEXT,
            fieldKind(
                label = "Languages",
                controlKind = FormControlKind.EDITABLE,
                viewId = "languages",
            ),
        )
        assertEquals(
            FormFieldKind.SHORT_TEXT,
            fieldKind(
                label = "Movilidad",
                controlKind = FormControlKind.EDITABLE,
                viewId = "movilidad",
            ),
        )
        assertEquals(
            FormFieldKind.SHORT_TEXT,
            fieldKind(
                label = "Palabras clave",
                controlKind = FormControlKind.EDITABLE,
                viewId = "palabras_clave",
            ),
        )
        assertEquals(
            FormControlKind.EDITABLE,
            control(label = "Part-time", editable = true),
        )
        assertEquals(
            FormFieldKind.SHORT_TEXT,
            fieldKind(
                label = "Part-time",
                controlKind = FormControlKind.EDITABLE,
                viewId = "part_time",
            ),
        )
        assertEquals(
            FormFieldKind.LINKEDIN,
            fieldKind(
                label = "LinkedIn",
                controlKind = FormControlKind.URL,
                viewId = "linkedin",
            ),
        )
        assertEquals(
            FormFieldKind.WEBSITE,
            fieldKind(
                label = "Portfolio",
                controlKind = FormControlKind.URL,
                viewId = "portfolio",
            ),
        )
        assertEquals(
            FormFieldKind.URL,
            fieldKind(
                label = "Application URL",
                controlKind = FormControlKind.URL,
                viewId = "application_url",
            ),
        )
    }

    @Test
    fun treatsQuestionsMentioningTimeAsOpenTextNotTimeInputs() {
        assertEquals(
            FormFieldKind.OPEN_TEXT,
            FormHeuristics.classifyField(
                label = "Describe a time you solved a difficult problem",
                viewId = "answer",
                inputType = InputType.TYPE_CLASS_TEXT,
                className = "android.widget.EditText",
                isPassword = false,
            ),
        )
    }

    @Test
    fun doesNotTreatBrowserChromeWordsAsFileUploads() {
        assertFalse(FormHeuristics.isFileLabel("Enable/Disable Brave Shields"))
        assertFalse(FormHeuristics.isFileLabel("Manage Brave Rewards"))
        assertFalse(
            FormHeuristics.isFileLabel("com.brave.browser:id/brave_shields_button"),
        )
        assertTrue(FormHeuristics.isFileLabel("Upload CV"))
        assertTrue(FormHeuristics.isFileLabel("Seleccionar archivo"))
    }

    @Test
    fun classifiesSelectLikeLabelsButNotNamedButtons() {
        assertEquals(
            FormControlKind.SELECT,
            control(
                className = "android.view.View",
                label = "Modalidad preferida",
                clickable = true,
            ),
        )
        assertEquals(
            FormControlKind.BUTTON,
            control(
                className = "android.widget.Button",
                role = "button",
                label = "Select plan",
                clickable = true,
            ),
        )
    }

    @Test
    fun classifiesSubmitAndResetLabels() {
        assertTrue(FormHeuristics.isSubmitLabel("Enviar solicitud"))
        assertTrue(FormHeuristics.isSubmitLabel("Submit"))
        assertTrue(FormHeuristics.isResetLabel("Reset"))
        assertTrue(FormHeuristics.isResetLabel("Restablecer"))
        assertFalse(FormHeuristics.isResetLabel("Next"))
    }

    private fun control(
        className: String = "android.widget.EditText",
        role: String = "",
        label: String = "",
        inputType: Int = 0,
        editable: Boolean = false,
        checkable: Boolean = false,
        clickable: Boolean = false,
        enabled: Boolean = true,
        password: Boolean = false,
        viewId: String = "",
    ): FormControlKind = FormControlClassifier.classifyControl(
        className = className,
        roleDescription = role,
        stateDescription = "",
        inputType = inputType,
        isEditable = editable,
        isCheckable = checkable,
        isClickable = clickable,
        isEnabled = enabled,
        isPassword = password,
        labelAndHint = label,
        viewId = viewId,
    )

    private fun fieldKind(
        label: String,
        controlKind: FormControlKind,
        viewId: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT,
    ): FormFieldKind = FormHeuristics.classifyField(
        label = label,
        viewId = viewId,
        inputType = inputType,
        className = "android.widget.EditText",
        isPassword = false,
        controlKind = controlKind,
    )
}
