package com.rich.chester_app.backend

import android.util.Log
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class BackendScheduler(
    private val searchService: SearchService,
    private val settings: BackendEnvironment,
    private val customSearchService: CustomSearchService?,
) {
    private val executor: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "local-backend-scheduler").apply { isDaemon = true }
        }
    private val tasks = mutableMapOf<String, ScheduledFuture<*>>()
    @Volatile
    private var running = false

    fun start() {
        if (running) return
        running = true
        if (settings.jobSearchSchedulerEnabled) {
            val hours = settings.jobSearchIntervalHours
            if (hours in 6..24) {
                executor.scheduleWithFixedDelay(
                    { runSearches() },
                    hours * 3600L,
                    hours * 3600L,
                    TimeUnit.SECONDS,
                )
            }
        }
        customSearchService?.listSearches()?.forEach { search ->
            if (search.enabled) scheduleCustomSearch(search)
        }
    }

    fun stop() {
        running = false
        tasks.values.forEach { it.cancel(false) }
        tasks.clear()
        executor.shutdownNow()
    }

    private fun customJobId(searchId: String): String = "custom-search-$searchId"

    private fun nextRunDelayMillis(search: com.rich.chester_app.data.CustomSearch): Long {
        val now = Instant.now()
        val interval = search.intervalHours.coerceAtLeast(2)
        val lastRun = parseIso(search.lastRunAt)
        val next = if (lastRun == null) {
            now.plusSeconds(interval * 3600L)
        } else {
            val candidate = lastRun.plusSeconds(interval * 3600L)
            if (candidate <= now) now.plusSeconds(5) else candidate
        }
        return Duration.between(now, next).toMillis().coerceAtLeast(0)
    }

    private fun parseIso(value: String): Instant? {
        if (value.isBlank()) return null
        return try {
            OffsetDateTime.parse(value).toInstant()
        } catch (_: DateTimeParseException) {
            try {
                Instant.parse(value)
            } catch (_: DateTimeParseException) {
                null
            }
        }
    }

    fun scheduleCustomSearch(search: com.rich.chester_app.data.CustomSearch) {
        if (!running) return
        val searchId = search.id
        if (searchId.isEmpty()) return
        val jobId = customJobId(searchId)
        tasks.remove(jobId)?.cancel(false)
        if (!search.enabled) return
        val interval = search.intervalHours.coerceIn(2, 8).toLong() * 3600L * 1000L
        val future = executor.scheduleWithFixedDelay(
            { runCustomSearch(searchId) },
            nextRunDelayMillis(search),
            interval,
            TimeUnit.MILLISECONDS,
        )
        tasks[jobId] = future
    }

    fun refreshCustomSearch(search: com.rich.chester_app.data.CustomSearch) {
        if (!running) return
        if (search.id.isEmpty()) return
        if (!search.enabled) {
            removeCustomSearch(search.id)
            return
        }
        scheduleCustomSearch(search)
    }

    fun removeCustomSearch(searchId: String) {
        if (!running) return
        tasks.remove(customJobId(searchId))?.cancel(false)
    }

    private fun runCustomSearch(searchId: String) {
        val service = customSearchService ?: return
        try {
            val run = service.run(searchId)
            if (run.status == "error") {
                Log.w(TAG, "Scheduled custom search failed: ${run.error}")
            } else {
                Log.i(
                    TAG,
                    "Scheduled custom search completed: results=${run.resultCount} new=${run.newCount}",
                )
            }
        } catch (exception: Exception) {
            Log.e(TAG, "Scheduled custom search crashed.", exception)
        }
    }

    private fun runSearches() {
        val roles = searchService.roleRegistry.listRoles().map { it.id }
        for (role in roles) {
            try {
                val result = searchService.search(role = role)
                Log.i(TAG, "Scheduled search role=$role total=${result.total}")
            } catch (exception: Exception) {
                Log.e(TAG, "Scheduled search failed for role=$role.", exception)
            }
        }
    }

    companion object {
        private const val TAG = "BackendScheduler"
    }
}
