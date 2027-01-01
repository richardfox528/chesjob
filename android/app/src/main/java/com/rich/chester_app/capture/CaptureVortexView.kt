package com.rich.chester_app.capture

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.View
import android.view.animation.LinearInterpolator
import com.rich.chester_app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal class CaptureVortexView @JvmOverloads constructor(
    context: Context,
    imagePost: Boolean = false,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.rgb(184, 196, 255)
    }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 255, 255)
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            14f,
            resources.displayMetrics,
        )
    }
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(23, 27, 44)
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        color = Color.argb(130, 184, 196, 255)
    }
    private val cardRect = RectF()
    private val label = context.getString(
        if (imagePost) {
            R.string.capture_vortex_reading_image
        } else {
            R.string.capture_vortex_extracting
        },
    )
    private val glyphs = listOf("Aa", "@", "CV", "#", "≡")
    private var phase = 0f

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1300L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { animation ->
            phase = animation.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f - dp(12f)
        val halfWidth = dp(130f)
        val halfHeight = dp(104f)
        cardRect.set(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight)
        canvas.drawRoundRect(
            cardRect,
            dp(28f),
            dp(28f),
            cardPaint,
        )
        canvas.drawRoundRect(
            cardRect,
            dp(28f),
            dp(28f),
            borderPaint,
        )

        val vortexCenterY = cy - dp(12f)
        val maxRadius = dp(62f)
        for (ring in 0 until 4) {
            val radius = maxRadius - ring * dp(11f)
            val sweep = 175f - ring * 20f
            val start = phase * 360f + ring * 82f
            arcPaint.strokeWidth = dp(3.2f - ring * 0.35f)
            arcPaint.alpha = 230 - ring * 34
            canvas.drawArc(
                cx - radius,
                vortexCenterY - radius,
                cx + radius,
                vortexCenterY + radius,
                start,
                sweep,
                false,
                arcPaint,
            )
        }

        glyphs.forEachIndexed { index, glyph ->
            val progress = (phase + index * 0.2f) % 1f
            val angle = (phase * 520f + index * 73f) * (PI / 180.0)
            val radius = maxRadius * (1.05f - progress * 0.86f)
            val x = cx + (cos(angle) * radius).toFloat()
            val y = vortexCenterY + (sin(angle) * radius * 0.72f).toFloat()
            glyphPaint.alpha = (155 + progress * 100).toInt().coerceIn(155, 255)
            glyphPaint.textSize = dp(13f + progress * 5f)
            canvas.drawText(glyph, x, y, glyphPaint)
        }

        canvas.drawText(label, cx, cy + halfHeight - dp(24f), labelPaint)
    }

    private fun dp(value: Float): Float = value * density
}
