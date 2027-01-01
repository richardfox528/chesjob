package com.rich.chester_app.capture

import android.os.Build
import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * Classifies Android native, Material/Compose, and WebView/Chrome accessibility
 * nodes into concrete form control types.
 */
internal object FormControlClassifier {
    private const val EXTRA_ROLE_DESCRIPTION = "AccessibilityNodeInfo.roleDescription"
    private const val EXTRA_CHROME_ROLE = "AccessibilityNodeInfo.chromeRole"
    private const val EXTRA_SUPPLEMENTAL_DESCRIPTION_SUFFIX = "SUPPLEMENTAL_DESCRIPTION_KEY"

    private val DROPDOWN_ROLES = listOf(
        "combobox",
        "combo box",
        "drop down",
        "dropdown",
        "drop-down",
        "listbox",
        "list box",
        "pop up button",
        "popup button",
        "menu button",
        "select",
        "desplegable",
        "lista desplegable",
        "selector",
    )
    private val RADIO_ROLES = listOf("radio button", "radiobutton", "radio")
    private val CHECKBOX_ROLES = listOf("check box", "checkbox", "casilla")
    private val SWITCH_ROLES = listOf("switch", "toggle button", "togglebutton", "interruptor")
    private val OPTION_ROLES = listOf(
        "option", "menu item", "menuitem", "list item", "listitem", "opción", "opcion",
    )
    private val SLIDER_ROLES = listOf("slider", "seek bar", "seekbar", "range", "deslizador")
    private val DATE_ROLES = listOf("date picker", "datepicker", "date", "fecha")
    private val TIME_ROLES = listOf("time picker", "timepicker", "time", "hora")
    private val DATETIME_ROLES = listOf(
        "datetime",
        "date time",
        "date and time",
        "fecha y hora",
        "fecha hora",
    )
    private val SEARCH_ROLES = listOf("searchbox", "search box", "search field", "search")
    private val URL_ROLES = listOf("url", "uri", "website", "link")
    private val FILE_ROLES = listOf("file upload", "fileupload", "upload file", "file input")
    private val BUTTON_ROLES = listOf("button", "boton")
    private val TEXTBOX_ROLES = listOf(
        "edit text", "textbox", "text box", "text field", "text input", "input",
        "search box", "searchbox",
    )

    private val SENSITIVE_KEYWORDS = listOf(
        "terms",
        "términos",
        "terminos",
        "conditions",
        "condiciones",
        "privacy",
        "privacidad",
        "policy",
        "política",
        "politica",
        "consent",
        "consentimiento",
        "gdpr",
        "rgpd",
        "declare",
        "declaro",
        "certify",
        "certifico",
        "authorize",
        "autorizo",
        "background check",
        "verificación de antecedentes",
        "verificacion de antecedentes",
        "marketing",
        "newsletter",
        "boletín",
        "boletin",
        "promotional",
        "promocional",
        "subscribe",
        "suscrib",
        "opt in",
        "opt-in",
        "receive messages",
        "recibir mensajes",
        "comunicaciones comerciales",
        "commercial communications",
        "data processing",
        "tratamiento de datos",
        "protección de datos",
        "proteccion de datos",
        "cookies",
        "disclaimer",
        "aviso legal",
        "signature",
        "firma",
        "gender",
        "género",
        "genero",
        "race",
        "raza",
        "ethnicity",
        "etnia",
        "veteran",
        "veterano",
        "disability",
        "discapacidad",
        "sexual orientation",
        "orientación sexual",
        "orientacion sexual",
        "pronouns",
        "pronombres",
        "equal opportunity",
        "eeo",
        "diversity",
        "diversidad",
    )

    private val AGREEMENT_KEYWORDS = listOf("agree", "acepto", "aceptar", "i accept", "consiento")
    private val AGREEMENT_LEGAL_CONTEXT = listOf(
        "terms",
        "terminos",
        "conditions",
        "condiciones",
        "privacy",
        "privacidad",
        "policy",
        "politica",
        "legal",
        "gdpr",
        "rgpd",
        "cookies",
        "disclaimer",
        "data processing",
        "tratamiento de datos",
        "marketing",
        "newsletter",
        "communications",
        "comunicaciones",
        "messages",
        "mensajes",
    )
    private val EXACT_AGREEMENT_LABELS = setOf(
        "agree",
        "acepto",
        "aceptar",
        "i accept",
        "consiento",
        "consent",
        "autorizo",
        "authorize",
    )

