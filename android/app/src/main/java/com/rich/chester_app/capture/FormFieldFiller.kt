package com.rich.chester_app.capture

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.rich.chester_app.backend.FormAnswerResult
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

internal enum class FieldFillStatus {
    FILLED,
    PENDING,
    MANUAL,
    SKIPPED,
    CANCELLED,
}

internal data class FieldFillResult(
    val status: FieldFillStatus,
    val filled: Pair<String, String>? = null,
)

/**
 * Fills a single scanned form field with local CV data or AI answers and
 * returns the status plus the label/value pair to report in the summary.
 */
internal class FormFieldFiller(
    private val navigator: FormNodeNavigator,
    private val optionSelector: FormOptionSelector,
    private val resolver: FormAnswerResolver,
    private val initialPackage: String,
    private val cvText: String,
    private val random: Random = Random.Default,
) {
    suspend fun fill(field: FormField): FieldFillResult {
        if (!FormFieldPolicy.shouldProcess(field)) return skipped()
        if (field.kind == FormFieldKind.UNKNOWN) return manual()
        if (field.kind == FormFieldKind.PASSWORD || field.isPassword) return pending()
        if (field.isSensitive) return pending()
        return when (field.kind) {
            FormFieldKind.SELECT -> fillSelect(field)
            FormFieldKind.RADIO -> fillRadio(field)
            FormFieldKind.MULTI_SELECT -> fillMultiSelect(field)
            FormFieldKind.CHECKBOX -> fillSingleCheckbox(field)
            FormFieldKind.SWITCH -> fillSwitch(field)
            FormFieldKind.AUTOCOMPLETE -> fillAutocomplete(field)
            FormFieldKind.DATE,
            FormFieldKind.TIME,
            FormFieldKind.DATETIME,
            -> fillDate(field)
            FormFieldKind.SLIDER -> fillSlider(field)
            else -> if (field.controlKind == FormControlKind.SELECT) {
                fillSelect(field)
            } else {
                fillTextField(field)
            }
        }
    }

    private suspend fun fillTextField(field: FormField): FieldFillResult {
        if (FormFieldValueChecks.hasExistingValue(field, FormFieldValueChecks.currentValue(field))) {
            return skipped()
        }
        val node = navigator.ensureVisible(field) ?: return manual()
        if (FormFieldValueChecks.hasExistingValue(
                field,
                FormFieldValueChecks.currentValue(field, node),
            )
        ) {
            return skipped()
        }
        if (FormFillRuntime.isCancelled()) return cancelled()
        val answer = resolver.resolveTextAnswer(field) ?: return manual()
        if (FormFillRuntime.isCancelled()) return cancelled()
        if (!navigator.setTextWithRetries(node, field, answer)) return manual()
        return filled(field.label.ifBlank { field.kind.name }, answer)
    }

    private suspend fun fillDate(field: FormField): FieldFillResult = fillTextField(field)

    private suspend fun fillAutocomplete(field: FormField): FieldFillResult {
        if (FormFieldValueChecks.hasExistingValue(field, FormFieldValueChecks.currentValue(field))) {
            return skipped()
        }
        val node = navigator.ensureVisible(field) ?: return manual()
        if (FormFieldValueChecks.hasExistingValue(
                field,
                FormFieldValueChecks.currentValue(field, node),
            )
        ) {
            return skipped()
        }
        if (FormFillRuntime.isCancelled()) return cancelled()
        val answer = resolver.resolveTextAnswer(field) ?: return manual()
        if (FormFillRuntime.isCancelled()) return cancelled()
        if (!navigator.setTextWithRetries(node, field, answer)) return manual()
        val activeNode = navigator.freshNode(field)
        val suggestions = optionSelector.scanAutocompleteSuggestions(initialPackage, activeNode)
        if (suggestions.isNotEmpty()) {
            optionSelector.selectPopupOption(suggestions, answer)
        }
        return filled(field.label.ifBlank { field.kind.name }, answer)
    }

    private suspend fun fillSelect(field: FormField): FieldFillResult {
        if (FormFieldValueChecks.hasExistingValue(field, FormFieldValueChecks.currentValue(field))) {
            return skipped()
        }
        val node = navigator.ensureVisible(field) ?: return manual()
        val current = FormFieldValueChecks.currentValue(field, node)
        if (FormFieldValueChecks.hasExistingValue(field, current)) return skipped()
        if (FormFillRuntime.isCancelled()) return cancelled()

        val options = optionSelector.openAndCollectOptions(
            trigger = node,
            initialPackage = initialPackage,
            previousOptionLabels = setOf(FormOptionMatcher.normalizeOption(current)),
        )
        if (options.isEmpty()) return manual()
        if (FormFillRuntime.isCancelled()) {
            optionSelector.dismissPopup()
            return cancelled()
        }

        val optionLabels = options.map { it.label }
        val localCandidate = resolver.localSelectAnswer(field)
        val chosen = if (localCandidate != null &&
            FormOptionMatcher.findBestOptionIndex(localCandidate, optionLabels) >= 0
        ) {
            localCandidate
        } else {
            val result = resolver.answerQuestion(
                question = field.label.ifBlank { field.hint }.ifBlank { field.viewId },
                options = optionLabels,
                numeric = false,
            )
            if (result.manual || result.answer.isBlank()) null else result.answer
        }
        if (chosen.isNullOrBlank()) {
            optionSelector.dismissPopup()
            return manual()
        }
        val selected = optionSelector.selectPopupOption(options, chosen)
        if (!selected) {
            optionSelector.dismissPopup()
            return manual()
        }
        val matchedLabel = FormOptionMatcher.findBestOptionIndex(chosen, optionLabels)
            .takeIf { it >= 0 }
            ?.let { optionLabels[it] }
            ?: chosen
        return filled(field.label.ifBlank { field.kind.name }, matchedLabel)
    }

    private suspend fun fillRadio(field: FormField): FieldFillResult {
        navigator.ensureVisible(field)
        if (FormFillRuntime.isCancelled()) return cancelled()
        val freshField = navigator.freshField(field)
        val options = freshField?.options?.takeIf { it.isNotEmpty() }
            ?: field.options.ifEmpty {
                val group = (freshField?.node ?: field.node).parent
                    ?: return manual()
                FormLabelExtractor.collectGroupOptions(group, FormControlKind.RADIO)
            }
        if (options.isEmpty()) return manual()
        if (options.any { it.isChecked }) return skipped()

        val question = field.label.ifBlank { field.hint }.ifBlank { field.viewId }
        val result = resolver.answerQuestion(
            question = question,
            options = options.map { it.label },
            numeric = false,
        )
        if (result.manual || result.answer.isBlank()) return manual()
        val index = selectSingleIndex(result, options.map { it.label })
        if (index < 0) return manual()
        if (FormFillRuntime.isCancelled()) return cancelled()
        pause()
        if (!navigator.toggleControl(options[index].node)) return manual()
        return filled(question.ifBlank { field.kind.name }, options[index].label)
    }

    private suspend fun fillMultiSelect(field: FormField): FieldFillResult {
        navigator.ensureVisible(field)
        if (FormFillRuntime.isCancelled()) return cancelled()
        val freshField = navigator.freshField(field)
        val options = freshField?.options?.takeIf { it.isNotEmpty() } ?: field.options
        if (options.isEmpty()) return manual()

        val labels = options.map { it.label }
        val result = resolver.answerQuestion(
            question = field.label.ifBlank { field.hint }.ifBlank { field.viewId },
            options = labels,
            numeric = false,
            multiSelect = true,
        )
        var selection = resolveMultiSelection(result, labels)
        if (selection.isEmpty()) selection = localMultiSelection(options)

        if (selection.isEmpty()) {
            return if (options.any { it.isChecked }) skipped() else manual()
        }

        val selectedLabels = mutableListOf<String>()
        for ((label, node, isChecked) in options) {
            if (FormFillRuntime.isCancelled()) return cancelled()
            if (label !in selection) continue
            if (FormControlClassifier.isSensitiveLabel(label)) continue
            if (isChecked) {
                selectedLabels += label
                continue
            }
            pause()
            if (navigator.toggleControl(node)) {
                selectedLabels += label
            }
        }
        if (selectedLabels.isEmpty()) {
            return if (options.any { it.isChecked }) skipped() else manual()
        }
        return filled(
            field.label.ifBlank { field.kind.name },
            selectedLabels.joinToString(", "),
        )
    }

    private suspend fun fillSingleCheckbox(field: FormField): FieldFillResult {
        // Legal/consent/privacy checkboxes are already filtered by field.isSensitive.
        if (field.isChecked) return skipped()
        val label = field.label.ifBlank { field.hint }.ifBlank { field.viewId }
        if (label.isBlank()) return pending()
        val node = navigator.ensureVisible(field) ?: return manual()
        if (FormFillRuntime.isCancelled()) return cancelled()
        val result = resolver.answerQuestion(
            question = label,
            options = listOf("Yes", "No"),
            numeric = false,
        )
        if (result.manual || result.answer.isBlank()) return pending()
        val desired = FormOptionMatcher.matchesYesNo(result.answer) ?: return pending()
        if (!desired) return skipped()
        pause()
        if (!navigator.toggleControl(node)) return manual()
        return filled(label, "Yes")
    }

    private suspend fun fillSlider(field: FormField): FieldFillResult {
        val label = field.label.ifBlank { field.hint }.ifBlank { field.viewId }
        if (label.isBlank()) return manual()
        val node = navigator.ensureVisible(field) ?: return manual()
        if (FormFillRuntime.isCancelled()) return cancelled()
        val result = resolver.answerQuestion(
            question = label,
            options = emptyList(),
            numeric = true,
        )
        if (result.manual || result.answer.isBlank()) return manual()
        val rawNumber = NUMBER_RE.find(result.answer)?.value
            ?.replace(',', '.')
            ?.toDoubleOrNull() ?: return manual()
        val range = node.rangeInfo
        val minimum = range?.min?.toDouble() ?: 0.0
        val maximum = range?.max?.toDouble() ?: 100.0
        val value = if (maximum > minimum) {
            rawNumber.coerceIn(minimum, maximum)
        } else {
            rawNumber
        }
        val arguments = Bundle().apply {
            putFloat(
                AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,
                value.toFloat(),
            )
        }
        val applied = node.performAction(
            AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
            arguments,
        )
        if (!applied) return manual()
        return filled(label, formatRangeValue(value))
    }

    private suspend fun fillSwitch(field: FormField): FieldFillResult {
        val label = field.label.ifBlank { field.hint }.ifBlank { field.viewId }
        if (label.isBlank()) return pending()
        val result = resolver.answerQuestion(
            question = label,
            options = listOf("Yes", "No"),
            numeric = false,
        )
        if (result.manual || result.answer.isBlank()) return pending()
        val desired = FormOptionMatcher.matchesYesNo(result.answer) ?: return pending()
        if (desired == field.isChecked) return skipped()
        val node = navigator.ensureVisible(field) ?: return manual()
        if (FormFillRuntime.isCancelled()) return cancelled()
        pause()
        if (!navigator.toggleControl(node)) return manual()
        return filled(label, if (desired) "Yes" else "No")
    }

    private fun selectSingleIndex(result: FormAnswerResult, labels: List<String>): Int {
        val preferred = result.selectedOptions.firstOrNull()
        if (preferred != null) {
            FormOptionMatcher.findBestOptionIndex(preferred, labels)
                .takeIf { it >= 0 }
                ?.let { return it }
        }
        return FormOptionMatcher.findBestOptionIndex(result.answer, labels)
    }

    private fun resolveMultiSelection(
        result: FormAnswerResult,
        labels: List<String>,
    ): List<String> {
        if (result.manual || result.answer.isBlank()) return emptyList()
        val candidates = result.selectedOptions.ifEmpty {
            result.answer.split('\n', ',', ';')
        }
        val selected = linkedSetOf<String>()
        candidates.map(String::trim).filter(String::isNotEmpty).forEach { candidate ->
            val index = FormOptionMatcher.findBestOptionIndex(candidate, labels)
            if (index >= 0) selected += labels[index]
        }
        if (selected.isEmpty()) {
            val index = FormOptionMatcher.findBestOptionIndex(result.answer, labels)
            if (index >= 0) selected += labels[index]
        }
        return selected.toList()
    }

    private fun localMultiSelection(options: List<FormOption>): List<String> {
        val cvNormalized = FormHeuristics.normalize(cvText)
        return options.filter { option ->
            val candidate = FormHeuristics.normalize(option.label)
            candidate.length >= 3 &&
                candidate !in AMBIGUOUS_MULTI_OPTIONS &&
                !FormControlClassifier.isSensitiveLabel(option.label) &&
                resolver.containsWord(cvNormalized, candidate)
        }.map { it.label }
    }

    private fun formatRangeValue(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    private suspend fun pause() {
        delay(random.nextLong(CLICK_PAUSE_MIN_MS.toLong(), (CLICK_PAUSE_MAX_MS + 1).toLong()).milliseconds)
    }

    private fun filled(label: String, value: String): FieldFillResult =
        FieldFillResult(FieldFillStatus.FILLED, label to value)

    private fun manual(): FieldFillResult = FieldFillResult(FieldFillStatus.MANUAL)

    private fun pending(): FieldFillResult = FieldFillResult(FieldFillStatus.PENDING)

    private fun skipped(): FieldFillResult = FieldFillResult(FieldFillStatus.SKIPPED)

    private fun cancelled(): FieldFillResult = FieldFillResult(FieldFillStatus.CANCELLED)

    private companion object {
        private val NUMBER_RE = Regex("-?\\d+(?:[.,]\\d+)?")
        private const val CLICK_PAUSE_MIN_MS = 40
        private const val CLICK_PAUSE_MAX_MS = 110
        private val AMBIGUOUS_MULTI_OPTIONS = setOf(
            "yes", "no", "si", "true", "false", "none", "other", "otro", "otra",
        )
    }
}
