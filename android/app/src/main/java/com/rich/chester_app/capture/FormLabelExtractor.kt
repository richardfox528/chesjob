package com.rich.chester_app.capture

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Resolves meaningful labels, question headings, and option items for Android
 * and WebView/Chrome form controls.
 */
internal object FormLabelExtractor {
    private const val MAX_GROUP_SCAN_DEPTH = 4
    private const val MAX_GROUP_SCAN_NODES = 80
    private const val MAX_LABEL_ANCESTOR_DEPTH = 4
    private const val MAX_LABEL_CHARS = 160

    private val GENERIC_LABELS = setOf(
        "edit",
        "edit text",
        "edit box",
        "text field",
        "textfield",
        "text box",
        "textbox",
        "input",
        "input field",
        "field",
        "campo",
        "campo de texto",
        "cuadro de texto",
        "caja de texto",
        "editar",
        "button",
        "boton",
        "checkbox",
        "check box",
        "casilla",
        "radio button",
        "opcion",
        "option",
        "switch",
        "interruptor",
    )

    fun extractLabel(node: AccessibilityNodeInfo, ownText: String): String {
        val labeledByText = usableLabel(readNodeText(labeledByNode(node)))
        if (labeledByText.isNotBlank()) return labeledByText.take(MAX_LABEL_CHARS)

        val description = usableLabel(node.contentDescription?.toString().orEmpty())
        if (description.isNotBlank()) return description.take(MAX_LABEL_CHARS)

        val supplemental = usableLabel(FormControlClassifier.supplementalDescription(node))
        if (supplemental.isNotBlank()) return supplemental.take(MAX_LABEL_CHARS)

        val wrapper = usableLabel(findWrapperLabel(node))
        if (wrapper.isNotBlank()) return wrapper.take(MAX_LABEL_CHARS)

        val preceding = usableLabel(findNearestPrecedingLabel(node))
        if (preceding.isNotBlank()) return preceding.take(MAX_LABEL_CHARS)

        val hint = node.hintText?.toString()?.trim().orEmpty()
        if (hint.isNotEmpty() &&
            !FormControlClassifier.isPlaceholderValue(hint) &&
            !isGenericLabel(hint)
        ) {
            return hint.take(MAX_LABEL_CHARS)
        }

        val tooltip =
            node.tooltipText?.toString()?.trim().orEmpty()
        if (tooltip.isNotEmpty() && !isGenericLabel(tooltip)) {
            return tooltip.take(MAX_LABEL_CHARS)
        }

        if (hint.isNotEmpty() && !isGenericLabel(hint)) {
            return hint.take(MAX_LABEL_CHARS)
        }

        if (ownText.isNotEmpty() &&
            ownText.length < 80 &&
            !isPureSymbol(ownText) &&
            !isGenericLabel(ownText)
        ) {
            return ownText.take(MAX_LABEL_CHARS)
        }

        val viewId = cleanViewId(node.viewIdResourceName.orEmpty())
        if (viewId.isNotEmpty() && !isGenericLabel(viewId)) {
            return viewId.take(MAX_LABEL_CHARS)
        }
        return ""
    }

