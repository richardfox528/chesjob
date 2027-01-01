package com.rich.chester_app.capture

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.rich.chester_app.data.AppPreferences

class CaptureControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP_CAPTURE -> {
                AppPreferences(context).captureEnabled = false
                context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
            }
            ACTION_CANCEL_FORM_FILL -> {
                FormFillRuntime.cancel()
                context.getSystemService(NotificationManager::class.java)
                    .cancel(FormFillNotification.NOTIFICATION_ID)
            }
        }
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP_CAPTURE =
            "com.rich.chester_app.action.STOP_CAPTURE"
        const val ACTION_CANCEL_FORM_FILL =
            "com.rich.chester_app.action.CANCEL_FORM_FILL"
    }
}
