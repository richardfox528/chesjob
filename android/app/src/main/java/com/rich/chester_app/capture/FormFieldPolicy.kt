package com.rich.chester_app.capture

/**
 * Single source of truth for which scanned fields count as fill steps and
 * which ones the fill session attempts to process.
 */
internal object FormFieldPolicy {
    private val NON_FILLABLE_KINDS = setOf(
        FormFieldKind.HIDDEN,
        FormFieldKind.SUBMIT,
        FormFieldKind.RESET,
        FormFieldKind.BUTTON,
        FormFieldKind.FILE,
    )
    private val NON_SCROLLING_KINDS = setOf(
        FormFieldKind.PASSWORD,
        FormFieldKind.UNKNOWN,
    )

    fun shouldProcess(field: FormField): Boolean {
        if (field.kind in NON_FILLABLE_KINDS) return false
        // WebView fields outside the viewport are exposed with clipped bounds
        // (for example width > 0 and height == 0), so only skip nodes that were
        // never laid out at all. Scrollable ones are revealed by the navigator.
        if (!field.isVisible && isCompletelyUnlaidOut(field)) return false
        if (!field.isVisible && field.kind in NON_SCROLLING_KINDS) return false
        return true
    }

    fun countActionable(form: ScannedForm): Int =
        form.fields.count(::shouldProcess).coerceAtLeast(1)

    private fun isCompletelyUnlaidOut(field: FormField): Boolean =
        field.bounds.width() <= 0 && field.bounds.height() <= 0
}
