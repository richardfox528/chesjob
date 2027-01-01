package com.rich.chester_app.capture

import android.graphics.Rect
import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FormScannerAndPolicyTest {
    @Test
    fun scansTextSelectCheckboxAndRadioControls() {
        val root = node(
            className = "android.widget.FrameLayout",
            bounds = Rect(0, 0, 1080, 2400),
        )
        val email = node(
            className = "android.widget.EditText",
            text = "you@example.com",
            viewId = "email_field",
            editable = true,
        )
        val country = node(
            className = "android.view.View",
            description = "País",
            role = "drop down list",
            clickable = true,
        )
        val checkbox = node(
            className = "android.widget.CheckBox",
            description = "Kotlin",
            checkable = true,
            clickable = true,
        )
        val radioGroup = node(
            className = "android.widget.RadioGroup",
            description = "Modalidad",
            role = "radiogroup",
        )
        addChildren(
            radioGroup,
            node(
                className = "android.widget.RadioButton",
                description = "Remoto",
                checkable = true,
                clickable = true,
            ),
            node(
                className = "android.widget.RadioButton",
                description = "Híbrido",
                checkable = true,
                clickable = true,
            ),
        )
        val hidden = node(
            className = "android.widget.EditText",
            viewId = "hidden_token",
            editable = true,
        )
        val submit = node(
            className = "android.widget.Button",
            text = "Enviar solicitud",
            clickable = true,
        )
        addChildren(root, email, country, checkbox, radioGroup, hidden, submit)

        val form = FormTreeScanner.scan(root, "com.example.app")
        assertEquals(
            listOf(
                FormFieldKind.EMAIL,
                FormFieldKind.COUNTRY,
                FormFieldKind.CHECKBOX,
                FormFieldKind.RADIO,
                FormFieldKind.HIDDEN,
            ),
            form.fields.map { it.kind },
        )
        assertEquals(
            "Kotlin",
            form.fields.first { it.kind == FormFieldKind.CHECKBOX }.label,
        )
        val radio = form.fields.first { it.kind == FormFieldKind.RADIO }
        assertEquals(listOf("Remoto", "Híbrido"), radio.options.map { it.label })
        assertEquals("Enviar solicitud", form.submitButton?.label)
        assertEquals(4, FormFieldPolicy.countActionable(form))
    }

    @Test
    fun collapsesCheckboxGroupIntoOneFieldAndSkipsDuplicates() {
        val root = node(
            className = "android.widget.FrameLayout",
            bounds = Rect(0, 0, 1080, 2400),
        )
        val group = node(
            className = "android.view.View",
            role = "group",
        )
        addChildren(
            group,
            node(className = "android.widget.TextView", text = "¿Qué lenguajes usas?"),
            node(
                className = "android.widget.CheckBox",
                description = "Kotlin",
                checkable = true,
                clickable = true,
            ),
            node(
                className = "android.widget.CheckBox",
                description = "SQL",
                checkable = true,
                clickable = true,
            ),
            node(
                className = "android.widget.CheckBox",
                description = "Java",
                checkable = true,
                clickable = true,
            ),
        )
        val name = node(
            className = "android.widget.EditText",
            description = "Nombre",
            viewId = "full_name",
            editable = true,
        )
        addChildren(root, group, name)

        val form = FormTreeScanner.scan(root, "com.example.app")
        assertEquals(2, form.fields.size)
        val languages = form.fields[0]
        assertEquals(FormFieldKind.MULTI_SELECT, languages.kind)
        assertEquals(
            listOf("Kotlin", "SQL", "Java"),
            languages.options.map { it.label },
        )
        assertEquals("¿Qué lenguajes usas?", languages.label)
        assertEquals(FormFieldKind.FULL_NAME, form.fields[1].kind)
        assertEquals(2, FormFieldPolicy.countActionable(form))
    }

    @Test
    fun usesSiblingLabelForWrappedCheckbox() {
        val root = node(
            className = "android.widget.FrameLayout",
            bounds = Rect(0, 0, 1080, 2400),
        )
        val wrapper = node(className = "android.widget.LinearLayout")
        addChildren(
            wrapper,
            node(
                className = "android.widget.CheckBox",
                checkable = true,
                clickable = true,
            ),
            node(className = "android.widget.TextView", text = "Kotlin"),
        )
        addChildren(root, wrapper)

        val form = FormTreeScanner.scan(root, "com.example.app")
        assertEquals(1, form.fields.size)
        assertEquals(FormFieldKind.CHECKBOX, form.fields[0].kind)
        assertEquals("Kotlin", form.fields[0].label)
    }

    @Test
    fun scansClippedWebViewInputsUsingPlaceholderTextAsLabel() {
        val root = node(
            className = "android.widget.FrameLayout",
            bounds = Rect(0, 0, 1080, 2400),
        )
        val clippedBounds = Rect(72, 240, 1008, 240)
        val firstName = node(
            className = "android.widget.EditText",
            text = "Nombre",
            viewId = "first",
            editable = true,
            visible = false,
            bounds = clippedBounds,
        )
        val address = node(
            className = "android.widget.EditText",
            text = "Dirección",
            viewId = "address",
            editable = true,
            visible = false,
            bounds = clippedBounds,
        )
        addChildren(root, firstName, address)

        val form = FormTreeScanner.scan(root, "com.brave.browser")
        assertEquals(listOf(FormFieldKind.FIRST_NAME, FormFieldKind.ADDRESS), form.fields.map { it.kind })
        assertEquals("Nombre", form.fields[0].label)
        assertEquals("Dirección", form.fields[1].label)
        assertTrue(form.fields.all(FormFieldPolicy::shouldProcess))
        assertEquals(2, FormFieldPolicy.countActionable(form))
    }

    @Test
    fun ignoresBrowserChromeWhenWebViewContainsTheForm() {
        val root = node(
            className = "android.widget.FrameLayout",
            bounds = Rect(0, 0, 1080, 2400),
        )
        val urlBar = node(
            className = "android.widget.EditText",
            text = "Search Brave or type URL",
            viewId = "com.brave.browser:id/url_bar",
            editable = true,
            bounds = Rect(108, 72, 810, 240),
        )
        val shield = node(
            className = "android.widget.ImageButton",
            description = "Enable/Disable Brave Shields",
            viewId = "com.brave.browser:id/brave_shields_button",
            clickable = true,
            bounds = Rect(786, 96, 921, 216),
        )
        val webView = node(
            className = "android.webkit.WebView",
            bounds = Rect(0, 240, 1080, 2031),
        )
        val email = node(
            className = "android.widget.EditText",
            text = "correo@ejemplo.com",
            viewId = "email",
            editable = true,
        )
        val submit = node(
            className = "android.widget.Button",
            text = "Enviar solicitud",
            clickable = true,
        )
        addChildren(webView, email, submit)
        addChildren(root, urlBar, shield, webView)

        val form = FormTreeScanner.scan(root, "com.brave.browser")
        assertEquals(listOf(FormFieldKind.EMAIL), form.fields.map { it.kind })
        assertEquals(listOf("email"), form.fields.map { it.viewId })
        assertEquals(null, form.fileUploadField)
        assertEquals("Enviar solicitud", form.submitButton?.label)
    }

    @Test
    fun fieldPolicyCountsOnlyVisibleOrScrollableActionableFields() {
        val visibleText = field(FormFieldKind.FULL_NAME, visible = true, bounds = Rect(0, 0, 100, 40))
        val offscreenText = field(FormFieldKind.CITY, visible = false, bounds = Rect(0, 1200, 100, 1240))
        val clippedOffscreenText = field(
            FormFieldKind.EMAIL,
            visible = false,
            bounds = Rect(72, 240, 1008, 240),
        )
        val unlaidText = field(FormFieldKind.SHORT_TEXT, visible = false, bounds = Rect())
        val hiddenPassword = field(
            FormFieldKind.PASSWORD,
            visible = false,
            bounds = Rect(0, 200, 100, 40),
            password = true,
        )
        val visiblePassword = field(
            FormFieldKind.PASSWORD,
            visible = true,
            bounds = Rect(0, 300, 100, 40),
            password = true,
        )
        val hidden = field(FormFieldKind.HIDDEN, visible = false, bounds = Rect())
        val submit = field(FormFieldKind.SUBMIT, visible = true, bounds = Rect(0, 400, 100, 40))
        val file = field(FormFieldKind.FILE, visible = true, bounds = Rect(0, 500, 100, 40))

        assertTrue(FormFieldPolicy.shouldProcess(visibleText))
        assertTrue(FormFieldPolicy.shouldProcess(offscreenText))
        assertTrue(FormFieldPolicy.shouldProcess(clippedOffscreenText))
        assertFalse(FormFieldPolicy.shouldProcess(unlaidText))
        assertFalse(FormFieldPolicy.shouldProcess(hiddenPassword))
        assertTrue(FormFieldPolicy.shouldProcess(visiblePassword))
        assertFalse(FormFieldPolicy.shouldProcess(hidden))
        assertFalse(FormFieldPolicy.shouldProcess(submit))
        assertFalse(FormFieldPolicy.shouldProcess(file))

        val form = ScannedForm(
            type = FormType.FULL_PAGE,
            packageName = "com.example.app",
            fields = listOf(
                visibleText,
                offscreenText,
                clippedOffscreenText,
                unlaidText,
                hiddenPassword,
                visiblePassword,
                hidden,
                submit,
                file,
            ),
        )
        assertEquals(4, FormFieldPolicy.countActionable(form))
        assertEquals(
            1,
            FormFieldPolicy.countActionable(
                ScannedForm(FormType.NONE, "com.example.app", emptyList()),
            ),
        )
    }

    private fun field(
        kind: FormFieldKind,
        visible: Boolean,
        bounds: Rect,
        password: Boolean = false,
    ): FormField = FormField(
        node = obtainNode(),
        key = "${kind.name}#0",
        label = kind.name,
        hint = "",
        viewId = "",
        className = "android.widget.EditText",
        inputType = InputType.TYPE_CLASS_TEXT,
        kind = kind,
        isVisible = visible,
        isPassword = password,
        bounds = bounds,
    )

    private fun node(
        className: String,
        text: String? = null,
        description: String? = null,
        role: String? = null,
        viewId: String? = null,
        editable: Boolean = false,
        checkable: Boolean = false,
        clickable: Boolean = false,
        enabled: Boolean = true,
        visible: Boolean = true,
        bounds: Rect = Rect(0, 0, 300, 80),
    ): AccessibilityNodeInfo = obtainNode().apply {
        this.className = className
        if (text != null) this.text = text
        if (description != null) contentDescription = description
        if (viewId != null) viewIdResourceName = viewId
        isEditable = editable
        isCheckable = checkable
        isClickable = clickable
        isEnabled = enabled
        isVisibleToUser = visible
        setBoundsInScreen(bounds)
        if (role != null) {
            extras.putCharSequence("AccessibilityNodeInfo.roleDescription", role)
        }
    }

    @Suppress("DEPRECATION")
    private fun obtainNode(): AccessibilityNodeInfo = AccessibilityNodeInfo.obtain()

    private fun addChildren(
        parent: AccessibilityNodeInfo,
        vararg children: AccessibilityNodeInfo,
    ) {
        val shadow = Shadows.shadowOf(parent)
        children.forEach { shadow.addChild(it) }
    }
}
