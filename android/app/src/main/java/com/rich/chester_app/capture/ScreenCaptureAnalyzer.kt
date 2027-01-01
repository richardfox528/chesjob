package com.rich.chester_app.capture

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.DisplayMetrics
import com.rich.chester_app.data.CaptureTextExtractor
import com.rich.chester_app.data.ImageTextRecognizer
import com.rich.chester_app.data.containsPublishedEmail

internal class ScreenCaptureAnalyzer(
    private val imageTextRecognizer: ImageTextRecognizer,
) {
    suspend fun analyze(
        screenshot: Bitmap,
        imageBounds: List<Rect>,
        metrics: DisplayMetrics,
    ): String {
        val crops = imageBounds
            .sortedByDescending { it.width().toLong() * it.height().toLong() }
            .take(MAX_SCREEN_CROPS)
            .mapNotNull { bounds -> cropCaptureImage(screenshot, bounds, metrics) }
            .filter { it !== screenshot }

        var bestText = ""
        try {
            for (candidate in crops) {
                val text = recognizeCandidate(candidate)
                if (text.isNotBlank()) {
                    bestText = chooseBestText(bestText, text)
                }
                if (bestText.isNotBlank() && containsPublishedEmail(bestText)) {
                    return bestText
                }
            }
            val fullText = recognizeCandidate(screenshot)
            if (fullText.isNotBlank()) {
                bestText = chooseBestText(bestText, fullText)
            }
            return bestText
        } finally {
            for (crop in crops) crop.recycle()
        }
    }

    private suspend fun recognizeCandidate(bitmap: Bitmap): String =
        CaptureTextExtractor
            .extractPostText(imageTextRecognizer.recognize(bitmap).text)
            .take(MAX_TEXT_LENGTH)

    private fun cropCaptureImage(
        screenshot: Bitmap,
        bounds: Rect,
        metrics: DisplayMetrics,
    ): Bitmap? {
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) return null
        val scaleX = screenshot.width.toFloat() / metrics.widthPixels
        val scaleY = screenshot.height.toFloat() / metrics.heightPixels
        val left = (bounds.left * scaleX).toInt().coerceIn(0, screenshot.width - 1)
        val top = (bounds.top * scaleY).toInt().coerceIn(0, screenshot.height - 1)
        val right = (bounds.right * scaleX).toInt().coerceIn(left + 1, screenshot.width)
        val bottom = (bounds.bottom * scaleY).toInt().coerceIn(top + 1, screenshot.height)
        val width = right - left
        val height = bottom - top
        val areaRatio = (width.toDouble() * height) /
            (screenshot.width.toDouble() * screenshot.height)
        if (
            width < metrics.widthPixels * 0.30f ||
            height < metrics.heightPixels * 0.08f ||
            areaRatio > 0.94
        ) {
            return null
        }
        return Bitmap.createBitmap(screenshot, left, top, width, height)
    }

    companion object {
        fun chooseBestText(first: String, second: String): String {
            if (first.isBlank()) return second
            if (second.isBlank()) return first
            val firstHasEmail = containsPublishedEmail(first)
            val secondHasEmail = containsPublishedEmail(second)
            return when {
                secondHasEmail && !firstHasEmail -> second
                firstHasEmail && !secondHasEmail -> first
                second.length >= first.length * 1.25 -> second
                first.length >= second.length * 1.25 -> first
                second.count(Char::isLetterOrDigit) > first.count(Char::isLetterOrDigit) -> second
                else -> first
            }
        }

        private const val MAX_SCREEN_CROPS = 3
        private const val MAX_TEXT_LENGTH = 20_000
    }
}
