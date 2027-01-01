package com.rich.chester_app.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * Scrolls accessibility containers to reveal off-screen fields and writes text
 * values with focus handling, retries, and format-aware verification.
 *
 * The navigator relies on refreshing the node references that were captured
 * during the form scan. Full tree rescans are only used as a slow-path fallback
 * when a node becomes stale after the UI re-renders.
 */
internal class FormNodeNavigator(
    private val service: AccessibilityService,
    private val initialPackage: String,
    private val delayRangeMs: suspend (Int, Int) -> Unit,
) {
    suspend fun ensureVisible(field: FormField): AccessibilityNodeInfo? {
        dismissSoftKeyboardIfShown()
        var node = refreshOrNull(field.node) ?: reacquireNode(field) ?: field.node
        if (node.isVisibleToUser) return node
        if (requestShowOnScreen(node)) {
            delayRangeMs(SHOW_DELAY_MIN_MS, SHOW_DELAY_MAX_MS)
            val shown = refreshOrNull(node)
            if (shown != null && shown.isVisibleToUser) return shown
            if (shown != null) node = shown
        }
        if (requestAccessibilityFocus(node)) {
            delayRangeMs(SHOW_DELAY_MIN_MS, SHOW_DELAY_MAX_MS)
            val focused = refreshOrNull(node)
            if (focused != null && focused.isVisibleToUser) return focused
            if (focused != null) node = focused
        }
        val scrollable = scrollableParent(node) ?: findScrollableInRoot(currentRoot())
        if (scrollable == null) {
            return refreshOrNull(node)?.takeIf { it.isVisibleToUser }
                ?: reacquireNode(field)?.takeIf { it.isVisibleToUser }
        }
        val directions = listOf(
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,
        )
        for (direction in directions) {
            var attempt = 0
            while (attempt < MAX_SCROLL_ATTEMPTS) {
                attempt += 1
                if (FormFillRuntime.isCancelled()) return null
                val container = refreshOrNull(scrollable) ?: scrollable
                val moved = runCatching { container.performAction(direction) }
                    .getOrDefault(false)
                if (!moved) break
                delayRangeMs(SCROLL_DELAY_MIN_MS, SCROLL_DELAY_MAX_MS)
                var refreshed = refreshOrNull(node)
                if (refreshed == null || !refreshed.isVisibleToUser) {
                    // WebView keeps stale clipped bounds on refreshed virtual
                    // nodes after scrolling, so reacquire the field each time.
                    refreshed = reacquireNode(field) ?: refreshed
                }
                if (refreshed != null) {
                    node = refreshed
                    if (refreshed.isVisibleToUser) {
                        // WebView scrolling is animated; give the page time to
                        // settle before callers tap the newly revealed control.
                        delay(SCROLL_SETTLE_MS.milliseconds)
                        return refreshOrNull(refreshed) ?: refreshed
                    }
                }
            }
        }
        return refreshOrNull(node)?.takeIf { it.isVisibleToUser }
            ?: reacquireNode(field)?.takeIf { it.isVisibleToUser }
    }

    fun freshField(field: FormField): FormField? {
        val options = if (field.options.isEmpty()) {
            emptyList()
        } else {
            val refreshedOptions = ArrayList<FormOption>(field.options.size)
            for (option in field.options) {
                val refreshed = refreshOrNull(option.node) ?: return findFreshField(field)
                refreshedOptions += option.copy(
                    node = refreshed,
                    isChecked = FormControlClassifier.isCheckedOrSelected(refreshed),
                )
            }
            refreshedOptions
        }
        val refreshedNode = refreshOrNull(field.node)
        if (refreshedNode == null && options.isEmpty()) {
            return findFreshField(field)
        }
        val node = refreshedNode ?: field.node
        val bounds = Rect().also { node.getBoundsInScreen(it) }
        return field.copy(
            node = node,
            options = options,
            isChecked = if (options.isEmpty()) {
                FormControlClassifier.isCheckedOrSelected(node)
            } else {
                options.any { it.isChecked }
            },
            currentValue = FormLabelExtractor.currentControlValue(node),
            bounds = if (bounds.isEmpty) field.bounds else bounds,
        )
    }

    fun freshNode(field: FormField): AccessibilityNodeInfo =
        refreshOrNull(field.node) ?: field.node

    /**
     * Toggles checkboxes, radios, and switches. WebView controls often expose
     * ACTION_CLICK as successful without changing their state, so non-checkable
     * toggles receive a real gesture tap at their center instead.
     */
    suspend fun toggleControl(node: AccessibilityNodeInfo): Boolean {
        delay(TOGGLE_SETTLE_MS.milliseconds)
        val fresh = refreshOrNull(node) ?: node
        if (fresh.isCheckable && FormNodeActions.click(fresh)) return true
        if (tap(fresh)) return true
        return FormNodeActions.click(fresh)
    }

    suspend fun tap(node: AccessibilityNodeInfo): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        val path = Path().apply {
            moveTo(bounds.exactCenterX(), bounds.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(
                GestureDescription.StrokeDescription(path, 0L, TAP_DURATION_MS),
            )
            .build()
        val dispatched = runCatching {
            service.dispatchGesture(gesture, null, null)
        }.getOrDefault(false)
        if (dispatched) delay(TAP_SETTLE_MS.milliseconds)
        return dispatched
    }

    suspend fun setTextWithRetries(
        initialNode: AccessibilityNodeInfo,
        field: FormField,
        value: String,
    ): Boolean {
        var node = refreshOrNull(initialNode) ?: initialNode
        try {
            repeat(MAX_TEXT_ATTEMPTS) {
                if (FormFillRuntime.isCancelled()) return false
                var active = refreshOrNull(node) ?: reacquireNode(field) ?: node
                if (!active.isFocused) {
                    active = focusForInput(active, field)
                }
                val editableLike = FormNodeActions.isEditableLike(active, field)
                if (!active.isFocused && editableLike) {
                    delay(RETRY_POLL_MS.milliseconds)
                    node = refreshOrNull(active) ?: reacquireNode(field) ?: active
                    return@repeat
                }
                val arguments = Bundle().apply {
                    putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        value,
                    )
                }
                val applied = active.performAction(
                    AccessibilityNodeInfo.ACTION_SET_TEXT,
                    arguments,
                )
                if (applied && verifyText(field, active, value)) return true
                delay(RETRY_POLL_MS.milliseconds)
                node = refreshOrNull(active) ?: reacquireNode(field) ?: active
            }
            return false
        } finally {
            dismissSoftKeyboardIfShown()
        }
    }

    suspend fun dismissSoftKeyboardIfShown() {
        val imeShown = runCatching {
            service.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        }.getOrDefault(false)
        if (!imeShown) return
        try {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        } catch (_: Exception) {
            // Ignore failures while dismissing the keyboard.
        }
        delay(KEYBOARD_DISMISS_MS.milliseconds)
    }

    private suspend fun focusForInput(
        node: AccessibilityNodeInfo,
        field: FormField,
    ): AccessibilityNodeInfo {
        var active = node
        try {
            active.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        } catch (_: Exception) {
            // Fall through to click/tap focus attempts.
        }
        delay(FOCUS_SETTLE_MS.milliseconds)
        active = refreshOrNull(active) ?: active
        if (active.isFocused) return active
        if (!FormNodeActions.isEditableLike(active, field)) return active
        // WebView, Compose, and custom inputs may only focus on click/tap.
        try {
            active.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (_: Exception) {
            // Fall through to the gesture tap.
        }
        delay(FOCUS_SETTLE_MS.milliseconds)
        active = refreshOrNull(active) ?: active
        if (active.isFocused) return active
        if (tap(active)) {
            delay(FOCUS_SETTLE_MS.milliseconds)
            active = refreshOrNull(active) ?: active
        }
        return active
    }

    private suspend fun verifyText(
        field: FormField,
        seedNode: AccessibilityNodeInfo,
        expected: String,
    ): Boolean {
        var node = seedNode
        repeat(VERIFY_ATTEMPTS) { attempt ->
            delay(
                if (attempt == 0) {
                    VERIFY_INITIAL_DELAY_MS.milliseconds
                } else {
                    VERIFY_POLL_MS.milliseconds
                },
            )
            val refreshed = refreshOrNull(node)
            node = refreshed ?: (reacquireNode(field) ?: node)
            val text = FormLabelExtractor.currentControlValue(node)
            if (FormOptionMatcher.textMatchesExpected(text, expected, field.kind)) {
                return true
            }
        }
        return false
    }

    private fun refreshOrNull(node: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        runCatching { if (node.refresh()) node else null }.getOrNull()

    private fun reacquireNode(field: FormField): AccessibilityNodeInfo? =
        findFreshField(field)?.node

    private fun currentRoot(): AccessibilityNodeInfo? =
        service.findRootForPackage(initialPackage) ?: service.rootInActiveWindow?.takeIf {
            it.packageName?.toString() == initialPackage
        }

    private fun findFreshField(field: FormField): FormField? {
        val root = currentRoot() ?: return null
        val scanned = FormTreeScanner.scan(root, initialPackage)
        val targetLabel = FormHeuristics.normalize(field.label)
        val targetHint = FormHeuristics.normalize(field.hint)
        return scanned.fields.firstOrNull { it.key == field.key }
            ?: scanned.fields.firstOrNull {
                field.viewId.isNotBlank() &&
                    it.viewId == field.viewId &&
                    it.kind == field.kind
            }
            ?: scanned.fields.firstOrNull {
                targetLabel.isNotEmpty() &&
                    FormHeuristics.normalize(it.label) == targetLabel &&
                    it.kind == field.kind
            }
            ?: scanned.fields.firstOrNull {
                targetHint.isNotEmpty() &&
                    FormHeuristics.normalize(it.hint) == targetHint &&
                    it.kind == field.kind
            }
            ?: scanned.fields.firstOrNull {
                it.bounds == field.bounds && it.kind == field.kind
            }
    }

    private fun requestShowOnScreen(node: AccessibilityNodeInfo): Boolean = runCatching {
        node.performAction(
            AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.id,
        )
    }.getOrDefault(false)

    private fun requestAccessibilityFocus(node: AccessibilityNodeInfo): Boolean = runCatching {
        node.isFocusable && node.performAction(
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,
        )
    }.getOrDefault(false)

    private fun scrollableParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current = node.parent
        var depth = 0
        while (current != null && depth < MAX_PARENT_DEPTH) {
            if (isScrollableNode(current)) return current
            current = current.parent
            depth += 1
        }
        return null
    }

    private fun findScrollableInRoot(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue += root
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_SCROLL_SCAN_NODES) {
            val node = queue.removeFirst()
            visited += 1
            if (isScrollableNode(node)) return node
            for (index in 0 until node.childCount) {
                val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
                queue += child
            }
        }
        return null
    }

    private fun isScrollableNode(node: AccessibilityNodeInfo): Boolean {
        if (node.isScrollable) return true
        val className = node.className?.toString().orEmpty()
        return SCROLLABLE_CLASS_TOKENS.any { className.contains(it, ignoreCase = true) }
    }

    companion object {
        private const val SCROLL_DELAY_MIN_MS = 140
        private const val SCROLL_DELAY_MAX_MS = 260
        private const val SCROLL_SETTLE_MS = 180L
        private const val TOGGLE_SETTLE_MS = 120L
        private const val SHOW_DELAY_MIN_MS = 60
        private const val SHOW_DELAY_MAX_MS = 120
        private const val RETRY_POLL_MS = 100L
        private const val FOCUS_SETTLE_MS = 70L
        private const val VERIFY_INITIAL_DELAY_MS = 90L
        private const val VERIFY_POLL_MS = 110L
        private const val MAX_TEXT_ATTEMPTS = 2
        private const val VERIFY_ATTEMPTS = 4
        private const val TAP_DURATION_MS = 60L
        private const val TAP_SETTLE_MS = 160L
        private const val KEYBOARD_DISMISS_MS = 140L
        private const val MAX_SCROLL_ATTEMPTS = 8
        private const val MAX_PARENT_DEPTH = 16
        private const val MAX_SCROLL_SCAN_NODES = 220
        private val SCROLLABLE_CLASS_TOKENS = listOf(
            "ScrollView",
            "NestedScrollView",
            "RecyclerView",
            "ListView",
            "GridView",
            "WebView",
            "ViewPager",
        )
    }
}
