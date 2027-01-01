package com.rich.chester_app.capture

import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * Finds option-group containers and WebView dropdown controls from the
 * accessibility tree without merging unrelated fields in a shared form.
 */
internal object FormControlGrouping {
    private const val MAX_GROUP_DEPTH = 4
    private const val MAX_GROUP_SCAN_NODES = 120

    fun findRadioGroupParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current = node.parent
        var depth = 0
        var fallback: AccessibilityNodeInfo? = null
        while (current != null && depth < MAX_GROUP_DEPTH) {
            if (FormControlClassifier.isRadioGroupContainer(current)) return current
            val options = FormLabelExtractor.collectGroupOptions(current, FormControlKind.RADIO)
            if (options.size >= 2 && containerOnlyHasControlKind(current, FormControlKind.RADIO)) {
                if (isSemanticGroupContainer(current)) return current
                if (isImplicitGroupContainer(current, options)) {
                    // A nearer radio-only wrapper is more likely a separate group
                    // than a heading-scoped outer container shared by many groups.
                    if (fallback == null) fallback = current
                } else if (fallback == null) {
                    fallback = current
                }
            }
            current = current.parent
            depth += 1
        }
        return fallback
    }

    fun findCheckboxGroupParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current = node.parent
        var depth = 0
        while (current != null && depth < MAX_GROUP_DEPTH) {
            val options = FormLabelExtractor.collectGroupOptions(current, FormControlKind.CHECKBOX)
            if (options.size in 2..15 &&
                containerOnlyHasControlKind(current, FormControlKind.CHECKBOX) &&
                (isSemanticGroupContainer(current) || isImplicitGroupContainer(current, options))
            ) {
                return current
            }
            current = current.parent
            depth += 1
        }
        return null
    }

    private fun containerOnlyHasControlKind(
        container: AccessibilityNodeInfo,
        allowedKind: FormControlKind,
    ): Boolean {
        var visited = 0
        fun walk(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (depth > 6 || visited >= MAX_GROUP_SCAN_NODES) return true
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                visited += 1
                if (visited >= MAX_GROUP_SCAN_NODES) return true
                val kind = FormLabelExtractor.controlKindOf(child)
                if (kind != FormControlKind.NONE &&
                    kind != allowedKind &&
                    kind != FormControlKind.HIDDEN
                ) {
                    return false
                }
                if (!walk(child, depth + 1)) return false
            }
            return true
        }
        return walk(container, 0)
    }

    private fun isSemanticGroupContainer(container: AccessibilityNodeInfo): Boolean {
        val role = FormHeuristics.normalize(FormControlClassifier.roleDescription(container))
        val className = container.className?.toString().orEmpty().lowercase(Locale.ROOT)
        return className.contains("fieldset") ||
            className.contains("radiogroup") ||
            role.contains("group") ||
            role.contains("grouping")
    }

    private fun isImplicitGroupContainer(
        container: AccessibilityNodeInfo,
        options: List<FormOption>,
    ): Boolean {
        if (!FormLabelExtractor.hasHeadingBeforeOptions(container)) return false
        val question = FormLabelExtractor.extractGroupQuestion(container, options.first().label)
        return FormHeuristics.normalize(question) != FormHeuristics.normalize(options.first().label)
    }
}
