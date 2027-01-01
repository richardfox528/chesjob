package com.rich.chester_app.capture

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * Keeps profile-only fields tied to the CV profile and rejects answers whose
 * shape does not fit the field kind (for example a paragraph in an email box).
 */
internal object FormAnswerGuard {
    private val EMAIL_RE = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val PHONE_ALLOWED_RE = Regex("^[+0-9().\\s-]+$")
    private val NAME_ALLOWED_RE = Regex("^[\\p{L} .'-]+$")
    private val URL_ALLOWED_RE = Regex("^https?://[^\\s]+$", RegexOption.IGNORE_CASE)
    private val DOMAIN_ALLOWED_RE = Regex(
        "^[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+(?:/[^\\s]*)?$",
    )
    private val SENTENCE_BREAK_RE = Regex("[\\r\\n]+")

    private val PROFILE_ONLY_KINDS = setOf(
        FormFieldKind.FIRST_NAME,
        FormFieldKind.LAST_NAME,
        FormFieldKind.FULL_NAME,
        FormFieldKind.EMAIL,
        FormFieldKind.PHONE,
        FormFieldKind.LINKEDIN,
        FormFieldKind.WEBSITE,
        FormFieldKind.URL,
        FormFieldKind.LOCATION,
        FormFieldKind.ADDRESS,
        FormFieldKind.CITY,
        FormFieldKind.COUNTRY,
    )

    fun isProfileOnly(kind: FormFieldKind): Boolean = kind in PROFILE_ONLY_KINDS

    fun sanitize(kind: FormFieldKind, rawValue: String): String? {
        val value = FormValueSanitizer.clean(rawValue)
        if (value.isEmpty()) return null
        return when (kind) {
            FormFieldKind.EMAIL -> value
                .trim()
                .takeIf { EMAIL_RE.matches(it) }
            FormFieldKind.PHONE -> sanitizePhone(value)
            FormFieldKind.LINKEDIN -> sanitizeLinkedIn(value)
            FormFieldKind.WEBSITE,
            FormFieldKind.URL,
            -> sanitizeUrl(value)
            FormFieldKind.FIRST_NAME,
            FormFieldKind.LAST_NAME,
            FormFieldKind.FULL_NAME,
            -> value.takeIf { candidate ->
                candidate.length <= 80 &&
                    !SENTENCE_BREAK_RE.containsMatchIn(candidate) &&
                    NAME_ALLOWED_RE.matches(candidate)
            }
            FormFieldKind.CITY -> sanitizeShortLocation(value, maxChars = 60, maxWords = 6)
            FormFieldKind.COUNTRY -> sanitizeShortLocation(value, maxChars = 60, maxWords = 6)
            FormFieldKind.LOCATION -> sanitizeShortLocation(value, maxChars = 100, maxWords = 8)
            FormFieldKind.ADDRESS -> sanitizeShortLocation(value, maxChars = 160, maxWords = 20)
            FormFieldKind.SHORT_TEXT -> value.takeIf { candidate ->
                candidate.length <= 160 &&
                    !SENTENCE_BREAK_RE.containsMatchIn(candidate) &&
                    candidate.split(Regex("\\s+")).size <= 25
            }
            FormFieldKind.NUMBER,
            FormFieldKind.SALARY,
            -> value.takeIf { candidate ->
                candidate.length <= 40 &&
                    !SENTENCE_BREAK_RE.containsMatchIn(candidate)
            }
            FormFieldKind.DATE -> sanitizeDate(value)
            FormFieldKind.TIME -> sanitizeTime(value)
            FormFieldKind.DATETIME -> sanitizeDateTime(value)
            else -> value
        }
    }

