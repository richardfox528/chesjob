package com.rich.chester_app.capture

import android.text.InputType
import java.text.Normalizer
import java.util.Locale

internal object FormHeuristics {
    private val NEXT_LABELS = listOf(
        "siguiente",
        "next",
        "continuar",
        "continue",
        "avanzar",
        "weiter",
    )
    private val SUBMIT_LABELS = listOf(
        "enviar",
        "submit",
        "aplicar",
        "apply",
        "postular",
        "solicitar",
        "send application",
        "enviar solicitud",
        "enviar postulacion",
        "enviar mensaje",
        "send message",
        "send",
        "save",
        "guardar",
        "finalizar",
        "finish",
        "terminar",
    )
    private val LOGIN_LABELS = listOf(
        "iniciar sesion",
        "sign in",
        "log in",
        "login",
        "ingresar",
        "registrarse",
        "sign up",
        "crear cuenta",
        "create account",
        "register",
    )
    private val CAPTCHA_LABELS = listOf(
        "captcha",
        "recaptcha",
        "hcaptcha",
        "no soy un robot",
        "i'm not a robot",
        "im not a robot",
        "verify you are human",
        "verifica que eres humano",
    )
    private val RESET_LABELS = listOf(
        "reset",
        "reset form",
        "clear",
        "clear form",
        "restablecer",
        "limpiar",
        "limpiar formulario",
        "reiniciar",
    )
    private val FILE_LABELS = listOf(
        "subir cv",
        "upload cv",
        "upload resume",
        "attach resume",
        "adjuntar cv",
        "subir hoja de vida",
        "upload file",
        "subir archivo",
        "cargar archivo",
        "cargar cv",
        "attach file",
        "adjuntar archivo",
        "resume/cv",
        "resume / cv",
        "cv/pdf",
        "cv / pdf",
        "curriculum vitae",
        "choose file",
        "seleccionar archivo",
        "selecciona archivo",
        "elegir archivo",
        "browse",
        "examinar",
        "attach",
        "adjuntar",
        "upload",
    )
    private val JOB_SIGNALS = listOf(
        "aplicar",
        "apply",
        "postular",
        "application",
        "solicitud",
        "vacante",
        "job",
        "empleo",
        "trabajo",
        "curriculum",
        "resume",
        "candidato",
        "candidate",
        "linkedin",
        "github",
        "portfolio",
        "portafolio",
        "empresa",
        "company",
        "cargo",
        "position",
        "nombre",
        "name",
        "correo",
        "email",
        "telefono",
        "phone",
        "experiencia",
        "experience",
        "salario",
        "salary",
        "disponibilidad",
        "availability",
        "reubicacion",
        "relocation",
        "remoto",
        "remote",
        "hibrido",
        "hybrid",
        "presencial",
        "onsite",
        "habilidades",
        "skills",
        "educacion",
        "education",
        "universidad",
        "degree",
        "titulo",
        "carta",
        "cover letter",
        "autorizacion",
        "authorization",
    )
    private val LOGIN_SCREEN_SIGNALS = listOf(
        "sign in",
        "log in",
        "iniciar sesion",
        "create account",
        "crear cuenta",
        "sign up",
        "registrarse",
        "forgot password",
        "olvide mi contrasena",
        "recuperar contrasena",
    )
    private val DIACRITICS_RE = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val WHITESPACE_RE = Regex("\\s+")
    private val NON_ALNUM_RE = Regex("[^a-z0-9 ]")
    private val EMAIL_PATTERN = Regex("[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}")

    private val NEXT_NORMALIZED = NEXT_LABELS.map(::normalize)
    private val SUBMIT_NORMALIZED = SUBMIT_LABELS.map(::normalize)
    private val LOGIN_NORMALIZED = LOGIN_LABELS.map(::normalize)
    private val RESET_NORMALIZED = RESET_LABELS.map(::normalize)
    private val CAPTCHA_NORMALIZED = CAPTCHA_LABELS.map(::normalize)
    private val FILE_NORMALIZED = FILE_LABELS.map(::normalize)
    private val JOB_SIGNALS_NORMALIZED = JOB_SIGNALS.map(::normalize)
    private val LOGIN_SCREEN_NORMALIZED = LOGIN_SCREEN_SIGNALS.map(::normalize)