    private val CONTACT_CHANNEL_KEYWORDS = listOf("sms", "whatsapp")
    private val CONTACT_CONSENT_HINTS = listOf(
        "accept",
        "acepto",
        "agree",
        "consent",
        "consiento",
        "subscribe",
        "suscrib",
        "receive",
        "recibir",
        "marketing",
        "promocional",
        "promotional",
        "updates",
        "novedades",
        "messages",
        "mensajes",
        "communications",
        "comunicaciones",
        "opt in",
        "opt-in",
    )

    fun roleDescription(node: AccessibilityNodeInfo): String {
        val extras = node.extras ?: return ""
        val role = extras.getCharSequence(EXTRA_ROLE_DESCRIPTION)?.toString().orEmpty()
        val chromeRole = extras.getCharSequence(EXTRA_CHROME_ROLE)?.toString().orEmpty()
        return listOf(role, chromeRole).filter(String::isNotBlank).joinToString(" ").trim()
    }

    /**
     * Chrome exposes the associated label of WebView form fields in a
     * compat supplementary-description extra (labels are otherwise missing
     * from the accessibility tree).
     */
    fun supplementalDescription(node: AccessibilityNodeInfo): String {
        val extras = runCatching { node.extras }.getOrNull() ?: return ""
        for (key in extras.keySet()) {
            if (!key.endsWith(EXTRA_SUPPLEMENTAL_DESCRIPTION_SUFFIX)) continue
            val text = runCatching { extras.get(key)?.toString() }.getOrNull()
                ?.trim()
                .orEmpty()
            if (text.isNotEmpty()) return text
        }
        return ""
    }

