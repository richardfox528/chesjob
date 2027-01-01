package com.rich.chester_app

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.rich.chester_app.capture.CaptureNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CaptureNotificationTest {
    @Test
    fun keepsExpandableDestinationAndStopActionWithColorIcon() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notification = CaptureNotification(context).build(analyzing = false)

        assertEquals(R.drawable.ic_capture_notification, notification.smallIcon.resId)
        assertNotNull(notification.getLargeIcon())
        assertEquals(Notification.COLOR_DEFAULT, notification.color)
        assertTrue(notification.extras.containsKey(Notification.EXTRA_BIG_TEXT))
        assertEquals(1, notification.actions.size)
        assertEquals(
            context.getString(R.string.capture_notification_stop),
            notification.actions.single().title.toString(),
        )
    }
}
