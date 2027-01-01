package com.rich.chester_app.capture

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.rich.chester_app.R
import com.rich.chester_app.backend.AesGcmFieldCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FormFillStoreTest {
    private val key = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        .chunked(2)
        .map { it.toInt(16).toByte() }
        .toByteArray()

    @Test
    fun enforcesDailyLimitAndPersistsEncryptedFillLog() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cipher = AesGcmFieldCipher(key)
        val store = FormFillStore(context, cipherProvider = { cipher })
        assertTrue(store.canStartToday())
        repeat(FormFillStore.MAX_FORMS_PER_DAY) {
            store.recordFormUsed()
        }
        assertEquals(FormFillStore.MAX_FORMS_PER_DAY, store.usedToday())
        assertFalse(store.canStartToday())
        store.recordFormUsed()
        assertEquals(FormFillStore.MAX_FORMS_PER_DAY + 1, store.usedToday())
        assertFalse(store.canStartToday())

        store.appendLog(
            FormFillLogEntry(
                timestamp = "2026-12-27T10:00:00Z",
                packageName = "com.example.jobs",
                formType = FormType.STEP_BY_STEP,
                filled = listOf("Correo" to "ana@example.com"),
                pending = listOf("CAPTCHA"),
                cancelled = true,
            ),
        )
        val logFile = File(context.filesDir, "form_fill_log.json")
        assertTrue(logFile.isFile)
        val raw = logFile.readText(Charsets.UTF_8)
        assertFalse(raw.contains("ana@example.com"))
        assertFalse(raw.contains("CAPTCHA"))
        assertTrue(cipher.isEncrypted(raw))
        val content = cipher.decrypt(raw)
        assertTrue(content.contains("ana@example.com"))
        assertTrue(content.contains("CAPTCHA"))
        assertTrue(content.contains("\"cancelled\":true"))

        store.clearAll()
        assertFalse(logFile.exists())
        assertTrue(store.canStartToday())
        assertEquals(0, store.usedToday())
    }

    @Test
    fun buildsProgressNotificationWithCancelAction() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notification = FormFillNotification(context).build(step = 3, total = 8)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(1, notification.actions.size)
        assertEquals(
            context.getString(R.string.form_fill_notification_cancel),
            notification.actions.single().title.toString(),
        )
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(text.contains("3/8"))
    }
}
