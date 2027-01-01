package com.rich.chester_app.capture

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import androidx.annotation.RequiresApi
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

internal suspend fun AccessibilityService.captureScreenBitmap(): Bitmap? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        captureWithAccessibilityApi()
    } else {
        captureScreenWithMediaProjection(this)
    }

@RequiresApi(Build.VERSION_CODES.R)
private suspend fun AccessibilityService.captureWithAccessibilityApi(): Bitmap? =
    suspendCancellableCoroutine { continuation ->
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    val hardwareBuffer = screenshot.hardwareBuffer
                    val bitmap = hardwareBuffer.use { buffer ->
                        Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                            ?.copy(Bitmap.Config.ARGB_8888, false)
                    }
                    if (continuation.isActive) {
                        continuation.resume(bitmap)
                    } else {
                        bitmap?.recycle()
                    }
                }

                override fun onFailure(errorCode: Int) {
                    if (continuation.isActive) continuation.resume(null)
                }
            },
        )
    }
