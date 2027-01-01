package com.rich.chester_app.capture

import com.rich.chester_app.backend.FormAnswerResult
import com.rich.chester_app.data.JobApiClient
import kotlinx.coroutines.CancellationException

internal class FormAnswerResolver(
    private val profile: FormCvProfile,
    private val cvText: String,
    private val jobTitle: String,
    private val company: String,
    private val apiClient: JobApiClient,
) {
    private val answerCache = HashMap<AnswerCacheKey, FormAnswerResult>()

    fun localSelectAnswer(field: FormField): String? {
        val text = FormHeuristics.normalize("${field.label} ${field.hint} ${field.viewId}")
        val answer = when {
            text.contains("country") || text.contains("pais") -> profile.country()
            text.contains("city") || text.contains("ciudad") -> profile.city()
            text.contains("location") || text.contains("ubicacion") -> profile.location
            text.contains("address") || text.contains("direccion") ||
                text.contains("domicilio") -> profile.address
            else -> ""
        }
        return FormAnswerGuard.sanitize(field.kind, answer)
    }

    suspend fun resolveTextAnswer(field: FormField): String? {
        val local = profile.localAnswer(field.kind)
        if (!local.isNullOrBlank()) {
            return FormAnswerGuard.sanitize(field.kind, local)
        }
        if (FormAnswerGuard.isProfileOnly(field.kind)) return null
        val numeric = field.kind == FormFieldKind.NUMBER || field.kind == FormFieldKind.SALARY
        val question = field.label.ifBlank { field.hint }.ifBlank { field.viewId }
        if (question.isBlank() && field.kind == FormFieldKind.SHORT_TEXT) return null
        val result = answerQuestion(question = question, options = emptyList(), numeric = numeric)
        if (result.manual || result.answer.isBlank()) return null
        return FormAnswerGuard.sanitize(field.kind, result.answer)
    }

    suspend fun answerQuestion(
        question: String,
        options: List<String>,
        numeric: Boolean,
        multiSelect: Boolean = false,
    ): FormAnswerResult {
        if (question.isBlank()) return FormAnswerResult("", manual = true, source = "manual")
        val cacheKey = AnswerCacheKey(
            question = question.trim(),
            options = options,
            numeric = numeric,
            multiSelect = multiSelect,
        )
        synchronized(answerCache) { answerCache[cacheKey] }?.let { return it }
        val result = try {
            apiClient.answerFormQuestion(
                question = question.take(1000),
                options = options.take(40),
                cvText = cvText.take(6000),
                jobTitle = jobTitle.take(200),
                company = company.take(200),
                numeric = numeric,
                multiSelect = multiSelect,
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            FormAnswerResult("", manual = true, source = "manual")
        }
        if (!result.manual && result.answer.isNotBlank()) {
            synchronized(answerCache) {
                if (answerCache.size >= MAX_CACHED_ANSWERS) answerCache.clear()
                answerCache[cacheKey] = result
            }
        }
        return result
    }

    fun containsWord(textNormalized: String, termNormalized: String): Boolean {
        if (textNormalized.isEmpty() || termNormalized.isEmpty()) return false
        var index = textNormalized.indexOf(termNormalized)
        while (index >= 0) {
            val startOk = index == 0 || !textNormalized[index - 1].isLetterOrDigit()
            val end = index + termNormalized.length
            val endOk = end >= textNormalized.length || !textNormalized[end].isLetterOrDigit()
            if (startOk && endOk) return true
            index = textNormalized.indexOf(termNormalized, index + 1)
        }
        return false
    }

    private data class AnswerCacheKey(
        val question: String,
        val options: List<String>,
        val numeric: Boolean,
        val multiSelect: Boolean,
    )

    private companion object {
        private const val MAX_CACHED_ANSWERS = 64
    }
}
