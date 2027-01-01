package com.rich.chester_app.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * Handles reading popup option lists across active and interactive windows and
 * selecting matching options for dropdowns, comboboxes, and autocomplete fields.
 */
internal class FormOptionSelector(
    private val service: AccessibilityService,
    private val waitBetweenMs: suspend () -> Unit,
) {
    private data class PopupOption(
        val label: String,
        val node: AccessibilityNodeInfo,
    )

    private data class RootCandidate(
        val root: AccessibilityNodeInfo,
        val fromOtherWindow: Boolean,
    )

    suspend fun openAndCollectOptions(
        trigger: AccessibilityNodeInfo,
        initialPackage: String,
        previousOptionLabels: Set<String> = emptySet(),
    ): List<FormOption> {
        if (FormFillRuntime.isCancelled()) return emptyList()
        val clicked = FormNodeActions.click(trigger)
        var options = pollPopupOptions(
            initialPackage = initialPackage,
            trigger = trigger,
            previousLabels = previousOptionLabels,
            attempts = POPUP_POLL_ATTEMPTS,
        )
        if (options.isEmpty() && !FormFillRuntime.isCancelled()) {
            // WebView selects often report ACTION_CLICK as successful without
            // opening their native option list, so fall back to a real tap.
            if (tapNode(trigger)) {
                delay(POPUP_TAP_SETTLE_MS.milliseconds)
                options = pollPopupOptions(
                    initialPackage = initialPackage,
                    trigger = refresh(trigger) ?: trigger,
                    previousLabels = previousOptionLabels,
                    attempts = POPUP_TAP_POLL_ATTEMPTS,
                )
            }
        }
        if (options.isEmpty() && clicked && !FormFillRuntime.isCancelled()) {
            // Native controls sometimes only focus on the first click.
            FormNodeActions.click(refresh(trigger) ?: trigger)
            options = pollPopupOptions(
                initialPackage = initialPackage,
                trigger = trigger,
                previousLabels = previousOptionLabels,
                attempts = POPUP_RETRY_POLLS,
            )
        }
        return options.map { FormOption(label = it.label, node = it.node) }
    }

    private suspend fun pollPopupOptions(
        initialPackage: String,
        trigger: AccessibilityNodeInfo,
        previousLabels: Set<String>,
        attempts: Int,
    ): List<PopupOption> {
        repeat(attempts) {
            if (FormFillRuntime.isCancelled()) return emptyList()
            delay(POPUP_POLL_DELAY_MS.milliseconds)
            val options = scanPopupOptions(
                initialPackage = initialPackage,
                trigger = trigger,
                previousLabels = previousLabels,
            )
            if (options.isNotEmpty()) return options
        }
        return emptyList()
    }

    private fun refresh(node: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        runCatching { if (node.refresh()) node else null }.getOrNull()

    private fun tapNode(node: AccessibilityNodeInfo): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        val path = Path().apply {
            moveTo(bounds.exactCenterX(), bounds.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, POPUP_TAP_DURATION_MS))
            .build()
        return runCatching { service.dispatchGesture(gesture, null, null) }
            .getOrDefault(false)
    }

    suspend fun selectPopupOption(
        options: List<FormOption>,
        answer: String,
    ): Boolean {
        val index = FormOptionMatcher.findBestOptionIndex(answer, options.map { it.label })
        if (index < 0) return false
        waitBetweenMs()
        return !FormFillRuntime.isCancelled() && FormNodeActions.click(options[index].node)
    }

    suspend fun dismissPopup() {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        delay(DISMISS_DELAY_MS.milliseconds)
    }

    suspend fun scanAutocompleteSuggestions(
        initialPackage: String,
        inputNode: AccessibilityNodeInfo,
    ): List<FormOption> {
        delay(AUTOCOMPLETE_DELAY_MS.milliseconds)
        return scanPopupOptions(initialPackage, inputNode, emptySet())
            .map { FormOption(label = it.label, node = it.node) }
    }

    private fun scanPopupOptions(
        initialPackage: String,
        trigger: AccessibilityNodeInfo,
        previousLabels: Set<String>,
    ): List<PopupOption> {
        val triggerWindowId = runCatching { trigger.windowId }.getOrDefault(-1)
        val roots = collectRoots(initialPackage, triggerWindowId)
        if (roots.isEmpty()) return emptyList()
        val otherRoots = roots.filter { it.fromOtherWindow }
        val sameRoots = roots.filter { !it.fromOtherWindow }
        var candidates = collectFromRoots(otherRoots, trigger, allowGeneric = false)
        if (candidates.isEmpty()) {
            candidates = collectFromRoots(sameRoots, trigger, allowGeneric = false)
        }
        if (candidates.isEmpty()) {
            candidates = collectFromRoots(otherRoots, trigger, allowGeneric = true)
        }
        if (candidates.isEmpty()) {
            candidates = collectFromRoots(sameRoots, trigger, allowGeneric = true)
        }
        val filtered = if (previousLabels.isEmpty()) {
            candidates
        } else {
            candidates.filter { FormOptionMatcher.normalizeOption(it.label) !in previousLabels }
                .ifEmpty { candidates }
        }
        return filtered.take(MAX_POPUP_OPTIONS)
    }

    private fun collectRoots(
        initialPackage: String,
        triggerWindowId: Int,
    ): List<RootCandidate> {
        val roots = mutableListOf<RootCandidate>()
        try {
            service.windows
                .asReversed()
                .forEach { window ->
                    val root = window.root ?: return@forEach
                    val pkg = root.packageName?.toString().orEmpty()
                    if (pkg.isNotEmpty() && pkg != initialPackage) return@forEach
                    val windowId = runCatching { window.id }.getOrDefault(-1)
                    val fromOther = triggerWindowId != -1 && windowId != -1 &&
                        windowId != triggerWindowId
                    roots += RootCandidate(root, fromOther)
                }
        } catch (_: Exception) {
            // Fall back to active window only.
        }
        service.rootInActiveWindow?.let { active ->
            val activePackage = active.packageName?.toString().orEmpty()
            val allowed = activePackage.isEmpty() || activePackage == initialPackage
            if (allowed && roots.none { it.root == active }) {
                val activeWindowId = runCatching { active.windowId }.getOrDefault(-1)
                val fromOther = triggerWindowId != -1 && activeWindowId != -1 &&
                    activeWindowId != triggerWindowId
                roots += RootCandidate(active, fromOther)
            }
        }
        return roots.sortedBy { if (it.fromOtherWindow) 0 else 1 }
    }

    private fun collectFromRoots(
        roots: List<RootCandidate>,
        trigger: AccessibilityNodeInfo,
        allowGeneric: Boolean,
    ): List<PopupOption> {
        val candidates = mutableListOf<PopupOption>()
        val seen = mutableSetOf<String>()
        for ((root, fromOtherWindow) in roots) {
            collectPopupNodes(
                node = root,
                trigger = trigger,
                out = candidates,
                seen = seen,
                depth = 0,
                inOptionContainer = false,
                allowGeneric = allowGeneric,
                allowWindowGeneric = fromOtherWindow,
            )
            if (candidates.size >= MAX_POPUP_OPTIONS) break
        }
        return candidates
    }

    private fun collectPopupNodes(
        node: AccessibilityNodeInfo,
        trigger: AccessibilityNodeInfo,
        out: MutableList<PopupOption>,
        seen: MutableSet<String>,
        depth: Int,
        inOptionContainer: Boolean,
        allowGeneric: Boolean,
        allowWindowGeneric: Boolean,
    ) {
        if (depth > MAX_POPUP_DEPTH || out.size >= MAX_POPUP_OPTIONS) return
        if (node == trigger) return
        val className = node.className?.toString().orEmpty()
        val role = FormHeuristics.normalize(FormControlClassifier.roleDescription(node))
        val isContainer = inOptionContainer ||
            FormControlClassifier.isListOptionContainer(node) ||
            isPopupContainer(className, role)

        val clickableContainerOption = isContainer &&
            node.isVisibleToUser &&
            node.isClickable &&
            !node.isEditable &&
            !className.contains("Button", ignoreCase = true)
        val genericOption = allowGeneric &&
            node.isVisibleToUser &&
            (node.isClickable || node.isCheckable) &&
            !node.isEditable &&
            !className.contains("EditText", ignoreCase = true) &&
            !className.contains("Button", ignoreCase = true) &&
            !className.contains("CheckBox", ignoreCase = true) &&
            !className.contains("RadioButton", ignoreCase = true) &&
            !className.contains("Switch", ignoreCase = true) &&
            (allowWindowGeneric || inOptionContainer)
        val rawControlOption =
            (className.contains("RadioButton", ignoreCase = true) ||
                className.contains("CheckedTextView", ignoreCase = true)) &&
                (allowWindowGeneric || inOptionContainer)
        val optionCandidate = FormControlClassifier.isOptionRole(node) ||
            rawControlOption ||
            clickableContainerOption ||
            genericOption

        if (optionCandidate && node.isVisibleToUser) {
            val label = optionLabel(node)
            val normalized = FormOptionMatcher.normalizeOption(label)
            if (label.isNotBlank() &&
                label.length <= MAX_OPTION_LABEL_CHARS &&
                !FormControlClassifier.isPlaceholderValue(label) &&
                !isPopupActionLabel(label) &&
                seen.add(normalized)
            ) {
                val clickTarget = when {
                    node.isClickable -> node
                    else -> node.parent?.takeIf { it.isClickable } ?: node
                }
                out += PopupOption(label = label, node = clickTarget)
                return
            }
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectPopupNodes(
                child,
                trigger,
                out,
                seen,
                depth + 1,
                isContainer,
                allowGeneric,
                allowWindowGeneric,
            )
            if (out.size >= MAX_POPUP_OPTIONS) return
        }
    }

    private fun optionLabel(node: AccessibilityNodeInfo): String {
        val direct = FormLabelExtractor.optionText(node)
            .ifBlank { node.text?.toString()?.trim().orEmpty() }
            .ifBlank { node.contentDescription?.toString()?.trim().orEmpty() }
        if (direct.isNotBlank()) return direct
        return firstChildLabel(node, depth = 0)
    }

    private fun firstChildLabel(node: AccessibilityNodeInfo, depth: Int): String {
        if (depth > MAX_LABEL_CHILD_DEPTH) return ""
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val text = child.text?.toString()?.trim().orEmpty()
                .ifBlank { child.contentDescription?.toString()?.trim().orEmpty() }
            if (text.isNotBlank() && text.any(Char::isLetterOrDigit)) return text
            val nested = firstChildLabel(child, depth + 1)
            if (nested.isNotBlank()) return nested
        }
        return ""
    }

    private fun isPopupContainer(className: String, role: String): Boolean {
        return className.contains("AlertDialog", ignoreCase = true) ||
                className.contains("SelectDialog", ignoreCase = true) ||
                className.contains("Popup", ignoreCase = true) ||
                className.contains("Dropdown", ignoreCase = true) ||
                className.contains("DropDown", ignoreCase = true) ||
                className.contains("Menu", ignoreCase = true) ||
                className.contains("Dialog", ignoreCase = true) || role.contains("menu") ||
                role.contains("dialog") ||
                role.contains("alert") ||
                role.contains("popup") ||
                role.contains("list box") ||
                role.contains("listbox")
    }

    private fun isPopupActionLabel(label: String): Boolean {
        val normalized = FormOptionMatcher.normalizeOption(label)
        if (normalized.isEmpty()) return true
        if (FormHeuristics.isNextLabel(label) ||
            FormHeuristics.isSubmitLabel(label) ||
            FormHeuristics.isResetLabel(label) ||
            FormHeuristics.isLoginLabel(label) ||
            FormHeuristics.isFileLabel(label)
        ) {
            return true
        }
        return normalized in POPUP_ACTION_LABELS ||
            POPUP_ACTION_PREFIXES.any { normalized == it || normalized.startsWith("$it ") }
    }

    companion object {
        private const val POPUP_POLL_DELAY_MS = 140L
        private const val POPUP_POLL_ATTEMPTS = 3
        private const val POPUP_TAP_SETTLE_MS = 180L
        private const val POPUP_TAP_POLL_ATTEMPTS = 4
        private const val POPUP_RETRY_POLLS = 2
        private const val POPUP_TAP_DURATION_MS = 60L
        private const val AUTOCOMPLETE_DELAY_MS = 220L
        private const val DISMISS_DELAY_MS = 120L
        private const val MAX_POPUP_DEPTH = 20
        private const val MAX_POPUP_OPTIONS = 40
        private const val MAX_OPTION_LABEL_CHARS = 160
        private const val MAX_LABEL_CHILD_DEPTH = 2
        private val POPUP_ACTION_LABELS = setOf(
            "ok", "okay", "cancel", "close", "accept", "confirm", "done", "save",
            "apply", "back", "clear", "reset", "submit", "next", "continue",
            "cancelar", "cerrar", "aceptar", "confirmar", "listo", "guardar",
            "aplicar", "atras", "volver", "limpiar", "restablecer", "enviar",
            "siguiente", "continuar",
        )
        private val POPUP_ACTION_PREFIXES = listOf(
            "cancel", "close", "cerrar", "cancelar", "aceptar", "confirmar",
        )
    }
}
