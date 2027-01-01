package com.rich.chester_app.backend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SendGuardTest {
    @Test
    fun enforcesDuplicateMinuteAndDailyReservations() {
        val directory = Files.createTempDirectory("send-guard-test").toFile()
        try {
            val minuteGuard = SQLiteSendGuard(File(directory, "minute.db"), 5, 1)
            minuteGuard.ensureSchema()
            minuteGuard.reserve("job-1")
            assertEquals(mapOf("job-1" to "reserved"), minuteGuard.statuses())
            assertReservationFails { minuteGuard.reserve("job-1") }
            val minuteError = runCatching { minuteGuard.reserve("job-2") }.exceptionOrNull()
            assertTrue(minuteError is ReservationException)
            assertTrue(minuteError?.message.orEmpty().contains("per-minute"))

            minuteGuard.complete("job-1", sent = false)
            assertEquals(mapOf("job-1" to "failed"), minuteGuard.statuses())
            assertReservationFails { minuteGuard.complete("job-1", sent = true) }
            minuteGuard.clear()
            assertTrue(minuteGuard.statuses().isEmpty())

            val dailyGuard = SQLiteSendGuard(File(directory, "daily.db"), 1, 5)
            dailyGuard.ensureSchema()
            dailyGuard.reserve("job-1")
            val dailyError = runCatching { dailyGuard.reserve("job-2") }.exceptionOrNull()
            assertTrue(dailyError is ReservationException)
            assertTrue(dailyError?.message.orEmpty().contains("daily"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveLimits() {
        SQLiteSendGuard(File("unused.db"), 0, 1)
    }

    private fun assertReservationFails(block: () -> Unit) {
        val error = runCatching(block).exceptionOrNull()
        assertTrue(error is ReservationException)
    }
}
