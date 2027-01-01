package com.rich.chester_app.capture

/**
 * Normalizes and matches form option labels and formatted text field values.
 */
internal object FormOptionMatcher {
    fun findBestOptionIndex(answer: String, options: List<String>): Int {
        val target = normalizeOption(answer)
        if (target.isEmpty() || options.isEmpty()) return -1
        val normalizedOptions = options.map(::normalizeOption)

        normalizedOptions.indexOfFirst { it == target }.takeIf { it >= 0 }?.let { return it }
        normalizedOptions.indexOfFirst {
            it.isNotEmpty() && (it.startsWith("$target ") || it.endsWith(" $target"))
        }.takeIf { it >= 0 }?.let { return it }
        normalizedOptions.indexOfFirst {
            it.isNotEmpty() && target.length >= 3 && it.contains(target)
        }.takeIf { it >= 0 }?.let { return it }
        normalizedOptions.indexOfFirst {
            it.isNotEmpty() && it.length >= 3 && target.contains(it)
        }.takeIf { it >= 0 }?.let { return it }

        val isoCode = countryIsoCode(target)
        if (isoCode != null) {
            normalizedOptions.indexOfFirst { opt ->
                opt == isoCode || opt.startsWith("$isoCode ") || opt.endsWith(" $isoCode") || opt.contains("($isoCode)")
            }.takeIf { it >= 0 }?.let { return it }
        }

        return -1
    }

    private fun countryIsoCode(normTarget: String): String? = when (normTarget) {
        "colombia" -> "co"
        "mexico" -> "mx"
        "espana" -> "es"
        "united states", "estados unidos", "usa", "eeuu" -> "us"
        "argentina" -> "ar"
        "chile" -> "cl"
        "peru" -> "pe"
        "venezuela" -> "ve"
        "ecuador" -> "ec"
        "guatemala" -> "gt"
        "costa rica" -> "cr"
        "el salvador" -> "sv"
        "honduras" -> "hn"
        "nicaragua" -> "ni"
        "panama" -> "pa"
        "bolivia" -> "bo"
        "paraguay" -> "py"
        "uruguay" -> "uy"
        "brasil", "brazil" -> "br"
        "canada" -> "ca"
        "reino unido", "united kingdom", "uk" -> "gb"
        "alemania", "germany" -> "de"
        "francia", "france" -> "fr"
        "italia", "italy" -> "it"
        else -> null
    }

    fun matchesYesNo(answer: String): Boolean? {
        val norm = FormHeuristics.normalize(answer)
        return when (norm) {
            "yes", "si", "true", "verdadero", "enabled", "on" -> true
            "no", "false", "falso", "disabled", "off" -> false
            else -> null
        }
    }

    fun textMatchesExpected(actual: String, expected: String, kind: FormFieldKind): Boolean {
        val actualTrim = actual.trim()
        val expectedTrim = expected.trim()
        if (actualTrim.isEmpty()) return false
        if (actualTrim.equals(expectedTrim, ignoreCase = true)) return true
        val actualNorm = FormHeuristics.normalize(actualTrim)
        val expectedNorm = FormHeuristics.normalize(expectedTrim)
        if (actualNorm == expectedNorm) return true
        if (kind == FormFieldKind.PHONE ||
            kind == FormFieldKind.NUMBER ||
            kind == FormFieldKind.SALARY ||
            kind == FormFieldKind.SLIDER
        ) {
            val actualDigits = actualTrim.filter(Char::isDigit)
            val expectedDigits = expectedTrim.filter(Char::isDigit)
            if (actualDigits.isNotEmpty() && actualDigits == expectedDigits) return true
        }
        if (kind == FormFieldKind.WEBSITE ||
            kind == FormFieldKind.URL ||
            kind == FormFieldKind.LINKEDIN
        ) {
            if (actualTrim.trimEnd('/').equals(expectedTrim.trimEnd('/'), ignoreCase = true)) {
                return true
            }
        }
        if (kind == FormFieldKind.DATE ||
            kind == FormFieldKind.TIME ||
            kind == FormFieldKind.DATETIME
        ) {
            val actualCompact = actualNorm.filter(Char::isLetterOrDigit)
            val expectedCompact = expectedNorm.filter(Char::isLetterOrDigit)
            if (actualCompact.isNotEmpty() && actualCompact == expectedCompact) return true
            val actualDate = dateCandidates(actualTrim)
            val expectedDate = dateCandidates(expectedTrim)
            if (actualDate.isNotEmpty() &&
                expectedDate.isNotEmpty() &&
                actualDate.any { it in expectedDate }
            ) {
                if (kind == FormFieldKind.DATE) return true
                val actualTime = timeMinutes(actualTrim)
                val expectedTime = timeMinutes(expectedTrim)
                if (actualTime == null || expectedTime == null || actualTime == expectedTime) {
                    return true
                }
            }
            if (kind == FormFieldKind.TIME) {
                val actualTime = timeMinutes(actualTrim)
                val expectedTime = timeMinutes(expectedTrim)
                if (actualTime != null && actualTime == expectedTime) return true
            }
        }
        return false
    }

    private fun dateCandidates(value: String): Set<Triple<Int, Int, Int>> {
        val match = DATE_PARTS_RE.find(value) ?: return emptySet()
        val first = match.groupValues[1].toIntOrNull() ?: return emptySet()
        val second = match.groupValues[2].toIntOrNull() ?: return emptySet()
        val third = match.groupValues[3].toIntOrNull() ?: return emptySet()
        val candidates = linkedSetOf<Triple<Int, Int, Int>>()
        if (third in 1900..2100) {
            if (second in 1..12 && first in 1..31) {
                candidates += Triple(third, second, first)
            }
            if (first in 1..12 && second in 1..31) {
                candidates += Triple(third, first, second)
            }
        } else if (first in 1900..2100 && second in 1..12 && third in 1..31) {
            candidates += Triple(first, second, third)
        }
        return candidates
    }

    private fun timeMinutes(value: String): Int? {
        val match = TIME_PARTS_RE.find(value) ?: return null
        val hours = match.groupValues[1].toIntOrNull() ?: return null
        val minutes = match.groupValues[2].toIntOrNull() ?: return null
        if (hours !in 0..23 || minutes !in 0..59) return null
        return hours * 60 + minutes
    }

    private val DATE_PARTS_RE = Regex("(\\d{1,4})[-/. ](\\d{1,2})[-/. ](\\d{1,4})")
    private val TIME_PARTS_RE = Regex("(\\d{1,2}):(\\d{2})")

    fun normalizeOption(value: String): String = FormHeuristics.normalize(value)
        .removePrefix("-")
        .removePrefix("•")
        .removePrefix("*")
        .trim()
        .trimEnd('.', ',', ';', ':')
        .trim()
}
