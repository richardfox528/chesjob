package com.rich.chester_app.capture

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.rich.chester_app.R

/**
 * Renders floating overlay modals and the live progress bar for form autofill.
 * Primary modal actions are text buttons; compact dismiss and cancel controls
 * are icon-only Material vector buttons with accessible descriptions.
 */
internal class FormOverlayController(
    private val context: Context,
    private val windowManager: WindowManager,
) {
    private var modalView: View? = null
    private var progressView: View? = null
    private var progressText: TextView? = null

    fun showPreview(
        form: ScannedForm,
        onConfirm: () -> Unit,
        onCancel: () -> Unit,
    ) {
        removeModal()
        val surface = ContextCompat.getColor(context, R.color.brand_surface)
        val onSurface = ContextCompat.getColor(context, R.color.brand_on_surface)
        val primary = ContextCompat.getColor(context, R.color.brand_primary)
        val onPrimary = ContextCompat.getColor(context, R.color.brand_on_primary)

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            addView(
                modalHeader(
                    title = context.getString(R.string.form_fill_title),
                    closeDescription = context.getString(R.string.form_fill_preview_cancel),
                    onClose = {
                        removeModal()
                        onCancel()
                    },
                ),
            )
            addView(textView(context.getString(R.string.form_fill_preview_message), 14f, onSurface))
            val typeSummary = context.getString(
                when (form.type) {
                    FormType.FULL_PAGE -> R.string.form_fill_type_full
                    FormType.STEP_BY_STEP -> R.string.form_fill_type_step
                    FormType.MIXED -> R.string.form_fill_type_mixed
                    FormType.NONE -> R.string.form_fill_type_full
                },
            ) + " · " + context.getString(
                R.string.form_fill_fields_count,
                form.fields.size,
            )
            addView(textView(typeSummary, 13f, onSurface, bold = true))
            val fieldsList = form.fields.take(14).joinToString("\n") { field ->
                val name = field.label.ifBlank { fieldKindLabel(field.kind) }
                val tag = fieldKindLabel(field.kind)
                "• $name ($tag)"
            }
            if (fieldsList.isNotBlank()) addView(textView(fieldsList, 13f, onSurface))
            addView(textView(context.getString(R.string.form_fill_preview_manual_hint), 12f, onSurface))
            addView(textView(context.getString(R.string.form_fill_submit_notice), 12f, onSurface, bold = true))
            if (form.captchaDetected) {
                addView(textView(context.getString(R.string.form_fill_pending_captcha), 12f, onSurface, bold = true))
            }
            if (form.fileUploadField != null) {
                addView(textView(context.getString(R.string.form_fill_pending_upload), 12f, onSurface, bold = true))
            }
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                    setPadding(0, dp(16), 0, 0)
                    addView(
                        textActionButton(
                            label = context.getString(R.string.form_fill_preview_confirm),
                            textColor = onPrimary,
                            backgroundColor = primary,
                            onClick = {
                                removeModal()
                                onConfirm()
                            },
                        ),
                    )
                },
            )
        }
        showModal(buildModal(content, surface))
    }

    fun showSummary(
        filled: List<Pair<String, String>>,
        pending: List<String>,
        cancelled: Boolean,
        onClose: () -> Unit,
    ) {
        removeModal()
        val surface = ContextCompat.getColor(context, R.color.brand_surface)
        val onSurface = ContextCompat.getColor(context, R.color.brand_on_surface)
        val primary = ContextCompat.getColor(context, R.color.brand_primary)
        val onPrimary = ContextCompat.getColor(context, R.color.brand_on_primary)

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            addView(
                modalHeader(
                    title = context.getString(R.string.form_fill_summary_title),
                    closeDescription = context.getString(R.string.form_fill_summary_close),
                    onClose = {
                        removeModal()
                        onClose()
                    },
                ),
            )
            if (cancelled) {
                addView(textView(context.getString(R.string.form_fill_summary_cancelled), 13f, onSurface, bold = true))
            }
            addView(textView(context.getString(R.string.form_fill_summary_filled, filled.size), 14f, onSurface, bold = true))
            val filledSummary = filled.take(12).joinToString("\n") { [label, value] ->
                "• $label: ${value.replace('\n', ' ').take(120)}"
            }
            if (filledSummary.isNotBlank()) addView(textView(filledSummary, 13f, onSurface))
            addView(textView(context.getString(R.string.form_fill_summary_pending, pending.size), 14f, onSurface, bold = true))
            val pendingSummary = pending.distinct().take(12).joinToString("\n") { "• $it" }
            if (pendingSummary.isNotBlank()) addView(textView(pendingSummary, 13f, onSurface))
            addView(textView(context.getString(R.string.form_fill_submit_notice), 12f, onSurface, bold = true))
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                    setPadding(0, dp(16), 0, 0)
                    addView(
                        textActionButton(
                            label = context.getString(R.string.form_fill_summary_close),
                            textColor = onPrimary,
                            backgroundColor = primary,
                            onClick = {
                                removeModal()
                                onClose()
                            },
                        ),
                    )
                },
            )
        }
        showModal(buildModal(content, surface))
    }

    fun showProgress() {
        removeProgress()
        val primary = ContextCompat.getColor(context, R.color.brand_primary)
        val onPrimary = ContextCompat.getColor(context, R.color.brand_on_primary)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(8), dp(8))
            background = roundedBackground(Color.rgb(28, 27, 31), dp(28))
            elevation = 10f
        }
        val label = textView(
            context.getString(R.string.form_fill_progress_title),
            14f,
            Color.WHITE,
            bold = true,
        ).apply {
            setPadding(0, 0, dp(12), 0)
        }
        progressText = label
        row.addView(
            label,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        val cancelButton = iconActionButton(
            iconRes = R.drawable.ic_form_close,
            tintColor = onPrimary,
            backgroundColor = primary,
            sizeDp = 40,
            contentDescriptionText = context.getString(R.string.form_fill_cancel),
            onClick = { FormFillRuntime.cancel() },
        )
        row.addView(cancelButton)

        val params = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dp(48)
        }
        try {
            windowManager.addView(row, params)
            progressView = row
        } catch (exception: Exception) {
            Log.w(TAG, "Could not attach form progress overlay.", exception)
            progressText = null
        }
    }

    fun updateProgress(step: Int, total: Int) {
        progressText?.text = context.getString(
            R.string.form_fill_progress_step,
            step,
            total,
        )
    }

    fun removeProgress() {
        val view = progressView ?: return
        progressView = null
        progressText = null
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
            // The view may already be detached.
        }
    }

    fun removeModal() {
        val view = modalView ?: return
        modalView = null
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
            // The view may already be detached.
        }
    }

    fun removeAll() {
        removeProgress()
        removeModal()
    }

    private fun modalHeader(
        title: String,
        closeDescription: String,
        onClose: () -> Unit,
    ): View {
        val onSurface = ContextCompat.getColor(context, R.color.brand_on_surface)
        val headerActionBackground = ContextCompat.getColor(context, R.color.brand_background)
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
            addView(
                textView(title, 19f, onSurface, bold = true),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(
                iconActionButton(
                    iconRes = R.drawable.ic_form_close,
                    tintColor = onSurface,
                    backgroundColor = headerActionBackground,
                    sizeDp = 40,
                    contentDescriptionText = closeDescription,
                    onClick = onClose,
                ),
            )
        }
    }

    internal fun textActionButton(
        label: String,
        textColor: Int,
        backgroundColor: Int,
        onClick: () -> Unit,
    ): TextView = TextView(context).apply {
        text = label
        textSize = 14f
        setTextColor(textColor)
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(20), 0, dp(20), 0)
        minHeight = dp(48)
        minWidth = dp(48)
        background = roundedBackground(backgroundColor, dp(24))
        isClickable = true
        isFocusable = true
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            dp(48),
        )
        setOnClickListener { onClick() }
    }

    internal fun iconActionButton(
        iconRes: Int,
        tintColor: Int,
        backgroundColor: Int,
        sizeDp: Int,
        contentDescriptionText: String,
        onClick: () -> Unit,
    ): ImageButton = ImageButton(context).apply {
        setImageResource(iconRes)
        imageTintList = android.content.res.ColorStateList.valueOf(tintColor)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val pad = dp((sizeDp / 4).coerceAtLeast(8))
        setPadding(pad, pad, pad, pad)
        background = roundedBackground(backgroundColor, dp(sizeDp / 2))
        contentDescription = contentDescriptionText
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        setOnClickListener { onClick() }
    }

    private fun buildModal(content: View, surfaceColor: Int): View {
        val scroll = ScrollView(context).apply {
            background = roundedBackground(surfaceColor, dp(20))
            clipToOutline = true
            elevation = 12f
            addView(
                content,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        return FrameLayout(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(20), dp(28), dp(20), dp(28))
            addView(
                scroll,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )
        }
    }

    private fun showModal(view: View) {
        val params = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            dimAmount = 0.5f
            gravity = Gravity.CENTER
        }
        try {
            windowManager.addView(view, params)
            modalView = view
        } catch (exception: Exception) {
            Log.w(TAG, "Could not attach form overlay.", exception)
        }
    }

    private fun fieldKindLabel(kind: FormFieldKind): String = context.getString(
        when (kind) {
            FormFieldKind.SELECT -> R.string.form_fill_kind_select
            FormFieldKind.AUTOCOMPLETE -> R.string.form_fill_kind_autocomplete
            FormFieldKind.RADIO -> R.string.form_fill_kind_radio
            FormFieldKind.CHECKBOX -> R.string.form_fill_kind_checkbox
            FormFieldKind.MULTI_SELECT -> R.string.form_fill_kind_multi_select
            FormFieldKind.SWITCH -> R.string.form_fill_kind_switch
            FormFieldKind.DATE -> R.string.form_fill_kind_date
            FormFieldKind.TIME -> R.string.form_fill_kind_time
            FormFieldKind.DATETIME -> R.string.form_fill_kind_datetime
            FormFieldKind.SEARCH -> R.string.form_fill_kind_search
            FormFieldKind.URL,
            FormFieldKind.WEBSITE,
            FormFieldKind.LINKEDIN,
            -> R.string.form_fill_kind_url
            FormFieldKind.FILE -> R.string.form_fill_kind_file
            FormFieldKind.HIDDEN -> R.string.form_fill_kind_hidden
            FormFieldKind.SUBMIT -> R.string.form_fill_kind_submit
            FormFieldKind.RESET -> R.string.form_fill_kind_reset
            FormFieldKind.BUTTON -> R.string.form_fill_kind_button
            FormFieldKind.SLIDER -> R.string.form_fill_kind_slider
            FormFieldKind.PASSWORD -> R.string.form_fill_kind_password
            FormFieldKind.ADDRESS -> R.string.form_fill_kind_address
            else -> R.string.form_fill_kind_text
        },
    )

    private fun textView(
        value: String,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false,
    ): TextView = TextView(context).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        setPadding(0, dp(4), 0, dp(4))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        inputType = InputType.TYPE_NULL
        isFocusable = false
    }

    private fun roundedBackground(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "FormOverlay"
    }
}
