package com.rich.chester_app.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.util.Log
import com.rich.chester_app.MainActivity
import com.rich.chester_app.R

internal class FormFillNotification(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun showProgress(step: Int, total: Int) {
        ensureChannel()
        try {
            manager.notify(NOTIFICATION_ID, build(step, total))
        } catch (exception: SecurityException) {
            Log.w(TAG, "Notification permission is not available.", exception)
        }
    }

    fun build(step: Int, total: Int): Notification {
        ensureChannel()
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            CONTENT_REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = Intent(context, CaptureControlReceiver::class.java).apply {
            action = CaptureControlReceiver.ACTION_CANCEL_FORM_FILL
        }
        val cancelPendingIntent = PendingIntent.getBroadcast(
            context,
            CANCEL_REQUEST_CODE,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contentText = context.getString(
            R.string.form_fill_progress_step,
            step.coerceAtLeast(1),
            total.coerceAtLeast(1),
        )
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_capture_notification)
            .setContentTitle(context.getString(R.string.form_fill_notification_title))
            .setContentText(contentText)
            .setStyle(Notification.BigTextStyle().bigText(contentText))
            .setContentIntent(contentIntent)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_capture_stop),
                    context.getString(R.string.form_fill_notification_cancel),
                    cancelPendingIntent,
                ).build(),
            )
            .build()
    }

    fun cancel() {
        manager.cancel(NOTIFICATION_ID)
    }

    private fun ensureChannel() {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.form_fill_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
            },
        )
    }

    companion object {
        private const val TAG = "FormFillNotification"
        const val NOTIFICATION_ID = 1004
        private const val CHANNEL_ID = "form_fill_service"
        private const val CONTENT_REQUEST_CODE = 1010
        private const val CANCEL_REQUEST_CODE = 1011
    }
}