    fun extractGroupQuestion(container: AccessibilityNodeInfo, firstOptionLabel: String): String {
        val labeledByText = usableLabel(readNodeText(labeledByNode(container)))
        if (labeledByText.isNotBlank() &&
            !labeledByText.equals(firstOptionLabel, ignoreCase = true)
        ) {
            return labeledByText.take(MAX_LABEL_CHARS)
        }

        val description = usableLabel(container.contentDescription?.toString().orEmpty())
        if (description.isNotBlank() &&
            !description.equals(firstOptionLabel, ignoreCase = true)
        ) {
            return description.take(MAX_LABEL_CHARS)
        }

        // Look for a heading or prompt text child inside the container before options.
        for (index in 0 until container.childCount) {
            val child = container.getChild(index) ?: continue
            val controlKind = controlKindOf(child)
            if (controlKind == FormControlKind.RADIO ||
                controlKind == FormControlKind.CHECKBOX ||
                controlKind.isAction() ||
                containsFormControl(child, depth = 0, budget = 24)
            ) {
                break
            }
            val text = usableLabel(readDirectOrNestedLabel(child, depth = 0))
            if (text.isNotEmpty() &&
                !text.equals(firstOptionLabel, ignoreCase = true)
            ) {
                return text.take(MAX_LABEL_CHARS)
            }
        }

        val preceding = usableLabel(findNearestPrecedingLabel(container))
        if (preceding.isNotEmpty() &&
            !preceding.equals(firstOptionLabel, ignoreCase = true)
        ) {
            return preceding.take(MAX_LABEL_CHARS)
        }

        val viewId = cleanViewId(container.viewIdResourceName.orEmpty())
        if (viewId.isNotEmpty() && !isGenericLabel(viewId)) {
            return viewId.take(MAX_LABEL_CHARS)
        }
        return firstOptionLabel
    }

    fun hasHeadingBeforeOptions(container: AccessibilityNodeInfo): Boolean {
        for (index in 0 until container.childCount) {
            val child = container.getChild(index) ?: continue
            if (isControlOrActionNode(child) || containsFormControl(child, depth = 0, budget = 24)) {
                return false
            }
            val text = usableLabel(readDirectOrNestedLabel(child, depth = 0))
            if (text.isNotEmpty()) return true
        }
        return false
    }

