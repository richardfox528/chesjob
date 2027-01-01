package com.rich.chester_app.data

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Size
import org.opencv.geometry.Geometry
import org.opencv.imgproc.CLAHE
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object ImageOcrPreprocessor {
    fun enhance(source: Bitmap): Bitmap {
        val sourceMat = Mat()
        val gray = Mat()
        val enhanced = Mat()
        val blurred = Mat()
        val sharpened = Mat()
        val clahe: CLAHE = Imgproc.createCLAHE(CLAHE_CLIP_LIMIT, Size(8.0, 8.0))
        try {
            Utils.bitmapToMat(source, sourceMat)
            Imgproc.cvtColor(sourceMat, gray, Imgproc.COLOR_RGBA2GRAY)
            clahe.apply(gray, enhanced)
            Imgproc.GaussianBlur(enhanced, blurred, Size(0.0, 0.0), UNSHARP_SIGMA)
            Core.addWeighted(
                enhanced,
                UNSHARP_AMOUNT,
                blurred,
                1.0 - UNSHARP_AMOUNT,
                0.0,
                sharpened,
            )
            return sharpened.toBitmap()
        } finally {
            try {
                clahe.collectGarbage()
            } finally {
                sourceMat.release()
                gray.release()
                enhanced.release()
                blurred.release()
                sharpened.release()
            }
        }
    }

    fun sharpen(source: Bitmap): Bitmap {
        val sourceMat = Mat()
        val blurred = Mat()
        val sharpened = Mat()
        try {
            Utils.bitmapToMat(source, sourceMat)
            Imgproc.GaussianBlur(sourceMat, blurred, Size(0.0, 0.0), SHARPEN_SIGMA)
            Core.addWeighted(
                sourceMat,
                SHARPEN_AMOUNT,
                blurred,
                1.0 - SHARPEN_AMOUNT,
                0.0,
                sharpened,
            )
            return sharpened.toBitmap()
        } finally {
            sourceMat.release()
            blurred.release()
            sharpened.release()
        }
    }

    fun adaptiveThreshold(
        source: Bitmap,
        blockSize: Int = ADAPTIVE_BLOCK_LIMIT,
        constant: Double = ADAPTIVE_THRESHOLD_CONSTANT,
        invert: Boolean = false,
    ): Bitmap {
        val sourceMat = Mat()
        val gray = Mat()
        val binary = Mat()
        try {
            Utils.bitmapToMat(source, sourceMat)
            Imgproc.cvtColor(sourceMat, gray, Imgproc.COLOR_RGBA2GRAY)
            val blockLimit = minOf(blockSize, minOf(gray.rows(), gray.cols()))
            val oddBlock = if (blockLimit % 2 == 0) blockLimit - 1 else blockLimit
            val output = if (oddBlock >= MIN_ADAPTIVE_BLOCK_SIZE) {
                Imgproc.adaptiveThreshold(
                    gray,
                    binary,
                    255.0,
                    Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                    if (invert) Imgproc.THRESH_BINARY_INV else Imgproc.THRESH_BINARY,
                    oddBlock,
                    constant,
                )
                binary
            } else {
                gray
            }
            return output.toBitmap()
        } finally {
            sourceMat.release()
            gray.release()
            binary.release()
        }
    }

    fun medianAdaptiveThreshold(
        source: Bitmap,
        blockSize: Int = 41,
        constant: Double = 7.0,
    ): Bitmap {
        val sourceMat = Mat()
        val gray = Mat()
        val denoised = Mat()
        val binary = Mat()
        try {
            Utils.bitmapToMat(source, sourceMat)
            Imgproc.cvtColor(sourceMat, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.medianBlur(gray, denoised, 3)
            val blockLimit = minOf(blockSize, minOf(denoised.rows(), denoised.cols()))
            val oddBlock = if (blockLimit % 2 == 0) blockLimit - 1 else blockLimit
            if (oddBlock < MIN_ADAPTIVE_BLOCK_SIZE) return gray.toBitmap()
            Imgproc.adaptiveThreshold(
                denoised,
                binary,
                255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY,
                oddBlock,
                constant,
            )
            return binary.toBitmap()
        } finally {
            sourceMat.release()
            gray.release()
            denoised.release()
            binary.release()
        }
    }

    fun otsuThreshold(source: Bitmap): Bitmap {
        val sourceMat = Mat()
        val gray = Mat()
        val binary = Mat()
        try {
            Utils.bitmapToMat(source, sourceMat)
            Imgproc.cvtColor(sourceMat, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.threshold(
                gray,
                binary,
                0.0,
                255.0,
                Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU,
            )
            return binary.toBitmap()
        } finally {
            sourceMat.release()
            gray.release()
            binary.release()
        }
    }

    fun detectTextRegions(source: Bitmap): List<Rect> {
        val sourceMat = Mat()
        val gray = Mat()
        val enhanced = Mat()
        val blurred = Mat()
        val gradient = Mat()
        val edges = Mat()
        val merged = Mat()
        val hierarchy = Mat()
        val contours = ArrayList<MatOfPoint>()
        val clahe: CLAHE = Imgproc.createCLAHE(CLAHE_CLIP_LIMIT, Size(8.0, 8.0))
        try {
            Utils.bitmapToMat(source, sourceMat)
            Imgproc.cvtColor(sourceMat, gray, Imgproc.COLOR_RGBA2GRAY)
            clahe.apply(gray, enhanced)
            Imgproc.GaussianBlur(enhanced, blurred, Size(3.0, 3.0), 0.0)
            val gradientKernel = Imgproc.getStructuringElement(
                Imgproc.MORPH_RECT,
                Size(3.0, 3.0),
            )
            try {
                Imgproc.morphologyEx(
                    blurred,
                    gradient,
                    Imgproc.MORPH_GRADIENT,
                    gradientKernel,
                )
            } finally {
                gradientKernel.release()
            }
            Imgproc.threshold(
                gradient,
                edges,
                0.0,
                255.0,
                Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU,
            )
            val horizontalKernelWidth = max(14, source.width / 36).toDouble()
            val wordKernel = Imgproc.getStructuringElement(
                Imgproc.MORPH_RECT,
                Size(horizontalKernelWidth, 4.0),
            )
            try {
                Imgproc.morphologyEx(
                    edges,
                    merged,
                    Imgproc.MORPH_CLOSE,
                    wordKernel,
                )
            } finally {
                wordKernel.release()
            }
            Imgproc.findContours(
                merged,
                contours,
                hierarchy,
                Imgproc.RETR_EXTERNAL,
                Imgproc.CHAIN_APPROX_SIMPLE,
            )
            val minWidth = max(24, (source.width * 0.04).toInt())
            val minHeight = max(10, (source.height * 0.006).toInt())
            val lineRects = mutableListOf<Rect>()
            for (contour in contours) {
                val bounds = Geometry.boundingRect(contour)
                if (
                    bounds.width >= minWidth &&
                    bounds.height >= minHeight &&
                    bounds.height <= (source.height * 0.45f).toInt() &&
                    bounds.width <= (source.width * 0.98f).toInt()
                ) {
                    lineRects += Rect(
                        bounds.x,
                        bounds.y,
                        bounds.x + bounds.width,
                        bounds.y + bounds.height,
                    )
                }
            }
            return groupTextLines(lineRects, source.width, source.height)
        } finally {
            try {
                clahe.collectGarbage()
            } finally {
                for (contour in contours) {
                    if (!contour.empty()) contour.release()
                }
                sourceMat.release()
                gray.release()
                enhanced.release()
                blurred.release()
                gradient.release()
                edges.release()
                merged.release()
                hierarchy.release()
            }
        }
    }

    private fun groupTextLines(
        lineRects: List<Rect>,
        width: Int,
        height: Int,
    ): List<Rect> {
        if (lineRects.isEmpty()) return emptyList()
        val groups = mutableListOf<Rect>()
        val sorted = lineRects.sortedWith(compareBy({ it.top }, { it.left }))
        val verticalGapLimit = max(20, height / 70)
        for (line in sorted) {
            val last = groups.lastOrNull()
            val overlapsHorizontally = last != null &&
                line.left <= last.right + width / 12 &&
                line.right >= last.left - width / 12
            val closeVertically = last != null &&
                line.top <= last.bottom + verticalGapLimit
            if (last != null && overlapsHorizontally && closeVertically) {
                last.union(line)
            } else {
                groups += Rect(line)
            }
        }
        val padded = groups
            .map { group ->
                val paddingX = max(8, width / 80)
                val paddingY = max(6, height / 180)
                Rect(
                    (group.left - paddingX).coerceAtLeast(0),
                    (group.top - paddingY).coerceAtLeast(0),
                    (group.right + paddingX).coerceAtMost(width),
                    (group.bottom + paddingY).coerceAtMost(height),
                )
            }
            .filter {
                it.width() >= (width * 0.08f).toInt() &&
                    it.height() >= (height * 0.01f).toInt()
            }
            .sortedWith(compareBy({ it.top }, { it.left }))
        if (padded.size <= MAX_DETECTED_REGIONS) return padded
        val chunkSize = (padded.size + MAX_DETECTED_REGIONS - 1) / MAX_DETECTED_REGIONS
        return padded.chunked(chunkSize).map { chunk ->
            Rect(
                chunk.minOf { it.left },
                chunk.minOf { it.top },
                chunk.maxOf { it.right },
                chunk.maxOf { it.bottom },
            )
        }
    }

    fun createRegion(
        source: Bitmap,
        bounds: Rect,
        targetWidth: Int,
        maxUpscale: Double,
        maxDimension: Int,
    ): Bitmap {
        val left = bounds.left.coerceIn(0, source.width - 1)
        val top = bounds.top.coerceIn(0, source.height - 1)
        val right = bounds.right.coerceIn(left + 1, source.width)
        val bottom = bounds.bottom.coerceIn(top + 1, source.height)
        val crop = Bitmap.createBitmap(source, left, top, right - left, bottom - top)
        val widthFactor = targetWidth.toDouble() / crop.width.coerceAtLeast(1)
        val dimensionFactor = maxDimension.toDouble() /
            max(crop.width, crop.height).coerceAtLeast(1)
        val factor = min(maxUpscale, min(widthFactor, dimensionFactor))
            .coerceAtLeast(1.0)
        if (factor <= 1.05) return crop
        return try {
            resize(crop, factor).also { upscaled ->
                if (upscaled !== crop) crop.recycle()
            }
        } catch (exception: Exception) {
            crop.recycle()
            throw exception
        }
    }

    fun upscaleIfSmall(source: Bitmap, targetDimension: Int, maxUpscale: Double): Bitmap {
        val largest = max(source.width, source.height)
        if (largest >= targetDimension) return source
        val factor = min(maxUpscale, targetDimension.toDouble() / largest.coerceAtLeast(1))
        if (factor <= 1.05) return source
        return resize(source, factor)
    }

    private fun resize(source: Bitmap, factor: Double): Bitmap {
        val width = (source.width * factor).roundToInt().coerceAtLeast(1)
        val height = (source.height * factor).roundToInt().coerceAtLeast(1)
        val sourceMat = Mat()
        val resized = Mat()
        try {
            Utils.bitmapToMat(source, sourceMat)
            Imgproc.resize(
                sourceMat,
                resized,
                Size(width.toDouble(), height.toDouble()),
                0.0,
                0.0,
                Imgproc.INTER_CUBIC,
            )
            return resized.toBitmap()
        } finally {
            sourceMat.release()
            resized.release()
        }
    }

    private fun Mat.toBitmap(): Bitmap {
        val output = createBitmap(cols(), rows())
        try {
            Utils.matToBitmap(this, output)
        } catch (exception: Exception) {
            output.recycle()
            throw exception
        }
        return output
    }

    private const val CLAHE_CLIP_LIMIT = 2.0
    private const val UNSHARP_SIGMA = 2.2
    private const val UNSHARP_AMOUNT = 1.55
    private const val SHARPEN_SIGMA = 3.2
    private const val SHARPEN_AMOUNT = 2.0
    private const val ADAPTIVE_BLOCK_LIMIT = 51
    private const val MIN_ADAPTIVE_BLOCK_SIZE = 3
    private const val ADAPTIVE_THRESHOLD_CONSTANT = 8.0
    private const val MAX_DETECTED_REGIONS = 24
}
