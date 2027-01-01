package com.rich.chester_app.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper

/**
 * Keeps the in-process MediaProjection consent granted from the app screen and
 * reuses the resulting projection for on-demand capture on Android 8.1-10.
 */
internal object ScreenCapturePermission {
    private var resultCode = Activity.RESULT_CANCELED
    private var resultData: Intent? = null
    private var projection: MediaProjection? = null

    @Synchronized
    fun hasPermission(): Boolean =
        resultCode == Activity.RESULT_OK && resultData != null

    @Synchronized
    fun update(resultCode: Int, data: Intent?) {
        stopProjectionLocked()
        if (resultCode == Activity.RESULT_OK && data != null) {
            this.resultCode = resultCode
            resultData = Intent(data)
        } else {
            this.resultCode = Activity.RESULT_CANCELED
            resultData = null
        }
    }

    @Synchronized
    fun obtainProjection(context: Context): MediaProjection? {
        projection?.let { return it }
        val data = resultData ?: return null
        if (resultCode != Activity.RESULT_OK) return null
        val manager = context.getSystemService(MediaProjectionManager::class.java)
            ?: return null
        val created = try {
            manager.getMediaProjection(resultCode, Intent(data))
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalStateException) {
            null
        } ?: run {
            clearLocked()
            return null
        }
        created.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    synchronized(this@ScreenCapturePermission) {
                        if (projection === created) {
                            projection = null
                            resultCode = Activity.RESULT_CANCELED
                            resultData = null
                        }
                    }
                }
            },
            Handler(Looper.getMainLooper()),
        )
        projection = created
        return created
    }

    @Synchronized
    fun clear() {
        stopProjectionLocked()
        clearLocked()
    }

    private fun stopProjectionLocked() {
        val current = projection
        projection = null
        try {
            current?.stop()
        } catch (_: Exception) {
            // The system may already have revoked the projection.
        }
    }

    private fun clearLocked() {
        resultCode = Activity.RESULT_CANCELED
        resultData = null
    }
}
