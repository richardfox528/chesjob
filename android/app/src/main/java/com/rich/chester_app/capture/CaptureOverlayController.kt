package com.rich.chester_app.capture

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.isVisible
import com.rich.chester_app.R
import com.rich.chester_app.data.AppPreferences
import kotlin.math.abs
import kotlin.math.roundToInt

internal class CaptureOverlayController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val mainHandler: Handler,
    private val appPreferences: AppPreferences,
    private val preferences: SharedPreferences,
    private val onCaptureClick: () -> Unit,
    private val onFillFormClick: () -> Unit,
    private val onOverlayDetached: () -> Unit,
    private val onOverlayExpanded: () -> Unit = {},
) {
    private var captureButton: View? = null
    private var formFillButton: View? = null
    private var vortexView: CaptureVortexView? = null
    private var formAvailable = false

    val isAttached: Boolean
        get() = captureButton?.isAttachedToWindow == true

    fun clearStaleReference() {
        captureButton = null
        formFillButton = null
    }

    fun updateFormAvailability(available: Boolean) {
        formAvailable = available
        val button = formFillButton ?: return
        button.isEnabled = available
        button.isClickable = available
        button.alpha = if (available) 1f else 0.35f
        button.contentDescription = context.getString(
            if (available) R.string.form_fill_fab_description else R.string.form_fill_fab,
        )
    }

    fun show() {
        val manager = windowManager
        val captureAction = CaptureActionImageView(context).apply {
            setImageResource(android.R.drawable.ic_menu_camera)
            imageTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(
                    context,
                    R.color.brand_on_primary,
                ),
            )
            scaleType = ImageView.ScaleType.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.brand_primary))
                cornerRadius = dp(28).toFloat()
            }
            elevation = 12f
            contentDescription = context.getString(R.string.capture_fab)
            isClickable = true
            setOnClickListener { onCaptureClick() }
        }
        val fillAction = CaptureActionImageView(context).apply {
            setImageResource(R.drawable.ic_form_fill)
            imageTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(context, R.color.brand_on_primary),
            )
            scaleType = ImageView.ScaleType.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.brand_primary))
                cornerRadius = dp(28).toFloat()
            }
            elevation = 12f
            contentDescription = context.getString(R.string.form_fill_fab)
            isClickable = false
            isEnabled = false
            alpha = 0.35f
            visibility = View.GONE
            setOnClickListener {
                if (formAvailable) onFillFormClick()
            }
        }
        val stopAction = CaptureActionImageView(context).apply {
            setImageResource(R.drawable.ic_capture_stop)
            imageTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(
                    context,
                    R.color.brand_on_primary,
                ),
            )
            scaleType = ImageView.ScaleType.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.brand_primary))
                cornerRadius = dp(28).toFloat()
            }
            elevation = 12f
            contentDescription = context.getString(R.string.capture_stop_description)
            isClickable = true
            visibility = View.GONE
            setOnClickListener {
                preferences.edit {
                    putBoolean(AppPreferences.KEY_CAPTURE_ENABLED, false)
                }
            }
        }
        val overlay = CaptureOverlayLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            addView(
                captureAction,
                LinearLayout.LayoutParams(
                    dp(56),
                    dp(56),
                ),
            )
            addView(
                fillAction,
                LinearLayout.LayoutParams(
                    dp(56),
                    dp(56),
                ).apply {
                    marginStart = dp(8)
                },
            )
            addView(
                stopAction,
                LinearLayout.LayoutParams(
                    dp(56),
                    dp(56),
                ).apply {
                    marginStart = dp(8)
                },
            )
        }
        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        overlay.measure(
            View.MeasureSpec.makeMeasureSpec(
                context.resources.displayMetrics.widthPixels,
                View.MeasureSpec.AT_MOST,
            ),
            View.MeasureSpec.makeMeasureSpec(
                context.resources.displayMetrics.heightPixels,
                View.MeasureSpec.AT_MOST,
            ),
        )
        layoutParams.x = (maxOverlayX(overlay) * appPreferences.captureFabXFraction)
            .roundToInt()
        layoutParams.y = minOverlayY() +
            (
                (maxOverlayY(overlay) - minOverlayY()) *
                    appPreferences.captureFabYFraction
                ).roundToInt()
        var savedAnchorX = layoutParams.x
        var initialRawX = 0f
        var initialRawY = 0f
        var initialWindowX = 0
        var initialWindowY = 0
        var dragging = false
        var longPressTriggered = false

        fun updateOverlayLayout() {
            try {
                manager.updateViewLayout(overlay, layoutParams)
            } catch (exception: IllegalArgumentException) {
                Log.e(TAG, "Could not reposition the capture overlay.", exception)
            }
        }

        fun measureOverlay() {
            overlay.measure(
                View.MeasureSpec.makeMeasureSpec(
                    context.resources.displayMetrics.widthPixels,
                    View.MeasureSpec.AT_MOST,
                ),
                View.MeasureSpec.makeMeasureSpec(
                    context.resources.displayMetrics.heightPixels,
                    View.MeasureSpec.AT_MOST,
                ),
            )
        }

        fun collapseStopAction() {
            if (!stopAction.isVisible) return
            stopAction.visibility = View.GONE
            fillAction.visibility = View.GONE
            measureOverlay()
            layoutParams.x = savedAnchorX.coerceIn(0, maxOverlayX(overlay))
            updateOverlayLayout()
        }

        fun expandStopAction() {
            if (stopAction.isVisible) return
            fillAction.visibility = View.VISIBLE
            stopAction.visibility = View.VISIBLE
            updateFormAvailability(formAvailable)
            measureOverlay()
            layoutParams.x = savedAnchorX.coerceAtMost(maxOverlayX(overlay))
            updateOverlayLayout()
            onOverlayExpanded()
        }

        overlay.onOutsideTouch = {
            if (stopAction.isVisible) collapseStopAction()
        }
        val longPressAction = Runnable {
            if (!dragging && captureAction.isPressed) {
                longPressTriggered = true
                expandStopAction()
            }
        }
        captureAction.setOnLongClickListener {
            expandStopAction()
            true
        }
        captureAction.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (stopAction.isVisible) collapseStopAction()
                    initialRawX = event.rawX
                    initialRawY = event.rawY
                    initialWindowX = layoutParams.x
                    initialWindowY = layoutParams.y
                    savedAnchorX = initialWindowX
                    dragging = false
                    longPressTriggered = false
                    captureAction.isPressed = true
                    mainHandler.removeCallbacks(longPressAction)
                    mainHandler.postDelayed(
                        longPressAction,
                        ViewConfiguration.getLongPressTimeout().toLong(),
                    )
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaX = event.rawX - initialRawX
                    val deltaY = event.rawY - initialRawY
                    val touchSlop =
                        ViewConfiguration.get(context).scaledTouchSlop.toFloat()
                    if (
                        (!dragging) &&
                        (!longPressTriggered) &&
                        ((abs(deltaX) > touchSlop) || (abs(deltaY) > touchSlop))
                    ) {
                        dragging = true
                        mainHandler.removeCallbacks(longPressAction)
                        captureAction.isPressed = false
                        collapseStopAction()
                    }
                    if (dragging) {
                        layoutParams.x = (initialWindowX + deltaX.roundToInt())
                            .coerceIn(0, maxOverlayX(overlay))
                        layoutParams.y = (initialWindowY + deltaY.roundToInt())
                            .coerceIn(minOverlayY(), maxOverlayY(overlay))
                        savedAnchorX = layoutParams.x
                        updateOverlayLayout()
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPressAction)
                    captureAction.isPressed = false
                    if (dragging) {
                        saveOverlayPosition(overlay, layoutParams)
                    } else if (!longPressTriggered) {
                        collapseStopAction()
                        captureAction.performClick()
                    }
                    dragging = false
                    longPressTriggered = false
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressAction)
                    captureAction.isPressed = false
                    if (dragging) saveOverlayPosition(overlay, layoutParams)
                    dragging = false
                    longPressTriggered = false
                    true
                }

                else -> false
            }
        }
        overlay.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit

                override fun onViewDetachedFromWindow(view: View) {
                    if (captureButton === view) {
                        captureButton = null
                        onOverlayDetached()
                    }
                }
            },
        )
        try {
            captureButton = overlay
            formFillButton = fillAction
            manager.addView(overlay, layoutParams)
            updateFormAvailability(formAvailable)
        } catch (exception: WindowManager.BadTokenException) {
            Log.e(TAG, "Could not attach the capture overlay.", exception)
            clearStaleReference()
        } catch (exception: IllegalStateException) {
            Log.e(TAG, "Could not attach the capture overlay.", exception)
            clearStaleReference()
        } catch (exception: SecurityException) {
            Log.e(TAG, "Could not attach the capture overlay.", exception)
            clearStaleReference()
        } catch (exception: WindowManager.InvalidDisplayException) {
            Log.e(TAG, "Could not attach the capture overlay to this display.", exception)
            clearStaleReference()
        }
    }

    fun showVortex(imagePost: Boolean) {
        if (vortexView != null) return
        val view = CaptureVortexView(context, imagePost)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
        }
        try {
            windowManager.addView(view, params)
            vortexView = view
        } catch (exception: WindowManager.BadTokenException) {
            Log.e(TAG, "Could not attach the capture animation.", exception)
        } catch (exception: IllegalStateException) {
            Log.e(TAG, "Could not attach the capture animation.", exception)
        } catch (exception: SecurityException) {
            Log.e(TAG, "Could not attach the capture animation.", exception)
        } catch (exception: WindowManager.InvalidDisplayException) {
            Log.e(TAG, "Could not attach the capture animation.", exception)
        }
    }

    fun hideVortex() {
        val view = vortexView ?: return
        vortexView = null
        try {
            windowManager.removeViewImmediate(view)
        } catch (exception: IllegalArgumentException) {
            Log.e(TAG, "Could not remove the capture animation.", exception)
        }
    }

    fun remove() {
        hideVortex()
        val button = captureButton ?: return
        captureButton = null
        formFillButton = null
        try {
            windowManager.removeViewImmediate(button)
        } catch (exception: IllegalArgumentException) {
            Log.e(TAG, "Could not remove the capture overlay.", exception)
        }
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun maxOverlayX(overlay: View): Int =
        (context.resources.displayMetrics.widthPixels - overlay.measuredWidth - dp(8))
            .coerceAtLeast(0)

    private fun minOverlayY(): Int = dp(24)

    private fun maxOverlayY(overlay: View): Int =
        (context.resources.displayMetrics.heightPixels - overlay.measuredHeight - dp(24))
            .coerceAtLeast(minOverlayY())

    private fun saveOverlayPosition(
        overlay: View,
        layoutParams: WindowManager.LayoutParams,
    ) {
        val maxX = maxOverlayX(overlay)
        val minY = minOverlayY()
        val maxY = maxOverlayY(overlay)
        appPreferences.captureFabXFraction =
            if (maxX == 0) 0f else layoutParams.x.toFloat() / maxX
        appPreferences.captureFabYFraction =
            if (maxY == minY) 0f else (layoutParams.y - minY).toFloat() / (maxY - minY)
    }

    companion object {
        private const val TAG = "CaptureOverlay"
    }
}

private class CaptureOverlayLayout(context: Context) : LinearLayout(context) {
    var onOutsideTouch: (() -> Unit)? = null

    init {
        setBackgroundColor(Color.TRANSPARENT)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        return when (event.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> {
                onOutsideTouch?.invoke()
                false
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                true
            }
            else -> super.onTouchEvent(event)
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

private class CaptureActionImageView(context: Context) : AppCompatImageView(context) {
    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
