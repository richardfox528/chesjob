package com.rich.chester_app.capture

internal object FormFieldHints {
    private val FIRST_NAME_IDS = setOf(
        "first",
        "first name",
        "firstname",
        "fname",
        "given name",
        "givenname",
    )
    private val LAST_NAME_IDS = setOf(
        "last",
        "last name",
        "lastname",
        "lname",
        "family name",
        "familyname",
        "surname",
    )
    private val NON_PERSON_NAME_TERMS = listOf(
        "empresa",
        "company",
        "organizacion",
        "organization",
        "negocio",
        "business",
        "usuario",
        "user",
        "archivo",
        "file",
        "proyecto",
        "project",
        "producto",
        "product",
        "ciudad",
        "city",
        "pais",
        "country",
        "emergencia",
        "emergency",
        "referencia",
        "reference",
        "familiar",
        "family",
        "contacto",
        "contact",
    )
    private val WEBSITE_TERMS = listOf(
        "website",
        "portafolio",
        "portfolio",
        "github",
        "homepage",
        "linkedin",
    )
    private val SELECT_LIKE_LABELS = listOf(
        "modalidad",
        "modality",
        "disponibilidad",
        "availability",
        "nivel",
        "level",
        "idioma",
        "language",
        "ingles",
        "english",
        "pais",
        "country",
        "ciudad",
        "city",
        "provincia",
        "province",
        "estado",
        "state",
        "region",
        "sector",
        "industria",
        "industry",
        "area",
        "tipo",
        "type",
        "modelo",
        "model",
        "plan",
        "fuente",
        "source",
        "como nos conociste",
        "how did you hear",
    )
    private val SELECT_LIKE_NORMALIZED = SELECT_LIKE_LABELS.map(FormHeuristics::normalize)

    fun isSelectLikeLabel(label: String): Boolean {
        val normalized = FormHeuristics.normalize(label)
        return normalized.isNotEmpty() && SELECT_LIKE_NORMALIZED.any { keyword ->
            normalized == keyword ||
                    normalized.startsWith("$keyword ") ||
                    normalized.endsWith(" $keyword") ||
                    normalized.contains(" $keyword ")
        }
    }

    fun isFirstNameId(normalizedId: String): Boolean = normalizedId in FIRST_NAME_IDS

    fun isLastNameId(normalizedId: String): Boolean = normalizedId in LAST_NAME_IDS

    fun isPersonNameContext(text: String): Boolean =
        NON_PERSON_NAME_TERMS.none { hasWord(text, it) }

    fun classifyUrlHint(text: String): FormFieldKind =
        hasWebsiteHint(text) ?: FormFieldKind.URL

    fun hasWebsiteHint(text: String): FormFieldKind? = when {
        text.contains("linkedin") -> FormFieldKind.LINKEDIN
        WEBSITE_TERMS.any { hasWord(text, it) } ||
            text.contains("sitio web") ||
            text.contains("pagina web") -> FormFieldKind.WEBSITE
        else -> null
    }

    fun isFirstNameText(text: String, idText: String): Boolean =
        idText in FIRST_NAME_IDS ||
            text.contains("first name") ||
            text.contains("firstname") ||
            text.contains("fname") ||
            text.contains("given name") ||
            text.contains("givenname") ||
            text.contains("primer nombre") ||
            text.contains("nombres") ||
            text.contains("nombre(s)") ||
            (text.contains("nombre") && !text.contains("apellido") && !text.contains("completo"))

    fun isLastNameText(text: String, idText: String): Boolean =
        idText in LAST_NAME_IDS ||
            text.contains("last name") ||
            text.contains("lastname") ||
            text.contains("lname") ||
            text.contains("family name") ||
            text.contains("familyname") ||
            text.contains("surname") ||
            text.contains("apellido") ||
            text.contains("apellidos") ||
            text.contains("primer apellido") ||
            text.contains("segundo apellido") ||
            text.contains("apellido(s)")

    fun classifyAddressOrLocation(text: String): FormFieldKind? = when {
        text.contains("direccion") ||
            text.contains("address") ||
            text.contains("domicilio") ||
            text.contains("residencia") -> FormFieldKind.ADDRESS
        text.contains("location") || text.contains("ubicacion") -> FormFieldKind.LOCATION
        else -> null
    }