    fun collectGroupOptions(
        container: AccessibilityNodeInfo,
        targetKind: FormControlKind,
    ): List<FormOption> {
        val options = mutableListOf<FormOption>()
        var visited = 0
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > MAX_GROUP_SCAN_DEPTH || visited >= MAX_GROUP_SCAN_NODES) return
            visited += 1
            val kind = controlKindOf(node)
            if (kind == targetKind) {
                val label = optionText(node)
                if (label.isNotEmpty() && options.none { it.label.equals(label, ignoreCase = true) }) {
                    options += FormOption(
                        label = label.take(120),
                        node = clickableTarget(node),
                        isChecked = FormControlClassifier.isCheckedOrSelected(node),
                    )
                }
                return
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                walk(child, depth + 1)
            }
        }
        walk(container, 0)
        return options
    }

    fun optionText(node: AccessibilityNodeInfo): String {
        val own = node.text?.toString()?.trim().orEmpty()
        if (own.isNotEmpty() && !isPureSymbol(own)) return own
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (description.isNotEmpty() && !isPureSymbol(description)) return description
        val labeledBy = readNodeText(labeledByNode(node))
        if (labeledBy.isNotEmpty()) return labeledBy
        // In WebViews or Material layouts, the option label may be a sibling
        // TextView, but only reuse it when this node is the sole control in the
        // parent so sibling option labels are never collapsed together.
        val parent = node.parent
        if (parent != null && parent.childCount in 1..16) {
            var controlCount = 0
            var nodeIndex = -1
            for (index in 0 until parent.childCount) {
                val child = parent.getChild(index) ?: continue
                if (child == node) nodeIndex = index
                if (child == node || controlKindOf(child) != FormControlKind.NONE) {
                    controlCount += 1
                }
            }
            if (controlCount <= 1) {
                val parentText = usableLabel(parent.text?.toString().orEmpty())
                if (parentText.isNotEmpty()) return parentText
                for (index in 0 until parent.childCount) {
                    val sibling = parent.getChild(index) ?: continue
                    if (sibling == node || isHeadingNode(sibling)) continue
                    val siblingText = sibling.text?.toString()?.trim().orEmpty()
                    if (siblingText.isNotEmpty() && !isPureSymbol(siblingText)) return siblingText
                }
            } else if (nodeIndex >= 0) {
                // In flat WebView trees each option control and its visible label
                // can be direct siblings. Only accept an adjacent non-control text.
                val adjacent = listOf(nodeIndex + 1, nodeIndex - 1)
                for (index in adjacent) {
                    if (index !in 0 until parent.childCount) continue
                    val sibling = parent.getChild(index) ?: continue
                    if (sibling == node ||
                        controlKindOf(sibling) != FormControlKind.NONE ||
                        isHeadingNode(sibling)
                    ) {
                        continue
                    }
                    val text = usableLabel(readDirectOrNestedLabel(sibling, depth = 0))
                    if (text.isNotEmpty() && text.length <= 80) return text
                }
            }
        }
        return ""
    }

    fun currentControlValue(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) return text
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val childText = child.text?.toString()?.trim().orEmpty()
            if (childText.isNotEmpty() && !isPureSymbol(childText)) return childText
        }
        val state = FormControlClassifier.stateDescription(node)
        if (state.isNotEmpty() && !FormControlClassifier.isDropdownStateCollapsedOrExpanded(state)) {
            return state
        }
        return ""
    }

    fun cleanViewId(viewId: String): String {
        val raw = viewId.substringAfterLast('/').substringAfterLast(':')
        if (raw.isBlank() || raw.all { it.isDigit() }) return ""
        return raw.replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .trim()
    }

    fun controlKindOf(node: AccessibilityNodeInfo): FormControlKind {
        if (FormControlClassifier.isRadioGroupContainer(node)) return FormControlKind.NONE
        return FormControlClassifier.classifyControl(
            className = node.className?.toString().orEmpty(),
            roleDescription = FormControlClassifier.roleDescription(node),
            stateDescription = FormControlClassifier.stateDescription(node),
            inputType = node.inputType,
            isEditable = node.isEditable,
            isCheckable = node.isCheckable,
            isClickable = node.isClickable,
            isEnabled = node.isEnabled,
            isPassword = node.isPassword,
            labelAndHint = listOf(
                node.text?.toString().orEmpty(),
                node.hintText?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
            ).joinToString(" "),
            viewId = node.viewIdResourceName.orEmpty(),
        )
    }

    private fun clickableTarget(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        if (node.isClickable) return node
        val parent = node.parent
        if (parent != null && parent.isClickable && parent.childCount <= 3) return parent
        return node
    }

    private fun findWrapperLabel(node: AccessibilityNodeInfo): String {
        val parent = node.parent ?: return ""
        if (parent.childCount !in 1..8) return ""
        var controlCount = 0
        for (index in 0 until parent.childCount) {
            val child = parent.getChild(index) ?: continue
            if (isControlOrActionNode(child) || containsFormControl(child, depth = 0, budget = 20)) {
                controlCount += 1
            }
        }
        if (controlCount != 1) return ""
        if (!isHeadingNode(parent)) {
            val parentText = usableLabel(parent.text?.toString().orEmpty())
            if (parentText.isNotEmpty()) return parentText
        }
        for (index in 0 until parent.childCount) {
            val sibling = parent.getChild(index) ?: continue
            if (sibling == node || isHeadingNode(sibling)) continue
            if (isControlOrActionNode(sibling) || containsFormControl(sibling, depth = 0, budget = 20)) {
                continue
            }
            val text = usableLabel(readDirectOrNestedLabel(sibling, depth = 0))
            if (text.isNotEmpty()) return text
        }
        return ""
    }

    private fun containsFormControl(
        node: AccessibilityNodeInfo,
        depth: Int,
        budget: Int,
    ): Boolean {
        if (budget <= 0 || depth > MAX_LABEL_ANCESTOR_DEPTH) return false
        if (controlKindOf(node) != FormControlKind.NONE) return true
        var remaining = budget
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            remaining -= 1
            if (remaining <= 0) return false
            if (containsFormControl(child, depth + 1, remaining)) return true
        }
        return false
    }

    private fun findNearestPrecedingLabel(node: AccessibilityNodeInfo): String {
        var current: AccessibilityNodeInfo = node
        repeat(MAX_LABEL_ANCESTOR_DEPTH) {
            val parent = current.parent ?: return@repeat
            val preceding = findPrecedingLabelInParent(parent, current)
            if (preceding.isNotBlank()) return preceding
            current = parent
        }
        val parent = node.parent ?: return ""
        return findFollowingLabelInParent(parent, node)
    }

    private fun findPrecedingLabelInParent(
        parent: AccessibilityNodeInfo,
        child: AccessibilityNodeInfo,
    ): String {
        var nodeIndex = -1
        for (index in 0 until parent.childCount) {
            if (parent.getChild(index) == child) {
                nodeIndex = index
                break
            }
        }
        if (nodeIndex <= 0) return ""
        for (index in (nodeIndex - 1) downTo 0) {
            val sibling = parent.getChild(index) ?: continue
            // A preceding control or control group separates this field from any
            // earlier text. Never reuse a heading that labeled a previous field.
            if (isControlOrActionNode(sibling) ||
                containsFormControl(sibling, depth = 0, budget = 20)
            ) {
                return ""
            }
            if (isHeadingNode(sibling)) continue
            val text = usableLabel(readDirectOrNestedLabel(sibling, depth = 0))
            if (text.isNotEmpty()) return text
        }
        return ""
    }

    private fun findFollowingLabelInParent(
        parent: AccessibilityNodeInfo,
        child: AccessibilityNodeInfo,
    ): String {
        var childIndex = -1
        for (index in 0 until parent.childCount) {
            if (parent.getChild(index) == child) {
                childIndex = index
                break
            }
        }
        if (childIndex < 0) return ""
        for (index in (childIndex + 1) until parent.childCount) {
            val sibling = parent.getChild(index) ?: continue
            if (isControlOrActionNode(sibling) ||
                containsFormControl(sibling, depth = 0, budget = 20)
            ) {
                return ""
            }
            if (isHeadingNode(sibling)) continue
            val text = usableLabel(readDirectOrNestedLabel(sibling, depth = 0))
            if (text.isNotEmpty() && text.length <= 80) return text
        }
        return ""
    }

    private fun isControlOrActionNode(node: AccessibilityNodeInfo): Boolean =
        controlKindOf(node) != FormControlKind.NONE

    fun isHeadingNode(node: AccessibilityNodeInfo): Boolean {
        val role = FormHeuristics.normalize(FormControlClassifier.roleDescription(node))
        return role.isNotEmpty() && (role.contains("heading") ||
                role.contains("encabezado") ||
                role.contains("titulo"))
    }

    @Suppress("DEPRECATION")
    private fun labeledByNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        node.labeledBy

    private fun readNodeText(node: AccessibilityNodeInfo?): String {
        if (node == null) return ""
        return node.text?.toString()?.trim().orEmpty()
            .ifBlank { node.contentDescription?.toString()?.trim().orEmpty() }
    }

    private fun readDirectOrNestedLabel(
        node: AccessibilityNodeInfo,
        depth: Int = 0,
    ): String {
        val direct = readNodeText(node)
        if (direct.isNotEmpty() && !isPureSymbol(direct)) return direct
        if (depth >= 2) return ""
        val children = minOf(node.childCount, 6)
        for (index in 0 until children) {
            val child = node.getChild(index) ?: continue
            if (isControlOrActionNode(child)) continue
            val childText = readDirectOrNestedLabel(child, depth + 1)
            if (childText.isNotEmpty() && !isPureSymbol(childText)) return childText
        }
        return ""
    }

    private fun usableLabel(value: String): String {
        val trimmed = value.trim().take(MAX_LABEL_CHARS)
        if (trimmed.isEmpty() || isPureSymbol(trimmed) || isGenericLabel(trimmed)) return ""
        return trimmed
    }

    private fun isGenericLabel(value: String): Boolean {
        val normalized = FormHeuristics.normalize(value)
        return normalized.isEmpty() || normalized in GENERIC_LABELS
    }

    private fun isPureSymbol(value: String): Boolean {
        val cleaned = value.trim()
        return cleaned.isEmpty() || cleaned.none { it.isLetterOrDigit() }
    }
}