    fun stateDescription(node: AccessibilityNodeInfo): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return ""
        return node.stateDescription?.toString()?.trim().orEmpty()
    }

    @Suppress("DEPRECATION")
    fun isCheckedOrSelected(node: AccessibilityNodeInfo): Boolean =
        node.isChecked || node.isSelected

    fun isOptionRole(node: AccessibilityNodeInfo): Boolean {
        val role = FormHeuristics.normalize(roleDescription(node))
        val className = node.className?.toString().orEmpty()
        return className.contains("CheckedTextView", ignoreCase = true) ||
            OPTION_ROLES.any { role == it || role.contains(it) }
    }

    fun isRadioGroupContainer(node: AccessibilityNodeInfo): Boolean {
        val role = FormHeuristics.normalize(roleDescription(node))
        val className = node.className?.toString().orEmpty()
        return className.contains("RadioGroup", ignoreCase = true) ||
            role.contains("radiogroup") ||
            role.contains("radio group")
    }

    fun isListOptionContainer(node: AccessibilityNodeInfo): Boolean {
        val role = FormHeuristics.normalize(roleDescription(node))
        val className = node.className?.toString().orEmpty()
        return role.contains("listbox") ||
            className.contains("ListView", ignoreCase = true) ||
            className.contains("RecyclerView", ignoreCase = true) ||
            className.contains("ListPopupWindow", ignoreCase = true) ||
            className.contains("DropDownListView", ignoreCase = true)
    }

    fun isSensitiveLabel(label: String): Boolean {
        val normalized = FormHeuristics.normalize(label)
        if (normalized.isEmpty()) return false
        if (normalized in EXACT_AGREEMENT_LABELS) return true
        if (SENSITIVE_KEYWORDS.any { normalized.contains(it) }) return true
        if (AGREEMENT_KEYWORDS.any { normalized.contains(it) } &&
            AGREEMENT_LEGAL_CONTEXT.any { normalized.contains(it) }
        ) {
            return true
        }
        return CONTACT_CHANNEL_KEYWORDS.any { normalized.contains(it) } &&
            CONTACT_CONSENT_HINTS.any { normalized.contains(it) }
    }

    fun isPlaceholderValue(value: String): Boolean =
        FormPlaceholderValues.isPlaceholder(value)

    fun isDropdownStateCollapsedOrExpanded(state: String): Boolean {
        val normalized = FormHeuristics.normalize(state)
        return normalized.contains("collapsed") ||
            normalized.contains("expanded") ||
            normalized.contains("contraído") ||
            normalized.contains("contraido") ||
            normalized.contains("expandido") ||
            normalized.contains("desplegado")
    }

    fun classifyControl(
        className: String,
        roleDescription: String,
        stateDescription: String,
        inputType: Int,
        isEditable: Boolean,
        isCheckable: Boolean,
        isClickable: Boolean,
        isEnabled: Boolean,
        isPassword: Boolean,
        labelAndHint: String,
        viewId: String = "",
    ): FormControlKind {
        if (!isEnabled) return FormControlKind.NONE
        val role = FormHeuristics.normalize(roleDescription)
        val cls = className.lowercase()
        val rawLabelText = labelAndHint.lowercase(Locale.ROOT)
        val labelText = FormHeuristics.normalize(labelAndHint)
        val viewText = FormHeuristics.normalize(viewId)
        val combined = listOf(labelText, viewText)
            .filter(String::isNotBlank)
            .joinToString(" ")

        if (role.contains("hidden") ||
            role.contains("oculto") ||
            cls.contains("hidden") ||
            hasToken(combined, "hidden") ||
            hasToken(combined, "oculto")
        ) {
            return FormControlKind.HIDDEN
        }
        if (isPassword) return FormControlKind.EDITABLE
        if (FILE_ROLES.any { role.contains(it) || cls.contains(it) }) {
            return FormControlKind.FILE
        }
        if (!isEditable && isClickable && FormHeuristics.isFileLabel(combined)) {
            return FormControlKind.FILE
        }
        if (cls.contains("seekbar") || SLIDER_ROLES.any { role.contains(it) }) {
            return FormControlKind.SLIDER
        }
        if (cls.contains("radiobutton") || RADIO_ROLES.any { role.contains(it) }) {
            return FormControlKind.RADIO
        }
        if (cls.contains("switch") ||
            cls.contains("togglebutton") ||
            SWITCH_ROLES.any { role.contains(it) }
        ) {
            return FormControlKind.SWITCH
        }
        if (cls.contains("checkbox") ||
            cls.contains("checkedtextview") ||
            CHECKBOX_ROLES.any { role.contains(it) }
        ) {
            return FormControlKind.CHECKBOX
        }
        if (cls.contains("autocomplete") || cls.contains("multiautocomplete")) {
            return FormControlKind.AUTOCOMPLETE
        }
        if (isEditable && DROPDOWN_ROLES.any { role.contains(it) }) {
            return FormControlKind.AUTOCOMPLETE
        }
        if (cls.contains("spinner") ||
            (DROPDOWN_ROLES.any { role.contains(it) } && (isClickable || !isEditable))
        ) {
            return FormControlKind.SELECT
        }
        if (isDropdownStateCollapsedOrExpanded(stateDescription) && isClickable && !isEditable) {
            return FormControlKind.SELECT
        }
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val placeholderDate = FormFieldHints.looksLikeDatePlaceholder(labelText) ||
            FormFieldHints.looksLikeDatePlaceholder(rawLabelText)
        val placeholderTime = FormFieldHints.looksLikeTimePlaceholder(labelText) ||
            FormFieldHints.looksLikeTimePlaceholder(rawLabelText)
        val dateLike = cls.contains("datepicker") ||
            cls.contains("timepicker") ||
            inputClass == InputType.TYPE_CLASS_DATETIME ||
            (DATE_ROLES.any { roleMatches(role, it) } && (isClickable || isEditable)) ||
            (TIME_ROLES.any { roleMatches(role, it) } && (isClickable || isEditable)) ||
            DATETIME_ROLES.any { hasPhrase(combined, it) } ||
            hasToken(labelText, "fecha") ||
            hasToken(labelText, "date") ||
            placeholderDate ||
            placeholderTime ||
            FormFieldHints.looksLikeTimeLabel(labelText) ||
            hasToken(viewText, "date") ||
            hasToken(viewText, "fecha") ||
            FormFieldHints.looksLikeTimeLabel(viewText)
        if (dateLike) {
            val variationTime = inputClass == InputType.TYPE_CLASS_DATETIME &&
                variation == InputType.TYPE_DATETIME_VARIATION_TIME
            val explicitTime = variationTime ||
                cls.contains("timepicker") ||
                TIME_ROLES.any { roleMatches(role, it) } ||
                placeholderTime ||
                FormFieldHints.looksLikeTimeLabel(labelText) ||
                FormFieldHints.looksLikeTimeLabel(viewText)
            val explicitDate = cls.contains("datepicker") ||
                DATE_ROLES.any { roleMatches(role, it) } ||
                placeholderDate ||
                hasToken(combined, "date") ||
                hasToken(combined, "fecha")
            val datetimeSignal = DATETIME_ROLES.any {
                role.contains(it) || hasPhrase(combined, it)
            } || (explicitTime && explicitDate)
            return when {
                datetimeSignal -> FormControlKind.DATETIME
                explicitTime -> FormControlKind.TIME
                explicitDate || inputClass == InputType.TYPE_CLASS_DATETIME -> FormControlKind.DATE
                else -> FormControlKind.DATE
            }
        }
        val searchSignal = SEARCH_ROLES.any { role.contains(it) } ||
            hasToken(combined, "search") ||
            hasToken(combined, "buscar") ||
            hasToken(combined, "busqueda")
        if (searchSignal &&
            (isEditable || role.isNotEmpty() || cls.contains("edittext"))
        ) {
            return FormControlKind.SEARCH
        }
        val uriVariation = inputClass == InputType.TYPE_CLASS_TEXT &&
            variation == InputType.TYPE_TEXT_VARIATION_URI
        val urlSignal = uriVariation ||
            URL_ROLES.any { roleMatches(role, it) } ||
            hasToken(combined, "url") ||
            hasToken(combined, "website") ||
            hasToken(combined, "linkedin") ||
            hasToken(combined, "portfolio") ||
            hasToken(combined, "portafolio") ||
            hasToken(combined, "github") ||
            hasToken(combined, "homepage") ||
            hasPhrase(combined, "sitio web") ||
            hasPhrase(combined, "pagina web")
        if (urlSignal &&
            (isEditable || role.isNotEmpty() || cls.contains("edittext"))
        ) {
            return FormControlKind.URL
        }
        if (isEditable ||
            cls.contains("edittext") ||
            TEXTBOX_ROLES.any { role.contains(it) }
        ) {
            return FormControlKind.EDITABLE
        }
        if (isCheckable) {
            return FormControlKind.CHECKBOX
        }
        val buttonRole = BUTTON_ROLES.any { roleMatches(role, it) } ||
            role.contains("submit") ||
            role.contains("reset")
        val buttonClass = cls.contains("button") && !cls.contains("togglebutton")
        if (buttonRole || buttonClass) {
            if (role.contains("submit") || FormHeuristics.isSubmitLabel(labelAndHint)) {
                return FormControlKind.SUBMIT
            }
            if (role.contains("reset") || FormHeuristics.isResetLabel(labelAndHint)) {
                return FormControlKind.RESET
            }
            return FormControlKind.BUTTON
        }
        if (isClickable && looksLikeCustomDropdown(cls, labelAndHint)) {
            return FormControlKind.SELECT
        }
        return FormControlKind.NONE
    }

    private fun roleMatches(role: String, candidate: String): Boolean =
        role == candidate ||
            role.startsWith("$candidate ") ||
            role.endsWith(" $candidate") ||
            role.contains(" $candidate ")

    private fun hasToken(text: String, token: String): Boolean {
        if (text.isEmpty() || token.isEmpty()) return false
        var index = text.indexOf(token)
        while (index >= 0) {
            val startOk = index == 0 || !text[index - 1].isLetterOrDigit()
            val end = index + token.length
            val endOk = end >= text.length || !text[end].isLetterOrDigit()
            if (startOk && endOk) return true
            index = text.indexOf(token, index + 1)
        }
        return false
    }

    private fun hasPhrase(text: String, phrase: String): Boolean =
        phrase.isNotEmpty() && text.contains(phrase)

    private fun looksLikeCustomDropdown(classNameLower: String, labelAndHint: String): Boolean {
        if (classNameLower.contains("spinner")) return false
        val normalized = FormHeuristics.normalize(labelAndHint)
        if (normalized.isEmpty()) return false
        if (FormPlaceholderValues.startsWithDropdownPlaceholder(normalized)) return true
        if (FormFieldHints.isSelectLikeLabel(normalized)) return true
        return classNameLower.contains("button") && (
            normalized.startsWith("select ") ||
                normalized.startsWith("choose ") ||
                normalized.startsWith("seleccionar ")
            )
    }
}
