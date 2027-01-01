package com.rich.chester_app.capture

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

internal enum class FormType {
    NONE,
    FULL_PAGE,
    STEP_BY_STEP,
    MIXED,
}

internal enum class FormControlKind {
    NONE,
    EDITABLE,
    AUTOCOMPLETE,
    SELECT,
    CHECKBOX,
    SWITCH,
    RADIO,
    DATE,
    TIME,
    DATETIME,
    SEARCH,
    URL,
    FILE,
    HIDDEN,
    SLIDER,
    SUBMIT,
    RESET,
    BUTTON,
}

internal fun FormControlKind.isAction(): Boolean =
    this == FormControlKind.SUBMIT ||
        this == FormControlKind.RESET ||
        this == FormControlKind.BUTTON

internal enum class FormFieldKind {
    PASSWORD,
    EMAIL,
    PHONE,
    NUMBER,
    FIRST_NAME,
    LAST_NAME,
    FULL_NAME,
    LINKEDIN,
    WEBSITE,
    LOCATION,
    ADDRESS,
    CITY,
    COUNTRY,
    SALARY,
    DATE,
    TIME,
    DATETIME,
    SEARCH,
    URL,
    OPEN_TEXT,
    SHORT_TEXT,
    AUTOCOMPLETE,
    SELECT,
    CHECKBOX,
    MULTI_SELECT,
    SWITCH,
    RADIO,
    SLIDER,
    FILE,
    HIDDEN,
    SUBMIT,
    RESET,
    BUTTON,
    UNKNOWN,
}

internal data class FormOption(
    val label: String,
    val node: AccessibilityNodeInfo,
    val isChecked: Boolean = false,
)

internal data class FormField(
    val node: AccessibilityNodeInfo,
    val key: String,
    val label: String,
    val hint: String,
    val viewId: String,
    val className: String,
    val inputType: Int,
    val kind: FormFieldKind,
    val controlKind: FormControlKind = FormControlKind.NONE,
    val isVisible: Boolean,
    val isPassword: Boolean,
    val isChecked: Boolean = false,
    val isSensitive: Boolean = false,
    val currentValue: String = "",
    val options: List<FormOption> = emptyList(),
    val bounds: Rect = Rect(),
)

internal data class FormButton(
    val node: AccessibilityNodeInfo,
    val label: String,
)

internal data class ScannedForm(
    val type: FormType,
    val packageName: String,
    val fields: List<FormField>,
    val nextButton: FormButton? = null,
    val submitButton: FormButton? = null,
    val captchaDetected: Boolean = false,
    val fileUploadField: FormButton? = null,
    val screenText: String = "",
)
