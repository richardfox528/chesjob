package com.rich.chester_app.capture

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

internal object FormTreeScanner {
    private const val MAX_DEPTH = 50
    private const val MAX_NODES = 2500
    private const val MAX_SCREEN_TEXT = 3500
    private val VALUE_CONTROL_KINDS = setOf(
        FormControlKind.EDITABLE,
        FormControlKind.AUTOCOMPLETE,
        FormControlKind.SELECT,
        FormControlKind.SEARCH,
        FormControlKind.URL,
        FormControlKind.DATE,
        FormControlKind.TIME,
        FormControlKind.DATETIME,
    )

    data class ScanAccumulator(
        val fields: MutableList<FormField> = mutableListOf(),
        var nextButton: FormButton? = null,
        var submitButton: FormButton? = null,
        var loginButton: FormButton? = null,
        var fileUpload: FormButton? = null,
        var captchaDetected: Boolean = false,
        val screenText: StringBuilder = StringBuilder(),
        val seenKeys: MutableMap<String, Int> = mutableMapOf(),
        val addedControlSlots: MutableSet<String> = mutableSetOf(),
        val consumedGroupParents: MutableSet<AccessibilityNodeInfo> = mutableSetOf(),
        var visited: Int = 0,
    )

    fun scan(root: AccessibilityNodeInfo?, packageName: String): ScannedForm {
        if (root == null) return ScannedForm(FormType.NONE, packageName, emptyList())
        val webRoots = findVisibleWebRoots(root)
        if (webRoots.isNotEmpty()) {
            val webAcc = ScanAccumulator()
            webRoots.forEach { traverse(it, webAcc, 0) }
            if (webAcc.fields.isNotEmpty()) return buildScan(webAcc, packageName)
        }
        val acc = ScanAccumulator()
        traverse(root, acc, 0)
        return buildScan(acc, packageName)
    }

    private fun buildScan(acc: ScanAccumulator, packageName: String): ScannedForm {
        val fields = acc.fields.toList()
        val hasNext = acc.nextButton != null
        val hasSubmit = acc.submitButton != null
        val text = acc.screenText.toString()
        val hasLogin = acc.loginButton != null || FormHeuristics.isLoginScreen(text)
        val jobSignal = FormHeuristics.hasJobSignal(text)
        val type = FormHeuristics.classify(
            fieldCount = countEntryFields(fields),
            hasNext = hasNext,
            hasSubmit = hasSubmit,
            hasLogin = hasLogin,
            hasJobSignal = jobSignal,
            hasPassword = hasVisiblePassword(fields),
        )
        return ScannedForm(
            type = type,
            packageName = packageName,
            fields = fields,
            nextButton = acc.nextButton,
            submitButton = acc.submitButton,
            captchaDetected = acc.captchaDetected,
            fileUploadField = acc.fileUpload,
            screenText = text.take(MAX_SCREEN_TEXT),
        )
    }

