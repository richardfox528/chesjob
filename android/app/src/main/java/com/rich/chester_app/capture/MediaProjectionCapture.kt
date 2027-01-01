package com.rich.chester_app.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

/**
 * Captures the current screen once through MediaProjection for Android versions
 * that do not expose AccessibilityService.takeScreenshot (Android 8.1-10).
 */
internal suspend fun captureScreenWithMediaProjection(context: Context): Bitmap? {
    val projection = ScreenCapturePermission.obtainProjection(context) ?: return null
    val metrics = context.resources.displayMetrics
    val width = metrics.widthPixels
    val height = metrics.heightPixels
    if (width <= 0 || height <= 0) return null

    val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
    val imageFuture = CompletableDeferred<Image?>()
    val thread = HandlerThread("screen-capture").apply { start() }
    var virtualDisplay: VirtualDisplay? = null
    try {
        val handler = Handler(thread.looper)
        imageReader.setOnImageAvailableListener({ reader ->
            val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            if (!imageFuture.complete(image)) image.close()
        }, handler)
        virtualDisplay = projection.createVirtualDisplay(
            VIRTUAL_DISPLAY_NAME,
            width,
            height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface,
            null,
            handler,
        )
        val image = withTimeoutOrNull(CAPTURE_TIMEOUT_MS.milliseconds) { imageFuture.await() }
            ?: return null
        return image.use { image ->
            withContext(Dispatchers.Default) { image.toBitmap(width, height) }
        }
    } catch (exception: CancellationException) {
        imageFuture.cancel()
        throw exception
    } catch (_: Exception) {
        imageFuture.cancel()
        return null
    } catch (_: UnsatisfiedLinkError) {
        imageFuture.cancel()
        return null
    } finally {
        imageFuture.cancel()
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
            // The virtual display may already have been released.
        }
        try {
            imageReader.close()
        } catch (_: Exception) {
            // The reader may already have been closed.
        }
        thread.quitSafely()
    }
}

private fun Image.toBitmap(targetWidth: Int, targetHeight: Int): Bitmap? {
    val plane = planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val pixelStride = plane.pixelStride
    if (pixelStride <= 0) return null
    val rowStride = plane.rowStride
    val rowPadding = (rowStride - pixelStride * targetWidth).coerceAtLeast(0)
    val paddedWidth = targetWidth + rowPadding / pixelStride
    val bitmap = createBitmap(paddedWidth, targetHeight)
    try {
        buffer.rewind()
        bitmap.copyPixelsFromBuffer(buffer)
        if (paddedWidth == targetWidth) return bitmap
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, targetWidth, targetHeight)
        bitmap.recycle()
        return cropped
    } catch (exception: Exception) {
        bitmap.recycle()
        throw exception
    }
}

private const val VIRTUAL_DISPLAY_NAME = "chester-screen-capture"
private const val CAPTURE_TIMEOUT_MS = 3_000L