    fun isNextLabel(label: String): Boolean = matches(label, NEXT_NORMALIZED, exactOnly = true)

    fun isSubmitLabel(label: String): Boolean = matches(label, SUBMIT_NORMALIZED, exactOnly = true)

    fun isLoginLabel(label: String): Boolean = matches(label, LOGIN_NORMALIZED, exactOnly = true)

    fun isResetLabel(label: String): Boolean = matches(label, RESET_NORMALIZED, exactOnly = true)

    fun isLoginScreen(text: String): Boolean {
        val normalizedText = normalize(text)
        return normalizedText.isNotEmpty() &&
            LOGIN_SCREEN_NORMALIZED.any { normalizedText.contains(it) }
    }

    fun isCaptchaLabel(label: String): Boolean {
        val normalized = normalize(label)
        return normalized.isNotEmpty() && CAPTCHA_NORMALIZED.any { normalized.contains(it) }
    }

    fun isFileLabel(label: String): Boolean = matches(label, FILE_NORMALIZED, exactOnly = false)

    fun hasJobSignal(text: String): Boolean {
        val normalizedText = normalize(text)
        return normalizedText.isNotEmpty() &&
            JOB_SIGNALS_NORMALIZED.any { normalizedText.contains(it) }
    }

    fun classify(
        fieldCount: Int,
        hasNext: Boolean,
        hasSubmit: Boolean,
        hasLogin: Boolean,
        hasJobSignal: Boolean,
        hasPassword: Boolean = false,
    ): FormType {
        if (fieldCount <= 0) return FormType.NONE
        if (hasPassword) return FormType.NONE
        if (hasLogin && !hasSubmit) return FormType.NONE
        if (hasNext) {
            return if (fieldCount <= 2 && !hasSubmit) FormType.STEP_BY_STEP else FormType.MIXED
        }
        if (hasSubmit && fieldCount >= 2) return FormType.FULL_PAGE
        if (hasSubmit && hasJobSignal) return FormType.FULL_PAGE
        if (fieldCount >= 4 && hasJobSignal) return FormType.FULL_PAGE
        return FormType.NONE
    }