    /**
     * Browser chrome (URL bar, toolbar buttons) lives outside the page's
     * WebView. When a visible WebView with form fields exists, scan only that
     * page content instead of the browser toolbar and status controls.
     */
    private fun findVisibleWebRoots(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue += root
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited += 1
            val className = node.className?.toString().orEmpty()
            if (className.contains("WebView", ignoreCase = true)) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (node.isVisibleToUser && bounds.width() > 0 && bounds.height() > 0) {
                    roots += node
                }
                continue
            }
            for (index in 0 until node.childCount) {
                val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
                queue += child
            }
        }
        return roots
    }

    private fun traverse(
        node: AccessibilityNodeInfo,
        acc: ScanAccumulator,
        depth: Int,
        suppressedKinds: Set<FormControlKind> = emptySet(),
    ) {
        if (depth > MAX_DEPTH || acc.visited >= MAX_NODES) return
        acc.visited += 1
        val visible = node.isVisibleToUser
        val className = node.className?.toString().orEmpty()
        val text = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        val viewId = node.viewIdResourceName.orEmpty()
        val combined = listOf(text, description, viewId).filter(String::isNotBlank).joinToString(" ")
        if (visible && combined.isNotEmpty() && acc.screenText.length < MAX_SCREEN_TEXT) {
            acc.screenText.append(combined).append('\n')
        }
        if (visible && FormHeuristics.isCaptchaLabel(combined)) acc.captchaDetected = true

        var childSuppressed = suppressedKinds

        // 1. Handle explicit radio groups as a single grouped form field.
        if (FormControlClassifier.isRadioGroupContainer(node) && node !in acc.consumedGroupParents) {
            val options = FormLabelExtractor.collectGroupOptions(node, FormControlKind.RADIO)
            if (options.isNotEmpty()) {
                acc.consumedGroupParents += node
                val question = FormLabelExtractor.extractGroupQuestion(node, options.first().label)
                addField(
                    acc = acc,
                    node = node,
                    label = question,
                    hint = "",
                    viewId = viewId,
                    className = className,
                    inputType = node.inputType,
                    kind = FormFieldKind.RADIO,
                    controlKind = FormControlKind.RADIO,
                    visible = visible,
                    isPassword = false,
                    isChecked = options.any { it.isChecked },
                    isSensitive = FormControlClassifier.isSensitiveLabel(
                        "$question $viewId ${options.joinToString(" ") { it.label }}",
                    ),
                    currentValue = options.firstOrNull { it.isChecked }?.label.orEmpty(),
                    options = options,
                )
                return
            }
        }

        // 2. Classify individual control nodes (inputs, selects, comboboxes, checkboxes, radios, switches, dates, sliders).
        val controlKind = FormLabelExtractor.controlKindOf(node)
        if ((controlKind == FormControlKind.RADIO || controlKind == FormControlKind.CHECKBOX) &&
            hasConsumedGroupAncestor(node, acc)
        ) {
            // Options of an already grouped radio/checkbox set must not become extra fields.
            return
        }
        if (controlKind.isAction()) {
            if (visible) {
                recordActionButton(node, acc, text, description, viewId)
            }
            // Action containers can wrap real form controls; keep walking children.
        } else if (controlKind != FormControlKind.NONE) {
            var handledGroup = false
            if (controlKind == FormControlKind.RADIO) {
                val group = FormControlGrouping.findRadioGroupParent(node)
                if (group != null && group !in acc.consumedGroupParents) {
                    val options = FormLabelExtractor.collectGroupOptions(group, FormControlKind.RADIO)
                    if (options.isNotEmpty()) {
                        acc.consumedGroupParents += group
                        val question = FormLabelExtractor.extractGroupQuestion(group, options.first().label)
                        val groupViewId = group.viewIdResourceName.orEmpty().ifBlank { viewId }
                        addField(
                            acc = acc,
                            node = group,
                            label = question,
                            hint = "",
                            viewId = groupViewId,
                            className = group.className?.toString().orEmpty().ifBlank { className },
                            inputType = node.inputType,
                            kind = FormFieldKind.RADIO,
                            controlKind = FormControlKind.RADIO,
                            visible = visible || group.isVisibleToUser,
                            isPassword = false,
                            isChecked = options.any { it.isChecked },
                            isSensitive = FormControlClassifier.isSensitiveLabel(
                                "$question $groupViewId ${options.joinToString(" ") { it.label }}",
                            ),
                            currentValue = options.firstOrNull { it.isChecked }?.label.orEmpty(),
                            options = options,
                        )
                        handledGroup = true
                    }
                }
            }

            if (!handledGroup && controlKind == FormControlKind.CHECKBOX) {
                val group = FormControlGrouping.findCheckboxGroupParent(node)
                if (group != null && group !in acc.consumedGroupParents) {
                    val options = FormLabelExtractor.collectGroupOptions(group, FormControlKind.CHECKBOX)
                    if (options.size in 2..15) {
                        acc.consumedGroupParents += group
                        val question = FormLabelExtractor.extractGroupQuestion(group, options.first().label)
                        val sensitive = FormControlClassifier.isSensitiveLabel(
                            "$question ${group.viewIdResourceName.orEmpty()} " +
                                options.joinToString(" ") { it.label },
                        )
                        addField(
                            acc = acc,
                            node = group,
                            label = question,
                            hint = "",
                            viewId = group.viewIdResourceName.orEmpty().ifBlank { viewId },
                            className = group.className?.toString().orEmpty().ifBlank { className },
                            inputType = node.inputType,
                            kind = FormFieldKind.MULTI_SELECT,
                            controlKind = FormControlKind.CHECKBOX,
                            visible = visible || group.isVisibleToUser,
                            isPassword = false,
                            isChecked = options.any { it.isChecked },
                            isSensitive = sensitive,
                            currentValue = options.filter { it.isChecked }.joinToString(", ") { it.label },
                            options = options,
                        )
                        handledGroup = true
                    }
                }
            }

            if (handledGroup) return

            if (controlKind !in suppressedKinds) {
                val valueControl = controlKind in VALUE_CONTROL_KINDS
                // WebView inputs often expose their placeholder through the text
                // property instead of hintText, so keep it as a label candidate.
                val ownLabelText = if (valueControl) {
                    text.takeIf { FormControlClassifier.isPlaceholderValue(it) }.orEmpty()
                } else {
                    text
                }
                val label = FormLabelExtractor.extractLabel(node, ownLabelText)
                val hint = node.hintText?.toString()?.trim().orEmpty()
                val resolvedLabel = label.ifBlank { hint }.ifBlank { description }
                val classificationLabel = resolvedLabel.ifBlank {
                    text.takeIf { valueControl && FormControlClassifier.isPlaceholderValue(it) }.orEmpty()
                }
                val currentValue = when (controlKind) {
                    FormControlKind.SELECT,
                    FormControlKind.DATE,
                    FormControlKind.TIME,
                    FormControlKind.DATETIME,
                    FormControlKind.SEARCH,
                    FormControlKind.URL,
                    FormControlKind.EDITABLE,
                    FormControlKind.AUTOCOMPLETE,
                    -> FormLabelExtractor.currentControlValue(node)
                    else -> ""
                }
                val kind = FormHeuristics.classifyField(
                    label = classificationLabel,
                    viewId = viewId,
                    inputType = node.inputType,
                    className = className,
                    isPassword = node.isPassword,
                    enabled = node.isEnabled,
                    controlKind = controlKind,
                )
                addField(
                    acc = acc,
                    node = node,
                    label = resolvedLabel,
                    hint = hint,
                    viewId = viewId,
                    className = className,
                    inputType = node.inputType,
                    kind = kind,
                    controlKind = controlKind,
                    visible = visible,
                    isPassword = node.isPassword,
                    isChecked = FormControlClassifier.isCheckedOrSelected(node),
                    isSensitive = controlKind != FormControlKind.FILE &&
                        FormControlClassifier.isSensitiveLabel(
                            "$resolvedLabel $viewId $text $description",
                        ),
                    currentValue = currentValue,
                )
                if (controlKind == FormControlKind.FILE && acc.fileUpload == null) {
                    val fileLabel = resolvedLabel.ifBlank { viewId }
                    acc.fileUpload = FormButton(node, fileLabel)
                }
            }
            // Nested nodes of the same control kind are usually the label/child of this control.
            if (!controlKind.isAction()) {
                childSuppressed = suppressedKinds + controlKind
            }
        } else if (visible && isButtonLike(node, className) && combined.isNotBlank()) {
            recordActionButton(node, acc, text, description, viewId)
        }

        for (index in 0 until node.childCount) {
            if (acc.visited >= MAX_NODES) return
            val child = node.getChild(index) ?: continue
            traverse(child, acc, depth + 1, childSuppressed)
        }
    }

    private fun addField(
        acc: ScanAccumulator,
        node: AccessibilityNodeInfo,
        label: String,
        hint: String,
        viewId: String,
        className: String,
        inputType: Int,
        kind: FormFieldKind,
        controlKind: FormControlKind,
        visible: Boolean,
        isPassword: Boolean,
        isChecked: Boolean = false,
        isSensitive: Boolean = false,
        currentValue: String = "",
        options: List<FormOption> = emptyList(),
    ) {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.isEmpty) {
            val slot = "${controlKind.name}:${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}"
            if (!acc.addedControlSlots.add(slot)) return
        }
        val baseKey = (viewId.ifBlank { className }).ifBlank { "field" }
        val occurrence = acc.seenKeys.getOrDefault(baseKey, 0)
        acc.seenKeys[baseKey] = occurrence + 1
        val labelPart = label.lowercase(Locale.ROOT).take(60)
        val key = "$baseKey#$occurrence:$labelPart"
        acc.fields += FormField(
            node = node,
            key = key,
            label = label,
            hint = hint,
            viewId = viewId,
            className = className,
            inputType = inputType,
            kind = kind,
            controlKind = controlKind,
            isVisible = visible,
            isPassword = isPassword,
            isChecked = isChecked,
            isSensitive = isSensitive,
            currentValue = currentValue,
            options = options,
            bounds = bounds,
        )
    }

    private fun recordActionButton(
        node: AccessibilityNodeInfo,
        acc: ScanAccumulator,
        text: String,
        description: String,
        viewId: String,
    ) {
        val cleanViewId = FormLabelExtractor.cleanViewId(viewId)
        val label = text.ifBlank { description }.ifBlank { cleanViewId }
        if (FormHeuristics.isFileLabel(label) || FormHeuristics.isFileLabel(viewId)) {
            if (acc.fileUpload == null) acc.fileUpload = FormButton(node, label)
        }
        if (
            FormHeuristics.isNextLabel(label) &&
            acc.nextButton == null &&
            !FormHeuristics.isFileLabel(label)
        ) {
            acc.nextButton = FormButton(node, label)
        }
        if (
            FormHeuristics.isSubmitLabel(label) &&
            acc.submitButton == null &&
            !FormHeuristics.isFileLabel(label)
        ) {
            acc.submitButton = FormButton(node, label)
        }
        if (FormHeuristics.isLoginLabel(label) && acc.loginButton == null) {
            acc.loginButton = FormButton(node, label)
        }
    }

    internal fun countEntryFields(fields: List<FormField>): Int =
        fields.count { field ->
            isEntryField(field.kind) &&
                field.kind != FormFieldKind.PASSWORD &&
                field.kind != FormFieldKind.HIDDEN
        }

    internal fun hasVisiblePassword(fields: List<FormField>): Boolean =
        fields.any { field ->
            field.isVisible && (field.isPassword || field.kind == FormFieldKind.PASSWORD)
        }

    private fun isEntryField(kind: FormFieldKind): Boolean = when (kind) {
        FormFieldKind.HIDDEN,
        FormFieldKind.SUBMIT,
        FormFieldKind.RESET,
        FormFieldKind.BUTTON,
        -> false
        else -> true
    }

    private fun hasConsumedGroupAncestor(
        node: AccessibilityNodeInfo,
        acc: ScanAccumulator,
    ): Boolean {
        if (acc.consumedGroupParents.isEmpty()) return false
        var current = node.parent
        var depth = 0
        while (current != null && depth < 4) {
            if (current in acc.consumedGroupParents) return true
            current = current.parent
            depth += 1
        }
        return false
    }

    private fun isButtonLike(node: AccessibilityNodeInfo, className: String): Boolean =
        node.isClickable &&
            (className.contains("Button", ignoreCase = true) || !node.isEditable)
}
