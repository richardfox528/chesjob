package com.rich.chester_app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ImageTextRecognitionResult(
    val text: String,
    val enhancementWarning: Boolean,
)

class ImageTextRecognizer(context: Context) {
    private val applicationContext = context.applicationContext

    suspend fun recognize(uri: Uri): ImageTextRecognitionResult {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return recognizer.use { client ->
            val originalImage = withContext(Dispatchers.IO) {
                InputImage.fromFilePath(applicationContext, uri)
            }
            recognizeInternal(
                recognizer = client,
                initialImage = originalImage,
                recycleSource = true,
                decodeSource = {
                    withContext(Dispatchers.IO) {
                        ImageBitmapDecoder.decodeUprightBitmap(applicationContext, uri)
                    }
                },
            )
        }
    }

    suspend fun recognize(bitmap: Bitmap): ImageTextRecognitionResult {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return recognizer.use { client ->
            recognizeInternal(
                recognizer = client,
                initialImage = InputImage.fromBitmap(bitmap, 0),
                recycleSource = false,
                decodeSource = { bitmap },
            )
        }
    }

    private suspend fun recognizeInternal(
        recognizer: TextRecognizer,
        initialImage: InputImage,
        recycleSource: Boolean,
        decodeSource: suspend () -> Bitmap,
    ): ImageTextRecognitionResult {
        val candidates = mutableListOf(
            recognizer.process(initialImage).awaitResult().toCandidate(),
        )
        var enhancementWarning = false

        try {
            withContext(Dispatchers.Default) { OpenCvRuntime.ensureLoaded() }
            val sourceBitmap = decodeSource()
            var preparedBase = sourceBitmap
            var enhancedBase: Bitmap? = null
            try {
                preparedBase = withContext(Dispatchers.Default) {
                    ImageOcrPreprocessor.upscaleIfSmall(
                        sourceBitmap,
                        FULL_TARGET_DIMENSION,
                        MAX_FULL_UPSCALE,
                    )
                }
                if (preparedBase !== sourceBitmap) {
                    candidates += recognizeBitmap(recognizer, preparedBase)
                }

                val sharpened = withContext(Dispatchers.Default) {
                    ImageOcrPreprocessor.sharpen(preparedBase)
                }
                try {
                    candidates += recognizeBitmap(recognizer, sharpened)
                } finally {
                    sharpened.recycle()
                }

                val enhanced = withContext(Dispatchers.Default) {
                    ImageOcrPreprocessor.enhance(preparedBase)
                }
                enhancedBase = enhanced
                candidates += recognizeBitmap(recognizer, enhanced)

                val adaptive = withContext(Dispatchers.Default) {
                    ImageOcrPreprocessor.adaptiveThreshold(enhanced)
                }
                try {
                    candidates += recognizeBitmap(recognizer, adaptive)
                } finally {
                    adaptive.recycle()
                }

                val filteredThreshold = withContext(Dispatchers.Default) {
                    ImageOcrPreprocessor.medianAdaptiveThreshold(enhanced)
                }
                try {
                    candidates += recognizeBitmap(recognizer, filteredThreshold)
                } finally {
                    filteredThreshold.recycle()
                }

                val invertedThreshold = withContext(Dispatchers.Default) {
                    ImageOcrPreprocessor.adaptiveThreshold(enhanced, invert = true)
                }
                try {
                    candidates += recognizeBitmap(recognizer, invertedThreshold)
                } finally {
                    invertedThreshold.recycle()
                }

                val otsu = withContext(Dispatchers.Default) {
                    ImageOcrPreprocessor.otsuThreshold(enhanced)
                }
                try {
                    candidates += recognizeBitmap(recognizer, otsu)
                } finally {
                    otsu.recycle()
                }

                if (shouldRunDetailedPasses(candidates)) {
                    val regionCandidates = recognizeRegions(
                        recognizer = recognizer,
                        source = enhanced,
                        regions = bandBounds(enhanced.width, enhanced.height) +
                            tileBounds(enhanced.width, enhanced.height),
                    )
                    candidates += regionCandidates
                    if (regionCandidates.isNotEmpty()) {
                        candidates += mergeTileCandidates(regionCandidates)
                    }
                    var detectedTextCandidates = recognizeDetectedTextRegions(
                        recognizer,
                        enhanced,
                    )
                    if (detectedTextCandidates.isEmpty()) {
                        detectedTextCandidates = recognizeDetectedTextRegions(
                            recognizer,
                            preparedBase,
                        )
                    }
                    candidates += detectedTextCandidates
                    if (detectedTextCandidates.isNotEmpty()) {
                        candidates += mergeOrderedCandidates(detectedTextCandidates)
                    }
                }
                if (candidates.none { extractPublishedEmail(it.text) != null }) {
                    candidates += recognizeEmailFocusBand(recognizer, enhanced)
                }
            } finally {
                enhancedBase?.recycle()
                if (preparedBase !== sourceBitmap) preparedBase.recycle()
                if (recycleSource) sourceBitmap.recycle()
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            enhancementWarning = true
        } catch (_: UnsatisfiedLinkError) {
            enhancementWarning = true
        }

        val bestCandidate = candidates.maxBy { it.score }
        return ImageTextRecognitionResult(
            text = bestCandidate.text.take(MAX_CAPTURE_TEXT_LENGTH),
            enhancementWarning = enhancementWarning,
        )
    }

    private suspend fun recognizeBitmap(
        recognizer: TextRecognizer,
        bitmap: Bitmap,
    ): RecognitionCandidate =
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .awaitResult()
            .toCandidate()

    private suspend fun recognizeRegions(
        recognizer: TextRecognizer,
        source: Bitmap,
        regions: List<Rect>,
    ): List<RecognitionCandidate> {
        val candidates = mutableListOf<RecognitionCandidate>()
        for (bounds in regions) {
            var tile: Bitmap? = null
            try {
                val currentTile = withContext(Dispatchers.Default) {
                    ImageOcrPreprocessor.createRegion(
                        source = source,
                        bounds = bounds,
                        targetWidth = REGION_TARGET_WIDTH,
                        maxUpscale = REGION_MAX_UPSCALE,
                        maxDimension = REGION_MAX_DIMENSION,
                    )
                }
                tile = currentTile
                candidates += recognizeBitmap(recognizer, currentTile)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // Continue with the remaining regions.
            } finally {
                tile?.recycle()
            }
        }
        return candidates
    }

    private suspend fun recognizeDetectedTextRegions(
        recognizer: TextRecognizer,
        source: Bitmap,
    ): List<RecognitionCandidate> {
        val regions = withContext(Dispatchers.Default) {
            ImageOcrPreprocessor.detectTextRegions(source)
        }
        if (regions.isEmpty()) return emptyList()
        return recognizeRegions(
            recognizer = recognizer,
            source = source,
            regions = regions,
        )
    }

    private suspend fun recognizeEmailFocusBand(
        recognizer: TextRecognizer,
        source: Bitmap,
    ): List<RecognitionCandidate> {
        val top = (source.height * (1f - EMAIL_FOCUS_HEIGHT_RATIO))
            .toInt()
            .coerceIn(0, source.height - 1)
        val bounds = Rect(0, top, source.width, source.height)
        val band = withContext(Dispatchers.Default) {
            ImageOcrPreprocessor.createRegion(
                source = source,
                bounds = bounds,
                targetWidth = REGION_TARGET_WIDTH,
                maxUpscale = REGION_MAX_UPSCALE,
                maxDimension = REGION_MAX_DIMENSION,
            )
        }
        val candidates = mutableListOf<RecognitionCandidate>()
        try {
            candidates += recognizeBitmap(recognizer, band)
            val threshold = withContext(Dispatchers.Default) {
                ImageOcrPreprocessor.adaptiveThreshold(band, blockSize = 35, constant = 6.0)
            }
            try {
                candidates += recognizeBitmap(recognizer, threshold)
            } finally {
                threshold.recycle()
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            // Keep whatever candidate the band pass produced.
        } finally {
            band.recycle()
        }
        return candidates
    }

    private fun shouldRunDetailedPasses(
        candidates: List<RecognitionCandidate>,
    ): Boolean {
        if (candidates.none { extractPublishedEmail(it.text) != null }) return true
        val best = candidates.maxBy { it.score }
        return best.meanConfidence?.let { it < TILE_RETRY_CONFIDENCE_THRESHOLD } == true ||
            best.lineCount < TILE_MIN_LINE_COUNT ||
            best.text.count(Char::isLetterOrDigit) < TILE_MIN_TEXT_CHARACTERS
    }

    private fun tileBounds(width: Int, height: Int): List<Rect> {
        val middleX = width / 2
        val middleY = height / 2
        val overlapX = (width * TILE_OVERLAP_RATIO).toInt().coerceAtLeast(1)
        val overlapY = (height * TILE_OVERLAP_RATIO).toInt().coerceAtLeast(1)
        val top = minOf(height, middleY + overlapY)
        val bottom = maxOf(0, middleY - overlapY)
        val left = minOf(width, middleX + overlapX)
        val right = maxOf(0, middleX - overlapX)
        return listOf(
            Rect(0, 0, left, top),
            Rect(right, 0, width, top),
            Rect(0, bottom, left, height),
            Rect(right, bottom, width, height),
        )
    }

    private fun bandBounds(width: Int, height: Int): List<Rect> {
        val third = height / 3
        val overlap = (height * BAND_OVERLAP_RATIO).toInt().coerceAtLeast(12)
        return listOf(
            Rect(0, 0, width, minOf(height, third + overlap)),
            Rect(0, maxOf(0, third - overlap), width, minOf(height, 2 * third + overlap)),
            Rect(0, maxOf(0, 2 * third - overlap), width, height),
        )
    }

    private fun mergeTileLines(texts: List<String>): String {
        val seen = mutableSetOf<String>()
        return buildList {
            texts.forEach { text ->
                text.lineSequence().forEach { rawLine ->
                    val line = rawLine.trim()
                    val key = line.lowercase().filter(Char::isLetterOrDigit)
                    if (key.length >= MIN_DEDUPLICATION_KEY_LENGTH && seen.add(key)) {
                        add(line)
                    }
                }
            }
        }.joinToString("\n")
    }

    private fun mergeTileCandidates(
        candidates: List<RecognitionCandidate>,
    ): RecognitionCandidate {
        val prioritized = candidates.sortedByDescending {
            it.emailConfidence ?: it.meanConfidence ?: 0f
        }
        return combineCandidates(prioritized)
    }

    private fun mergeOrderedCandidates(
        candidates: List<RecognitionCandidate>,
    ): RecognitionCandidate = combineCandidates(candidates)

    private fun combineCandidates(
        candidates: List<RecognitionCandidate>,
    ): RecognitionCandidate {
        val text = mergeTileLines(candidates.map { it.text })
        val confidenceValues = candidates.mapNotNull { it.meanConfidence }
        val meanConfidence = confidenceValues
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()
        val emailConfidence = candidates.mapNotNull { it.emailConfidence }.maxOrNull()
        return scoreText(
            text = text,
            lineCount = text.lineSequence().count { it.isNotBlank() },
            meanConfidence = meanConfidence,
            emailConfidence = emailConfidence,
        )
    }

    private fun Text.toCandidate(): RecognitionCandidate {
        val lines = textBlocks.flatMap { block -> block.lines }
        val availableConfidence = lines.mapNotNull { line ->
            line.confidence.takeIf { it > 0f }
        }
        val emailConfidence = lines
            .filter { line -> line.text.contains('@') }
            .mapNotNull { line -> line.confidence.takeIf { it > 0f } }
            .maxOrNull()
        val meanConfidence = availableConfidence
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()
        return scoreText(
            text = text,
            lineCount = lines.size,
            meanConfidence = meanConfidence,
            emailConfidence = emailConfidence,
        )
    }

    private fun scoreText(
        text: String,
        lineCount: Int,
        meanConfidence: Float? = null,
        emailConfidence: Float? = null,
    ): RecognitionCandidate {
        val normalized = text.trim().take(MAX_CAPTURE_TEXT_LENGTH)
        val alphanumericCount = normalized.count(Char::isLetterOrDigit)
        val wordCount = WORD_PATTERN.findAll(normalized).count()
        val punctuationCount = normalized.count {
            !it.isLetterOrDigit() && !it.isWhitespace()
        }
        val contentScore = alphanumericCount +
            wordCount * WORD_SCORE_WEIGHT +
            lineCount * LINE_SCORE_WEIGHT -
            punctuationCount * PUNCTUATION_PENALTY
        val confidence = when {
            meanConfidence != null && emailConfidence != null ->
                meanConfidence * GENERAL_CONFIDENCE_WEIGHT +
                    emailConfidence * EMAIL_CONFIDENCE_WEIGHT
            emailConfidence != null -> emailConfidence
            else -> meanConfidence
        }
        val confidenceFactor = confidence?.let {
            MIN_CONFIDENCE_SCORE_FACTOR +
                it.coerceIn(0f, 1f) * (1f - MIN_CONFIDENCE_SCORE_FACTOR)
        } ?: 1f
        val emailBonus = if (extractPublishedEmail(normalized) != null) {
            EMAIL_FOUND_SCORE_BONUS
        } else {
            0
        }
        val score = (contentScore * confidenceFactor).toInt() + emailBonus
        return RecognitionCandidate(
            text = normalized,
            score = score,
            lineCount = lineCount,
            meanConfidence = meanConfidence,
            emailConfidence = emailConfidence,
        )
    }

    private data class RecognitionCandidate(
        val text: String,
        val score: Int,
        val lineCount: Int,
        val meanConfidence: Float?,
        val emailConfidence: Float?,
    )

    companion object {
        private const val MAX_CAPTURE_TEXT_LENGTH = 20_000
        private const val FULL_TARGET_DIMENSION = 2_400
        private const val MAX_FULL_UPSCALE = 4.0
        private const val REGION_TARGET_WIDTH = 1_800
        private const val REGION_MAX_UPSCALE = 4.0
        private const val REGION_MAX_DIMENSION = 3_200
        private const val TILE_MIN_LINE_COUNT = 8
        private const val TILE_MIN_TEXT_CHARACTERS = 220
        private const val TILE_OVERLAP_RATIO = 0.08
        private const val BAND_OVERLAP_RATIO = 0.12
        private const val TILE_RETRY_CONFIDENCE_THRESHOLD = 0.82f
        private const val EMAIL_FOCUS_HEIGHT_RATIO = 0.48f
        private const val EMAIL_FOUND_SCORE_BONUS = 1_000_000
        private const val MIN_DEDUPLICATION_KEY_LENGTH = 2
        private const val MIN_CONFIDENCE_SCORE_FACTOR = 0.65f
        private const val GENERAL_CONFIDENCE_WEIGHT = 0.35f
        private const val EMAIL_CONFIDENCE_WEIGHT = 0.65f
        private const val WORD_SCORE_WEIGHT = 3
        private const val LINE_SCORE_WEIGHT = 5
        private const val PUNCTUATION_PENALTY = 2
        private val WORD_PATTERN = Regex("""[\p{L}\p{N}]{2,}""")
    }
}