    fun isPasswordHint(text: String): Boolean {
        if (hasWord(text, "password") ||
            hasWord(text, "contrasena") ||
            hasWord(text, "passcode")
        ) {
            return true
        }
        if (!hasWord(text, "clave")) return false
        return !text.contains("palabras clave") && !text.contains("palabra clave")
    }

    fun isNumberHint(text: String): Boolean {
        val directWords = listOf(
            "years",
            "anos",
            "number",
            "numero",
            "age",
            "edad",
            "quantity",
            "cantidad",
            "postal",
            "zip",
            "dni",
            "cedula",
            "passport",
            "pasaporte",
        )
        if (directWords.any { hasWord(text, it) } || text.contains("years")) return true
        if (text.contains("documento") ||
            text.contains("document") ||
            text.contains("identificacion") ||
            text.contains("identification")
        ) {
            return true
        }
        val experienceHint = hasWord(text, "experiencia") || hasWord(text, "experience")
        return experienceHint && (hasWord(text, "anos") ||
                hasWord(text, "years") ||
                text.contains("cuanto") ||
                text.contains("cuanta") ||
                text.contains("how many"))
    }

    fun looksLikeDatePlaceholder(text: String): Boolean =
        text.contains("dd/mm") ||
            text.contains("mm/dd") ||
            text.contains("yyyy/mm") ||
            text.contains("aaaa/mm") ||
            text.contains("yyyy-mm") ||
            text.contains("aaaa-mm") ||
            text.contains("yyyy.mm") ||
            text.contains("aaaa.mm") ||
            text.contains("dd-mm") ||
            text.contains("mm-dd") ||
            text.contains("dd.mm") ||
            text.contains("mm.dd") ||
            text.contains("dd mm") ||
            text.contains("dia/mes") ||
            text.contains("day/month") ||
            text.contains("ano/mes") ||
            text.contains("year/month")

    fun looksLikeTimePlaceholder(text: String): Boolean =
        text.contains("hh:mm") ||
            text.contains("hh:mm:ss") ||
            text.contains("--:--") ||
            text.contains("hh mm")

    fun classifyButtonKind(label: String): FormFieldKind = when {
        FormHeuristics.isSubmitLabel(label) -> FormFieldKind.SUBMIT
        FormHeuristics.isResetLabel(label) -> FormFieldKind.RESET
        else -> FormFieldKind.BUTTON
    }

    fun hasWord(text: String, word: String): Boolean {
        if (text.isEmpty() || word.isEmpty()) return false
        var index = text.indexOf(word)
        while (index >= 0) {
            val startOk = index == 0 || !text[index - 1].isLetterOrDigit()
            val end = index + word.length
            val endOk = end >= text.length || !text[end].isLetterOrDigit()
            if (startOk && endOk) return true
            index = text.indexOf(word, index + 1)
        }
        return false
    }

    fun looksLikeTimeLabel(label: String): Boolean {
        if (label.isEmpty() || label.length > 40) return false
        if (!hasWord(label, "time") && !hasWord(label, "hora")) return false
        if (label.contains("part time") ||
            label.contains("full time") ||
            label.contains("half time") ||
            label.contains("time management") ||
            label.contains("time zone") ||
            label.contains("time off") ||
            label.contains("zona horaria") ||
            label.contains("tiempo completo") ||
            label.contains("medio tiempo") ||
            label.contains("tiempo parcial")
        ) {
            return false
        }
        val questionPrefixes = listOf(
            "describe",
            "explain",
            "why",
            "how",
            "what",
            "tell",
            "cuentanos",
            "por que",
            "como",
            "que",
        )
        return questionPrefixes.none { label == it || label.startsWith("$it ") }
    }

    fun classifySelectHint(text: String): FormFieldKind? = when {
        text.contains("pais") || text.contains("country") || text.contains("nacionalidad") || text.contains("nationality") -> FormFieldKind.COUNTRY
        text.contains("ciudad") || text.contains("city") || text.contains("town") || text.contains("municipio") -> FormFieldKind.CITY
        text.contains("direccion") || text.contains("address") || text.contains("domicilio") -> FormFieldKind.ADDRESS
        text.contains("location") || text.contains("ubicacion") -> FormFieldKind.LOCATION
        else -> null
    }

}
