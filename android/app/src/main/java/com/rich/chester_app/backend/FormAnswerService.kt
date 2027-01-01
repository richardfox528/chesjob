package com.rich.chester_app.backend

import java.util.Locale
import kotlin.String as String1

internal const val FORM_QUESTION_MAX_CHARS = 1000
internal const val FORM_OPTION_MAX_CHARS = 200
internal const val FORM_OPTIONS_MAX_COUNT = 40
internal const val FORM_ANSWER_MAX_CHARS = 2000
internal const val FORM_OPEN_ANSWER_MAX_WORDS = 120
internal const val MANUAL_ANSWER_SENTINEL = "PREFIERO_RESPONDER_MANUALMENTE"
internal const val NO_OPTION_SENTINEL = "NINGUNA_APLICA"

data class FormAnswerResult(
    val answer: String1,
    val manual: Boolean,
    val source: String1,
    val selectedOptions: List<String1> = emptyList(),
)

/**
 * Builds answers for online application form questions using the candidate's
 * CV text. Groq is always used when an API key is configured; otherwise local,
 * conservative rules are used and unknown fields are left for manual
 * completion.
 */
class FormAnswerService(
    private val settings: () -> BackendEnvironment,
    private val provider: () -> GroqProvider,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    @Volatile
    private var consecutiveGroqFailures = 0

    @Volatile
    private var groqCooldownUntilMs = 0L

    fun answer(
        question: String1,
        options: List<String1>,
        cvText: String1,
        jobTitle: String1,
        company: String1,
        numeric: Boolean,
        multiSelect: Boolean = false,
    ): FormAnswerResult {
        if (question.length > FORM_QUESTION_MAX_CHARS) {
            throw IllegalArgumentException(
                "Form question must be at most $FORM_QUESTION_MAX_CHARS characters.",
            )
        }
        if (options.size > FORM_OPTIONS_MAX_COUNT) {
            throw IllegalArgumentException(
                "Form question must have at most $FORM_OPTIONS_MAX_COUNT options.",
            )
        }
        options.forEach { option ->
            if (option.length > FORM_OPTION_MAX_CHARS) {
                throw IllegalArgumentException(
                    "Form option must be at most $FORM_OPTION_MAX_CHARS characters.",
                )
            }
        }
        if (cvText.length > FORM_CV_TEXT_MAX_CHARS) {
            throw IllegalArgumentException(
                "CV text must be at most $FORM_CV_TEXT_MAX_CHARS characters.",
            )
        }
        if ((jobTitle.length > 200) || (company.length > 200)) {
            throw IllegalArgumentException("Job title or company is too long.")
        }
        val cleanedQuestion = question.trim()
        val cleanedOptions = options.map { it.trim() }.filter(String1::isNotEmpty).distinct()
        val cleanedCv = cvText.trim()
        val aiConfigured = settings().groqApiKey.isNotBlank()
        if (aiConfigured && clockMs() >= groqCooldownUntilMs) {
            try {
                val raw = provider().answerFormQuestion(
                    question = cleanedQuestion,
                    options = cleanedOptions,
                    cvText = cleanedCv,
                    jobTitle = jobTitle.trim(),
                    company = company.trim(),
                    numeric = numeric,
                    multiSelect = multiSelect,
                )
                consecutiveGroqFailures = 0
                groqCooldownUntilMs = 0L
                val normalized = normalize(raw, cleanedOptions, numeric, multiSelect)
                if (!normalized.manual) return normalized
            } catch (exception: GroqProviderError) {
                recordGroqFailure(exception.message.orEmpty().contains("timed out", ignoreCase = true))
            } catch (_: IllegalArgumentException) {
                recordGroqFailure(timedOut = false)
            }
        }
        return localAnswer(cleanedQuestion, cleanedOptions, cleanedCv, numeric, multiSelect)
    }

    private fun recordGroqFailure(timedOut: Boolean) {
        consecutiveGroqFailures += 1
        if (timedOut || consecutiveGroqFailures >= GROQ_FAILURE_THRESHOLD) {
            groqCooldownUntilMs = clockMs() + GROQ_COOLDOWN_MS
        }
    }

    private fun normalize(
        raw: String1,
        options: List<String1>,
        numeric: Boolean,
        multiSelect: Boolean,
    ): FormAnswerResult {
        val cleaned = raw.trim()
            .removePrefix("```text")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
            .trim('"')
            .trim()
            .take(FORM_ANSWER_MAX_CHARS)
        if (cleaned.isEmpty()) return manual()
        val upper = cleaned.uppercase(Locale.ROOT)
        if (
            upper.contains(MANUAL_ANSWER_SENTINEL) ||
            upper.contains(NO_OPTION_SENTINEL)
        ) {
            return manual()
        }
        if (numeric) {
            val number = Regex("-?\\d+(?:[.,]\\d+)?").find(cleaned)?.value
                ?: return manual()
            return FormAnswerResult(number, manual = false, source = "ai")
        }
        if (options.isNotEmpty()) {
            if (multiSelect) {
                val matched = matchOptions(cleaned, options)
                if (matched.isEmpty()) return manual()
                return FormAnswerResult(
                    answer = matched.joinToString(", "),
                    manual = false,
                    source = "ai",
                    selectedOptions = matched,
                )
            }
            val matched = matchOption(cleaned, options) ?: return manual()
            return FormAnswerResult(
                answer = matched,
                manual = false,
                source = "ai",
                selectedOptions = listOf(matched),
            )
        }
        val limited = limitWords(cleaned)
        if (limited.isBlank()) return manual()
        return FormAnswerResult(limited, manual = false, source = "ai")
    }

    private fun localAnswer(
        question: String1,
        options: List<String1>,
        cvText: String1,
        numeric: Boolean,
        multiSelect: Boolean,
    ): FormAnswerResult {
        val cvNormalized = normalizeForMatch(cvText)
        if (numeric) {
            extractYears(question, cvText)?.let {
                return FormAnswerResult(it, manual = false, source = "local")
            }
            return manual()
        }
        if (options.isNotEmpty()) {
            val matched = options.filter { option ->
                val candidate = normalizeForMatch(option)
                candidate.length >= 3 &&
                    candidate !in AMBIGUOUS_OPTIONS &&
                    containsTerm(cvNormalized, candidate)
            }
            if (matched.isEmpty()) return manual()
            if (!multiSelect && matched.size > 1) return manual()
            val selections = if (multiSelect) matched else listOf(matched.first())
            return FormAnswerResult(
                answer = selections.joinToString(", "),
                manual = false,
                source = "local",
                selectedOptions = selections,
            )
        }
        return manual()
    }

    internal fun matchOptions(cleaned: String1, options: List<String1>): List<String1> {
        val normalizedCleaned = normalizeForMatch(cleaned)
        val matched = linkedSetOf<String1>()
        cleaned.split(Regex("[\\n;,]|\\s+y\\s+|\\s+and\\s+"))
            .map(String1::trim)
            .filter(String1::isNotEmpty)
            .forEach { token ->
                matchOption(token, options)?.let { matched += it }
            }
        options.forEach { option ->
            if (option in matched) return@forEach
            val candidate = normalizeForMatch(option).trimEnd('.', ',', ';', ':').trim()
            if (candidate.length >= 3 &&
                candidate !in AMBIGUOUS_OPTIONS &&
                containsTerm(normalizedCleaned, candidate)
            ) {
                matched += option
            }
        }
        return options.filter { it in matched }
    }

    internal fun matchOption(cleaned: String1, options: List<String1>): String1? {
        options.firstOrNull { it.equals(cleaned, ignoreCase = true) }?.let { return it }
        val normalizedAnswer = normalizeForMatch(cleaned)
            .removePrefix("-")
            .removePrefix("•")
            .trim()
            .trimEnd('.', ',', ';', ':')
            .trim()
        if (normalizedAnswer.isEmpty()) return null
        val normalizedPairs = options.map { option ->
            option to normalizeForMatch(option).trimEnd('.', ',', ';', ':').trim()
        }
        normalizedPairs.firstOrNull { it.second == normalizedAnswer }?.first?.let { return it }
        val yesNo = yesNoEquivalent(normalizedAnswer)
        if (yesNo != null) {
            normalizedPairs.firstOrNull { pair ->
                yesNoEquivalent(pair.second.trimEnd('.', ',', ';', ':')) == yesNo
            }?.first?.let { return it }
        }
        if (normalizedAnswer.length >= 3) {
            normalizedPairs.firstOrNull {
                it.second.isNotEmpty() && it.second.contains(normalizedAnswer)
            }?.first?.let { return it }
            // The model sometimes wraps the chosen option in a short sentence.
            // Match the longest option that appears as a whole term in the answer.
            val mentioned = normalizedPairs
                .filter { [_, option] ->
                    option.length >= 3 &&
                        option !in AMBIGUOUS_OPTIONS &&
                        containsTerm(normalizedAnswer, option)
                }
                .maxByOrNull { [_, option] -> option.length }
            if (mentioned != null) return mentioned.first
        }
        return null
    }

    private fun yesNoEquivalent(normalized: String1): Boolean? = when (normalized) {
        "yes", "si", "true", "verdadero", "affirmative", "afirmativo" -> true
        "no", "false", "falso", "negative", "negativo" -> false
        else -> null
    }

    private fun normalizeForMatch(value: String1): String1 {
        val decomposed = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
        return Regex("\\p{InCombiningDiacriticalMarks}+")
            .replace(decomposed, "")
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractYears(question: String1, cvText: String1): String1? {
        val questionLower = question.lowercase(Locale.ROOT)
        if (!questionLower.contains("year") &&
            !questionLower.contains("año") &&
            !questionLower.contains("experiencia") &&
            !questionLower.contains("experience")
        ) {
            return null
        }
        val match = Regex(
            "(\\d{1,2})\\+?\\s*(years?|años?|anos?)\\b",
            RegexOption.IGNORE_CASE,
        ).findAll(cvText).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull()
        return match?.toString()
    }

    private fun containsTerm(textLower: String1, termLower: String1): Boolean {
        val pattern = Regex(
            "(?<![a-z0-9])${Regex.escape(termLower)}(?![a-z0-9])",
        )
        return pattern.containsMatchIn(textLower)
    }

    private fun limitWords(text: String1): String1 {
        val words = text.split(Regex("\\s+")).filter(String1::isNotEmpty)
        if (words.size <= FORM_OPEN_ANSWER_MAX_WORDS) return text
        return words.take(FORM_OPEN_ANSWER_MAX_WORDS).joinToString(" ")
    }

    private fun manual() = FormAnswerResult(
        answer = "",
        manual = true,
        source = "manual",
    )

    private companion object {
        const val GROQ_FAILURE_THRESHOLD = 2
        const val GROQ_COOLDOWN_MS = 45_000L
        val AMBIGUOUS_OPTIONS = setOf(
            "yes",
            "no",
            "si",
            "sí",
            "true",
            "false",
            "none",
            "ninguno",
            "ninguna",
            "other",
            "otro",
            "otra",
        )
    }
}