    fun classifyField(
        label: String,
        viewId: String,
        inputType: Int,
        className: String,
        isPassword: Boolean,
        enabled: Boolean = true,
        controlKind: FormControlKind = FormControlKind.NONE,
    ): FormFieldKind {
        val rawId = viewId.substringAfterLast('/').substringAfterLast(':')
        val rawLabelText = label.lowercase(Locale.ROOT)
        val labelText = normalize(label)
        val idText = normalize(rawId)
        val text = normalize("$label $rawId")
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val inputVariation = inputType and InputType.TYPE_MASK_VARIATION
        if (isPassword ||
            FormFieldHints.isPasswordHint(text) ||
            (inputClass == InputType.TYPE_CLASS_TEXT &&
                (inputVariation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    inputVariation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (inputClass == InputType.TYPE_CLASS_NUMBER &&
                inputVariation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        ) {
            return FormFieldKind.PASSWORD
        }
        if (!enabled) return FormFieldKind.UNKNOWN
        if (text.contains("captcha") || text.contains("robot")) {
            return FormFieldKind.UNKNOWN
        }
        when (controlKind) {
            FormControlKind.SLIDER -> return FormFieldKind.SLIDER
            FormControlKind.RADIO -> return FormFieldKind.RADIO
            FormControlKind.CHECKBOX -> return FormFieldKind.CHECKBOX
            FormControlKind.SWITCH -> return FormFieldKind.SWITCH
            FormControlKind.TIME -> return FormFieldKind.TIME
            FormControlKind.DATETIME -> return FormFieldKind.DATETIME
            FormControlKind.DATE -> return FormFieldKind.DATE
            FormControlKind.SEARCH -> return FormFieldKind.SEARCH
            FormControlKind.URL -> return FormFieldHints.classifyUrlHint(text)
            FormControlKind.FILE -> return FormFieldKind.FILE
            FormControlKind.HIDDEN -> return FormFieldKind.HIDDEN
            FormControlKind.SUBMIT -> return FormFieldKind.SUBMIT
            FormControlKind.RESET -> return FormFieldKind.RESET
            FormControlKind.BUTTON -> return FormFieldHints.classifyButtonKind(label)
            FormControlKind.SELECT -> {
                return FormFieldHints.classifySelectHint(text) ?: FormFieldKind.SELECT
            }
            FormControlKind.AUTOCOMPLETE -> {
                return FormFieldKind.AUTOCOMPLETE
            }
            else -> Unit
        }
        if (className.contains("Spinner", ignoreCase = true)) {
            return FormFieldHints.classifySelectHint(text) ?: FormFieldKind.SELECT
        }
        if (className.contains("CheckBox", ignoreCase = true)) return FormFieldKind.CHECKBOX
        if (className.contains("RadioButton", ignoreCase = true)) return FormFieldKind.RADIO
        if (className.contains("Switch", ignoreCase = true) ||
            className.contains("ToggleButton", ignoreCase = true)
        ) {
            return FormFieldKind.SWITCH
        }
        if (className.contains("AutoComplete", ignoreCase = true)) {
            return FormFieldKind.AUTOCOMPLETE
        }
        if (className.contains("SeekBar", ignoreCase = true)) return FormFieldKind.SLIDER
        if (className.contains("TimePicker", ignoreCase = true)) return FormFieldKind.TIME
        if (className.contains("DatePicker", ignoreCase = true)) return FormFieldKind.DATE

        if (text.contains("email") ||
            text.contains("correo") ||
            text.contains("e mail") ||
            FormFieldHints.hasWord(text, "mail") ||
            EMAIL_PATTERN.containsMatchIn(text) ||
            (inputClass == InputType.TYPE_CLASS_TEXT &&
                (inputVariation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    inputVariation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS))
        ) {
            return FormFieldKind.EMAIL
        }
        if (text.contains("phone") ||
            text.contains("telefono") ||
            FormFieldHints.hasWord(text, "mobile") ||
            FormFieldHints.hasWord(text, "celular") ||
            FormFieldHints.hasWord(text, "movil") ||
            FormFieldHints.hasWord(text, "tel") ||
            FormFieldHints.hasWord(text, "whatsapp") ||
            inputClass == InputType.TYPE_CLASS_PHONE
        ) {
            return FormFieldKind.PHONE
        }
        if (FormFieldHints.hasWord(text, "search") ||
            FormFieldHints.hasWord(text, "buscar") ||
            FormFieldHints.hasWord(text, "busqueda")
        ) {
            return FormFieldKind.SEARCH
        }
        FormFieldHints.hasWebsiteHint(text)?.let { return it }
        val urlVariation = inputClass == InputType.TYPE_CLASS_TEXT &&
            inputVariation == InputType.TYPE_TEXT_VARIATION_URI
        if (urlVariation ||
            FormFieldHints.hasWord(text, "url") ||
            FormFieldHints.hasWord(text, "uri") ||
            FormFieldHints.hasWord(text, "web")
        ) {
            return FormFieldHints.classifyUrlHint(text)
        }
        if (text.contains("salary") ||
            text.contains("salario") ||
            text.contains("pretension") ||
            text.contains("compensacion") ||
            text.contains("sueldo")
        ) {
            return FormFieldKind.SALARY
        }
        val datetimeClass = inputClass == InputType.TYPE_CLASS_DATETIME
        val timeClass = datetimeClass &&
            inputVariation == InputType.TYPE_DATETIME_VARIATION_TIME
        val datetimeHint = text.contains("fecha y hora") ||
            text.contains("date and time") ||
            text.contains("fecha hora") ||
            text.contains("datetime") ||
            text.contains("fechahora")
        val timeHint = FormFieldHints.looksLikeTimeLabel(idText) ||
            FormFieldHints.looksLikeTimeLabel(labelText) ||
            FormFieldHints.looksLikeTimePlaceholder(text) ||
            FormFieldHints.looksLikeTimePlaceholder(rawLabelText) ||
            timeClass
        val dateHint = FormFieldHints.hasWord(text, "fecha") ||
            FormFieldHints.hasWord(text, "date") ||
            text.contains("birthdate") ||
            text.contains("dateofbirth") ||
            text.contains("fechadenacimiento") ||
            FormFieldHints.hasWord(text, "nacimiento") ||
            FormFieldHints.hasWord(text, "birthday") ||
            FormFieldHints.looksLikeDatePlaceholder(text) ||
            FormFieldHints.looksLikeDatePlaceholder(rawLabelText) ||
            (datetimeClass && !timeClass)
        if (datetimeHint || (timeHint && dateHint && !timeClass)) {
            return FormFieldKind.DATETIME
        }
        if (timeHint) {
            return FormFieldKind.TIME
        }
        if (dateHint) {
            return FormFieldKind.DATE
        }
        if (FormFieldHints.isNumberHint(text) ||
            inputClass == InputType.TYPE_CLASS_NUMBER
        ) {
            return FormFieldKind.NUMBER
        }
        if (FormFieldHints.isPersonNameContext(text)) {
            val explicitFullName = text.contains("full name") ||
                text.contains("fullname") ||
                text.contains("nombre completo") ||
                text.contains("nombre y apellido") ||
                text.contains("nombres y apellidos") ||
                text.contains("candidate name") ||
                text.contains("applicant name") ||
                labelText == "john doe" ||
                labelText == "jane doe" ||
                labelText == "juan perez"
            val genericName = labelText == "name" ||
                labelText == "your name" ||
                (labelText.isBlank() && idText == "name")
            if (explicitFullName ||
                (genericName &&
                    !FormFieldHints.isFirstNameId(idText) &&
                    !FormFieldHints.isLastNameId(idText))
            ) {
                return FormFieldKind.FULL_NAME
            }
            if (FormFieldHints.isFirstNameText(text, idText)) return FormFieldKind.FIRST_NAME
            if (FormFieldHints.isLastNameText(text, idText)) return FormFieldKind.LAST_NAME
        }
        if (text.contains("pais") ||
            text.contains("country") ||
            text.contains("nacionalidad") ||
            text.contains("nationality")
        ) {
            return FormFieldKind.COUNTRY
        }
        if (text.contains("ciudad") ||
            text.contains("city") ||
            text.contains("town") ||
            text.contains("municipio") ||
            text.contains("poblacion")
        ) {
            return FormFieldKind.CITY
        }
        FormFieldHints.classifyAddressOrLocation(text)?.let { return it }
        val isMultiline = inputClass == InputType.TYPE_CLASS_TEXT &&
            (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val isLongQuestion = label.trim().length > 30 &&
            (label.contains('?') || label.contains('¿'))
        val looksOpen = isMultiline ||
            isLongQuestion ||
            text.contains("message") ||
            text.contains("mensaje") ||
            text.contains("cover letter") ||
            text.contains("carta") ||
            text.contains("motivacion") ||
            text.contains("pregunta") ||
            text.contains("question") ||
            text.contains("describe") ||
            text.contains("cuentanos") ||
            text.contains("por que") ||
            text.contains("why") ||
            text.contains("resumen") ||
            text.contains("summary")
        if (looksOpen) return FormFieldKind.OPEN_TEXT
        return FormFieldKind.SHORT_TEXT
    }

    private fun matches(
        label: String,
        normalizedCandidates: List<String>,
        exactOnly: Boolean,
    ): Boolean {
        val normalizedLabel = normalize(label)
        if (normalizedLabel.isEmpty()) return false
        val compactLabel by lazy { NON_ALNUM_RE.replace(normalizedLabel, "").trim() }
        return normalizedCandidates.any { cleanCandidate ->
            if (exactOnly) {
                normalizedLabel == cleanCandidate ||
                    normalizedLabel.startsWith("$cleanCandidate ") ||
                    normalizedLabel.endsWith(" $cleanCandidate") ||
                    compactLabel == cleanCandidate
            } else {
                containsPhrase(normalizedLabel, cleanCandidate)
            }
        }
    }

    private fun containsPhrase(text: String, phrase: String): Boolean {
        if (phrase.isEmpty()) return false
        var index = text.indexOf(phrase)
        while (index >= 0) {
            val startOk = index == 0 || !text[index - 1].isLetterOrDigit()
            val end = index + phrase.length
            val endOk = end >= text.length || !text[end].isLetterOrDigit()
            if (startOk && endOk) return true
            index = text.indexOf(phrase, index + 1)
        }
        return false
    }

    fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
        return DIACRITICS_RE.replace(decomposed, "")
            .lowercase(Locale.ROOT)
            .replace('\u00A0', ' ')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(WHITESPACE_RE, " ")
            .trim()
    }
}