    private val IMMEDIATE_DATE_WORDS = setOf(
        "hoy", "today", "inmediata", "inmediato", "immediately", "immediate", "asap", "ahora",
    )
    private val DATE_PATTERNS = listOf(
        "yyyy-MM-dd",
        "yyyy/MM/dd",
        "dd/MM/yyyy",
        "d/M/yyyy",
        "dd-MM-yyyy",
        "d-M-yyyy",
        "dd.MM.yyyy",
        "d.M.yyyy",
    )
    private val TIME_PATTERNS = listOf(
        "HH:mm",
        "H:mm",
        "hh:mm a",
        "h:mm a",
    )
    private val ISO_DATE_TIME_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm",
        "yyyy-MM-dd HH:mm",
        "yyyy-MM-dd'T'HH:mm:ss",
    )

    private fun sanitizeDate(value: String): String? {
        val candidate = value.trim()
        if (candidate.length > 40 || SENTENCE_BREAK_RE.containsMatchIn(candidate)) return null
        val normalized = FormHeuristics.normalize(candidate)
        if (normalized in IMMEDIATE_DATE_WORDS) return LocalDate.now().toString()
        for (pattern in DATE_PATTERNS) {
            try {
                val date = LocalDate.parse(candidate, DateTimeFormatter.ofPattern(pattern, Locale.ROOT))
                return date.toString()
            } catch (_: DateTimeParseException) {
                // Try the next supported format.
            }
        }
        return null
    }

    private fun sanitizeTime(value: String): String? {
        val candidate = value.trim()
        if (candidate.length > 40 || SENTENCE_BREAK_RE.containsMatchIn(candidate)) return null
        for (pattern in TIME_PATTERNS) {
            try {
                val formatter = DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern(pattern)
                    .toFormatter(Locale.ROOT)
                val time = LocalTime.parse(candidate, formatter)
                return time.format(DateTimeFormatter.ofPattern("HH:mm"))
            } catch (_: DateTimeParseException) {
                // Try the next supported format.
            }
        }
        return null
    }

    private fun sanitizeDateTime(value: String): String? {
        val candidate = value.trim()
        if (candidate.length > 60 || SENTENCE_BREAK_RE.containsMatchIn(candidate)) return null
        for (pattern in ISO_DATE_TIME_PATTERNS) {
            try {
                val dateTime = LocalDateTime.parse(
                    candidate,
                    DateTimeFormatter.ofPattern(pattern, Locale.ROOT),
                )
                return dateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
            } catch (_: DateTimeParseException) {
                // Try the next supported format.
            }
        }
        val parts = candidate.split(Regex("\\s+"))
        if (parts.size >= 2) {
            val date = sanitizeDate(parts[0])
            val time = sanitizeTime(parts.drop(1).joinToString(" "))
            if (date != null && time != null) return "${date}T$time"
        }
        return null
    }

    private fun sanitizePhone(value: String): String? {
        val candidate = value.trim()
        if (candidate.length > 40 || !PHONE_ALLOWED_RE.matches(candidate)) return null
        val digits = candidate.count(Char::isDigit)
        return candidate.takeIf { digits in 7..15 }
    }

    private fun sanitizeLinkedIn(value: String): String? {
        val candidate = value.trim()
        if (candidate.length > 200 || candidate.any(Char::isWhitespace)) return null
        val lower = candidate.lowercase(Locale.ROOT)
        if (!lower.contains("linkedin.com/in/")) return null
        return if (lower.startsWith("http://") || lower.startsWith("https://")) {
            candidate
        } else {
            "https://$candidate"
        }
    }

    private fun sanitizeUrl(value: String): String? {
        val candidate = value.trim()
        if (candidate.length > 300 || candidate.any(Char::isWhitespace)) return null
        if (URL_ALLOWED_RE.matches(candidate)) return candidate
        if (!DOMAIN_ALLOWED_RE.matches(candidate)) return null
        return "https://$candidate"
    }

    private fun sanitizeShortLocation(
        value: String,
        maxChars: Int,
        maxWords: Int,
    ): String? {
        val candidate = value.trim()
        if (candidate.length > maxChars) return null
        if (SENTENCE_BREAK_RE.containsMatchIn(candidate)) return null
        if (candidate.contains('@') || candidate.contains("http", ignoreCase = true)) return null
        if (candidate.count(Char::isLetter) == 0) return null
        if (candidate.split(Regex("\\s+")).size > maxWords) return null
        if (candidate.any { it in "!?;" }) return null
        return candidate
    }
}
