package com.rich.chester_app.capture

import android.view.accessibility.AccessibilityNodeInfo

internal object FormFieldValueChecks {
    fun currentValue(
        field: FormField,
        node: AccessibilityNodeInfo? = null,
    ): String {
        if (node != null) {
            return FormLabelExtractor.currentControlValue(node).trim()
        }
        return field.currentValue.ifBlank {
            field.node.text?.toString()?.trim().orEmpty()
        }.trim()
    }

    /**
     * Returns true only for a real value already present in the control.
     * Placeholder text exposed through the accessibility text property is not
     * treated as a prefilled value.
     */
    fun hasExistingValue(field: FormField, currentText: String): Boolean {
        val current = currentText.trim()
        if (current.isEmpty()) return false
        if (FormControlClassifier.isPlaceholderValue(current)) return false
        val normalized = FormHeuristics.normalize(current)
        if (field.hint.isNotBlank() &&
            normalized == FormHeuristics.normalize(field.hint)
        ) {
            return false
        }
        if (field.label.isNotBlank() &&
            normalized == FormHeuristics.normalize(field.label)
        ) {
            return false
        }
        return true
    }
}
