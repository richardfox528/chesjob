package com.rich.chester_app.data

import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.core.graphics.createBitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Extracts a short text excerpt from only the first page of a PDF using
 * Android's PdfRenderer and on-device ML Kit text recognition. The limited
 * excerpt is enough for the backend to detect the CV language and build
 * metadata without reading or sending the whole CV.
 */
object CvExcerptExtractor {
    const val MAX_EXCERPT_CHARS = 2000
    const val MAX_FORM_CV_CHARS = 6000
    const val FORM_CV_MAX_PAGES = 4
    private const val PAGE_WIDTH_PX = 1240
    private const val MIN_PAGE_HEIGHT_PX = 400
    private const val MAX_PAGE_HEIGHT_PX = 2400

    suspend fun extractExcerpt(context: Context, uri: Uri): String {
        val text = try {
            extractText(context, uri, maxPages = 1, maxChars = MAX_EXCERPT_CHARS)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            ""
        }
        return text.trim().take(MAX_EXCERPT_CHARS)
    }

    suspend fun extractFormText(context: Context, uri: Uri): String {
        val text = try {
            extractText(
                context = context,
                uri = uri,
                maxPages = FORM_CV_MAX_PAGES,
                maxChars = MAX_FORM_CV_CHARS,
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            ""
        }
        return text.trim().take(MAX_FORM_CV_CHARS)
    }

    private suspend fun extractText(
        context: Context,
        uri: Uri,
        maxPages: Int,
        maxChars: Int,
    ): String = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val descriptor = resolver.openFileDescriptor(uri, "r")
            ?: return@withContext ""
        descriptor.use { descriptor ->
            val renderer = PdfRenderer(descriptor)
            renderer.use { renderer ->
                if (renderer.pageCount <= 0) return@withContext ""
                val recognizer = TextRecognition.getClient(
                    TextRecognizerOptions.DEFAULT_OPTIONS,
                )
                recognizer.use { recognizer ->
                    val collected = StringBuilder()
                    val pages = minOf(renderer.pageCount, maxPages)
                    for (pageIndex in 0 until pages) {
                        if (collected.length >= maxChars) break
                        val page = renderer.openPage(pageIndex)
                        val pageText = page.use { page ->
                            if (page.width <= 0 || page.height <= 0) {
                                ""
                            } else {
                                renderPage(recognizer, page)
                            }
                        }
                        if (pageText.isNotBlank()) {
                            if (collected.isNotEmpty()) collected.append('\n')
                            collected.append(pageText)
                        }
                    }
                    collected.toString().trim().take(maxChars)
                }
            }
        }
    }

    private suspend fun renderPage(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        page: PdfRenderer.Page,
    ): String {
        val width = PAGE_WIDTH_PX
        val height = (
            width.toFloat() * page.height / page.width
            ).toInt().coerceIn(
            MIN_PAGE_HEIGHT_PX,
            MAX_PAGE_HEIGHT_PX,
        )
        val bitmap = createBitmap(width, height)
        return try {
            bitmap.eraseColor(Color.WHITE)
            page.render(
                bitmap,
                null,
                null,
                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
            )
            recognizer
                .process(InputImage.fromBitmap(bitmap, 0))
                .awaitResult()
                .text
                .trim()
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun <T> Task<T>.awaitResult(): T =
        suspendCancellableCoroutine { continuation ->
            addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result)
            }.addOnFailureListener { exception ->
                if (continuation.isActive) continuation.resumeWithException(exception)
            }.addOnCanceledListener {
                if (continuation.isActive) {
                    continuation.cancel(CancellationException("CV excerpt extraction was canceled."))
                }
            }
        }
}
