package com.rich.chester_app.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.rich.chester_app.MainActivity
import com.rich.chester_app.R
import kotlin.math.roundToInt

internal class CaptureNotification(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val appIcon: Bitmap? = createAppIcon()

    fun ensureChannel() {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.capture_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
            },
        )
    }

    fun show(analyzing: Boolean) {
        ensureChannel()
        try {
            manager.notify(CaptureControlReceiver.NOTIFICATION_ID, build(analyzing))
        } catch (exception: SecurityException) {
            Log.w(TAG, "Notification permission is not available.", exception)
        }
    }

    fun build(analyzing: Boolean): Notification {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(context, CaptureControlReceiver::class.java).apply {
            action = CaptureControlReceiver.ACTION_STOP_CAPTURE
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            STOP_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contentText = context.getString(
            if (analyzing) {
                R.string.capture_notification_analyzing_image
            } else {
                R.string.capture_notification_enabled
            },
        )
        return Notification.Builder(context, CHANNEL_ID)
            // Status bar and system header use this alpha mask as a single-color stencil.
            .setSmallIcon(R.drawable.ic_capture_notification)
            // Full-color artwork is shown in the notification body.
            .setLargeIcon(appIcon)
            .setContentTitle(context.getString(R.string.capture_notification_title))
            .setContentText(contentText)
            // Keeps the native expand/collapse affordance and the action button.
            .setStyle(Notification.BigTextStyle().bigText(contentText))
            .setContentIntent(pendingIntent)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_capture_stop),
                    context.getString(R.string.capture_notification_stop),
                    stopPendingIntent,
                ).build(),
            )
            .build()
    }

    fun cancel() {
        manager.cancel(CaptureControlReceiver.NOTIFICATION_ID)
    }

    private fun createAppIcon(): Bitmap? {
        val size = (ICON_DP * context.resources.displayMetrics.density)
            .roundToInt()
            .coerceAtLeast(1)
        val drawable = ContextCompat.getDrawable(
            context,
            R.drawable.ic_capture_notification_color,
        ) ?: return null
        val bitmap = createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        private const val TAG = "CaptureNotification"
        private const val CHANNEL_ID = "capture_service"
        private const val NOTIFICATION_REQUEST_CODE = 1001
        private const val STOP_REQUEST_CODE = 1002
        private const val ICON_DP = 24
    }
}
