package com.rich.chester_app.capture

import android.view.accessibility.AccessibilityNodeInfo

internal object FormNodeActions {
    private const val MAX_CLICK_ANCESTOR_DEPTH = 3

    /**
     * Clicks the node or, when the node itself is not clickable (common in
     * WebView and label-wrapped controls), the nearest clickable ancestor.
     */
    fun click(node: AccessibilityNodeInfo): Boolean {
        if (performClick(node)) return true
        var current: AccessibilityNodeInfo? = runCatching { node.parent }.getOrNull()
        var depth = 0
        while (current != null && depth < MAX_CLICK_ANCESTOR_DEPTH) {
            val candidate: AccessibilityNodeInfo = current
            if (candidate.isClickable && performClick(candidate)) return true
            current = runCatching { candidate.parent }.getOrNull()
            depth += 1
        }
        return false
    }

    fun isEditableLike(node: AccessibilityNodeInfo, field: FormField): Boolean =
        node.isEditable || field.className.contains("EditText", ignoreCase = true)

    private fun performClick(node: AccessibilityNodeInfo): Boolean =
        runCatching { node.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
            .getOrDefault(false)
}
