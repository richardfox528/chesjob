package com.rich.chester_app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import com.rich.chester_app.data.PdfSecurityValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal const val PDF_PREVIEW_WIDTH_PX = 360
internal const val PDF_VIEWER_WIDTH_PX = 1240
private const val MAX_RENDER_HEIGHT_PX = 2400

internal data class PdfPreviewData(
    val pageCount: Int,
    val thumbnail: Bitmap,
)

internal data class RenderedPdfPage(
    val pageCount: Int,
    val bitmap: Bitmap,
)

internal suspend fun loadValidatedPdfBytes(
    context: Context,
    source: PdfSource,
): ByteArray? {
    val bytes = try {
        source.loadBytes(context)
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        return null
    } ?: return null
    return try {
        PdfSecurityValidator.validate(bytes)
        bytes
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        null
    }
}

internal suspend fun renderPdfPreview(
    context: Context,
    bytes: ByteArray,
    widthPx: Int,
): PdfPreviewData? = withContext(Dispatchers.IO) {
    val tempFile = createTempPdf(context, bytes) ?: return@withContext null
    try {
        val descriptor = ParcelFileDescriptor.open(
            tempFile,
            ParcelFileDescriptor.MODE_READ_ONLY,
        )
        descriptor.use { descriptor ->
            val renderer = PdfRenderer(descriptor)
            renderer.use { renderer ->
                if (renderer.pageCount <= 0) return@withContext null
                val page = renderer.openPage(0)
                page.use { page ->
                    val bitmap = renderPageBitmap(page, widthPx) ?: return@withContext null
                    PdfPreviewData(pageCount = renderer.pageCount, thumbnail = bitmap)
                }
            }
        }
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        null
    } finally {
        tempFile.delete()
    }
}

internal suspend fun renderPdfPageBitmap(
    context: Context,
    bytes: ByteArray,
    pageIndex: Int,
    widthPx: Int = PDF_VIEWER_WIDTH_PX,
): RenderedPdfPage? = withContext(Dispatchers.IO) {
    val tempFile = createTempPdf(context, bytes) ?: return@withContext null
    try {
        val descriptor = ParcelFileDescriptor.open(
            tempFile,
            ParcelFileDescriptor.MODE_READ_ONLY,
        )
        descriptor.use { descriptor ->
            val renderer = PdfRenderer(descriptor)
            renderer.use { renderer ->
                val pageCount = renderer.pageCount
                if (pageIndex !in 0 until pageCount) return@withContext null
                val page = renderer.openPage(pageIndex)
                page.use { page ->
                    val bitmap = renderPageBitmap(page, widthPx) ?: return@withContext null
                    RenderedPdfPage(pageCount = pageCount, bitmap = bitmap)
                }
            }
        }
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        null
    } finally {
        tempFile.delete()
    }
}

private fun createTempPdf(context: Context, bytes: ByteArray): File? = try {
    File.createTempFile("cv-pdf-", ".pdf", context.cacheDir).apply {
        writeBytes(bytes)
    }
} catch (_: Exception) {
    null
}

private fun renderPageBitmap(page: PdfRenderer.Page, widthPx: Int): Bitmap? {
    if (page.width <= 0 || page.height <= 0) return null
    val heightPx = (widthPx.toFloat() * page.height / page.width)
        .toInt()
        .coerceIn(1, MAX_RENDER_HEIGHT_PX)
    val bitmap = createBitmap(widthPx, heightPx)
    bitmap.eraseColor(Color.WHITE)
    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
    return bitmap
}
