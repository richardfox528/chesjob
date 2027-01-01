package com.rich.chester_app.capture

import java.util.Locale

internal data class FormCvProfile(
    val fullName: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val phone: String = "",
    val linkedin: String = "",
    val website: String = "",
    val location: String = "",
    val address: String = "",
) {
    fun localAnswer(kind: FormFieldKind): String? = when (kind) {
        FormFieldKind.FIRST_NAME -> firstName.ifBlank { fullName.substringBefore(' ').trim() }
            .ifBlank { null }
        FormFieldKind.LAST_NAME -> lastName.ifBlank { fullName.split(' ').drop(1).joinToString(" ").trim() }
            .ifBlank { null }
        FormFieldKind.FULL_NAME -> fullName.ifBlank { null }
        FormFieldKind.EMAIL -> email.ifBlank { null }
        FormFieldKind.PHONE -> phone.ifBlank { null }
        FormFieldKind.LINKEDIN -> linkedin.ifBlank { null }
        FormFieldKind.WEBSITE, FormFieldKind.URL -> website.ifBlank { null }
        FormFieldKind.LOCATION -> location.ifBlank { null }
        FormFieldKind.ADDRESS -> address.ifBlank { null }
        FormFieldKind.CITY -> city().ifBlank { null }
        FormFieldKind.COUNTRY -> country().ifBlank { null }
        else -> null
    }

    fun city(): String {
        val clean = location.trim()
        if (clean.isEmpty()) return ""
        val candidate = clean.substringBefore(',').substringBefore('-').trim()
        if (candidate.isEmpty() || resolveKnownCountry(candidate) != null) return ""
        return candidate
    }

    fun country(): String {
        val clean = location.trim()
        if (clean.contains(',')) {
            val candidate = clean.substringAfterLast(',').trim()
            if (candidate.isNotBlank()) return candidate
        }
        if (clean.isNotBlank()) {
            val resolved = resolveKnownCountry(clean)
            if (resolved != null) return resolved
        }
        val phoneCountry = countryFromPhone(phone)
        if (phoneCountry != null) return phoneCountry

        return ""
    }

    companion object {
        private val EMAIL_RE = Regex(
            "[A-Za-z0-9._%+-]+[ \\t]*@[ \\t]*[A-Za-z0-9-]+(?:[ \\t]*\\.[ \\t]*[A-Za-z0-9-]+)+",
        )
        private val WHITESPACE_RE = Regex("[ \\t]+")
        private val LOCATION_PAIR_RE = Regex(
            "^[\\p{L}][\\p{L} .'-]{1,40}(?:,\\s*[\\p{L}][\\p{L} .'-]{1,40}){1,3}$",
        )
        private val LINKEDIN_RE = Regex(
            "(?:https?://)?(?:[a-z]{2,3}\\.)?linkedin\\.com/in/[\\p{L}0-9_\\-.%]+/?",
            RegexOption.IGNORE_CASE,
        )
        private val WEBSITE_RE = Regex(
            "(?<![A-Za-z0-9@._-])(?:https?://)?(?:www\\.)?(?:github\\.com|gitlab\\.com|behance\\.net|dribbble\\.com|[\\p{L}0-9-]+\\.(?:dev|io|me|com|net|org))/?[\\p{L}0-9_./%-]*",
            RegexOption.IGNORE_CASE,
        )
        private val PHONE_RE = Regex("\\+?\\d[\\d\\s().-]{6,}\\d")
        private val YEAR_RANGE_RE = Regex(
            "^(?:19|20)\\d{2}\\s*[-–—./]\\s*(?:19|20)\\d{2}$",
        )
        private val ADDRESS_RE = Regex(
            "(?:direcci[oó]n|address|domicilio)\\s*[:\\-]\\s*([^\\n]{3,120})",
            RegexOption.IGNORE_CASE,
        )
        private val LOCATION_RE = Regex(
            "(?:ubicaci[oó]n|location|ciudad|city|residencia|pa[íi]s|country)\\s*[:\\-]\\s*([^\\n]{2,80})",
            RegexOption.IGNORE_CASE,
        )
        private val NAME_PREFIX_RE = Regex(
            "^(?:nombre\\s+completo|nombres?\\s+y\\s+apellidos?|nombres?|apellidos?|nombre|name|applicant|candidato|full\\s+name)\\s*[:\\-]\\s*",
            RegexOption.IGNORE_CASE,
        )
        private val JOB_TITLE_WORDS = listOf(
            "desarrollador",
            "developer",
            "engineer",
            "ingeniero",
            "analyst",
            "analista",
            "designer",
            "diseñador",
            "disenador",
            "manager",
            "gerente",
            "consultant",
            "consultor",
            "specialist",
            "especialista",
            "architect",
            "arquitecto",
            "programmer",
            "programador",
            "scientist",
            "senior",
            "junior",
            "lead",
            "intern",
            "practicante",
        )

        private val KNOWN_COUNTRIES = listOf(
            "Colombia", "México", "España", "Estados Unidos", "United States", "Argentina",
            "Chile", "Perú", "Venezuela", "Ecuador", "Guatemala", "Costa Rica", "El Salvador",
            "Honduras", "Nicaragua", "Panamá", "Bolivia", "Paraguay", "Uruguay", "Brasil",
            "Canada", "Canadá", "United Kingdom", "Reino Unido", "Germany", "Alemania",
            "France", "Francia", "Italy", "Italia",
        )

        private fun resolveKnownCountry(text: String): String? {
            val norm = FormHeuristics.normalize(text)
            for (country in KNOWN_COUNTRIES) {
                if (FormHeuristics.normalize(country) == norm) return country
            }
            return null
        }

        private fun countryFromPhone(phone: String): String? {
            val digits = phone.replace(Regex("[^0-9+]"), "")
            return when {
                digits.startsWith("+57") -> "Colombia"
                digits.startsWith("+52") -> "México"
                digits.startsWith("+34") -> "España"
                digits.startsWith("+1") -> "United States"
                digits.startsWith("+54") -> "Argentina"
                digits.startsWith("+56") -> "Chile"
                digits.startsWith("+51") -> "Perú"
                digits.startsWith("+58") -> "Venezuela"
                digits.startsWith("+593") -> "Ecuador"
                digits.startsWith("+502") -> "Guatemala"
                digits.startsWith("+506") -> "Costa Rica"
                digits.startsWith("+503") -> "El Salvador"
                digits.startsWith("+504") -> "Honduras"
                digits.startsWith("+505") -> "Nicaragua"
                digits.startsWith("+507") -> "Panamá"
                digits.startsWith("+591") -> "Bolivia"
                digits.startsWith("+595") -> "Paraguay"
                digits.startsWith("+598") -> "Uruguay"
                digits.startsWith("+55") -> "Brasil"
                digits.startsWith("+44") -> "United Kingdom"
                digits.startsWith("+49") -> "Germany"
                digits.startsWith("+33") -> "France"
                digits.startsWith("+39") -> "Italy"
                else -> null
            }
        }

        private fun findContactLocation(lines: List<String>): String {
            for (line in lines.take(12)) {
                val looksContact = line.contains('|') || line.contains('@') ||
                    line.any(Char::isDigit)
                if (!looksContact) continue
                for (segment in line.split('|')) {
                    val candidate = segment.trim().trimEnd(',', ';')
                    if (candidate.length > 80 || !candidate.contains(',')) continue
                    if (candidate.any(Char::isDigit) ||
                        candidate.contains('@') ||
                        candidate.contains("http", ignoreCase = true)
                    ) {
                        continue
                    }
                    if (!LOCATION_PAIR_RE.matches(candidate)) continue
                    val country = candidate.substringAfterLast(',').trim()
                    if (resolveKnownCountry(country) != null || line.contains('|')) {
                        return candidate
                    }
                }
            }
            return ""
        }

        private fun scanCountryInCvText(cvText: String): String? {
            val norm = FormHeuristics.normalize(cvText)
            for (country in KNOWN_COUNTRIES) {
                val cNorm = FormHeuristics.normalize(country)
                if (Regex("(?<![a-z0-9])${Regex.escape(cNorm)}(?![a-z0-9])").containsMatchIn(norm)) {
                    return country
                }
            }
            return null
        }

        fun fromCvText(cvText: String): FormCvProfile {
            val lines = cvText.lines()
                .map { it.trim() }
                .filter(String::isNotEmpty)
            val email = EMAIL_RE.find(cvText)?.value
                ?.replace(WHITESPACE_RE, "")
                .orEmpty()
            val linkedin = LINKEDIN_RE.find(cvText)?.value?.let { value ->
                if (value.startsWith("http", ignoreCase = true)) value else "https://$value"
            }.orEmpty()
            val website = WEBSITE_RE.findAll(cvText)
                .map { it.value.trimEnd('.', ',', ';', ')') }
                .firstOrNull { value ->
                    value.isNotBlank() &&
                        !value.contains("linkedin.com", ignoreCase = true) &&
                        !value.contains("@") &&
                        (value.startsWith("http", ignoreCase = true) ||
                            value.contains("github.com", ignoreCase = true) ||
                            value.contains("gitlab.com", ignoreCase = true) ||
                            value.contains(".dev", ignoreCase = true) ||
                            value.contains(".io", ignoreCase = true))
                }
                .orEmpty()
                .let { value ->
                    if (value.isNotBlank() && !value.startsWith("http", ignoreCase = true)) {
                        "https://$value"
                    } else {
                        value
                    }
                }
            val phone = PHONE_RE.findAll(cvText)
                .map { it.value.trim() }
                .firstOrNull { candidate ->
                    val digits = candidate.count(Char::isDigit)
                    digits in 7..15 &&
                        !candidate.contains("@") &&
                        !YEAR_RANGE_RE.matches(candidate.trim())
                }
                .orEmpty()

            var rawFullName = lines.firstOrNull { line ->
                val lower = line.lowercase(Locale.ROOT)
                val letters = line.count(Char::isLetter)
                letters >= 3 &&
                    line.length <= 70 &&
                    !lower.contains("curriculum") &&
                    !lower.contains("resume") &&
                    !lower.contains("vitae") &&
                    !lower.contains("cv") &&
                    !lower.contains("@") &&
                    !lower.contains("http") &&
                    !lower.contains("www.") &&
                    !line.any(Char::isDigit) &&
                    JOB_TITLE_WORDS.none { lower.contains(it) }
            }.orEmpty()

            rawFullName = NAME_PREFIX_RE.replace(rawFullName, "").trim()
            if (rawFullName.contains('|')) {
                rawFullName = rawFullName.substringBefore('|').trim()
            }

            val nameParts = rawFullName.split(Regex("\\s+")).filter(String::isNotBlank)
            val fullName = nameParts.joinToString(" ")
            val firstName = nameParts.firstOrNull().orEmpty()
            val lastName = nameParts.drop(1).joinToString(" ").trim()

            val address = ADDRESS_RE.find(cvText)?.groupValues?.getOrNull(1)
                ?.trim()
                ?.take(120)
                .orEmpty()

            var location = LOCATION_RE.find(cvText)?.groupValues?.getOrNull(1)
                ?.trim()
                ?.take(80)
                .orEmpty()
            if (location.isEmpty()) {
                location = findContactLocation(lines)
            }

            var extractedCountry = ""
            if (location.contains(',')) {
                extractedCountry = location.substringAfterLast(',').trim()
            }
            if (extractedCountry.isEmpty() && location.isNotBlank()) {
                extractedCountry = resolveKnownCountry(location).orEmpty()
            }
            if (extractedCountry.isEmpty()) {
                extractedCountry = countryFromPhone(phone).orEmpty()
            }
            if (extractedCountry.isEmpty()) {
                extractedCountry = scanCountryInCvText(cvText).orEmpty()
            }

            if (location.isEmpty() && extractedCountry.isNotEmpty()) {
                location = extractedCountry
            } else if (location.isNotEmpty() && extractedCountry.isNotEmpty() && !location.contains(extractedCountry, ignoreCase = true)) {
                location = "$location, $extractedCountry"
            }

            return FormCvProfile(
                fullName = fullName,
                firstName = firstName,
                lastName = lastName,
                email = email,
                phone = phone,
                linkedin = linkedin,
                website = website,
                location = location,
                address = address,
            )
        }
    }
}

internal object FormValueSanitizer {
    private const val MAX_ANSWER_CHARS = 2000

    fun clean(value: String): String = value
        .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "")
        .trim()
        .take(MAX_ANSWER_CHARS)

    fun isManualSentinel(value: String): Boolean {
        val upper = clean(value).uppercase(Locale.ROOT)
        return upper.contains("PREFIERO_RESPONDER_MANUALMENTE") ||
            upper.contains("NINGUNA_APLICA")
    }
}

