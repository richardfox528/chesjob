package com.rich.chester_app.capture

import android.accessibilityservice.AccessibilityService
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import com.rich.chester_app.R
import com.rich.chester_app.data.AppPreferences
import com.rich.chester_app.data.CvExcerptExtractor
import com.rich.chester_app.data.DeviceCvRepository
import com.rich.chester_app.data.JobApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.milliseconds

/**
 * Owns form detection scheduling, preview confirmation, the running fill
 * session, logging, and cleanup for the accessibility service.
 *
 * Accessibility tree scans are heavy cross-process queries, so they run on a
 * dedicated background dispatcher and never block the service main thread
 * that handles the floating overlay and its long-press menu.
 */
internal class FormFillController(
    private val service: AccessibilityService,
    private val overlay: FormOverlayController,
    private val notification: FormFillNotification,
    private val store: FormFillStore,
    private val preferences: AppPreferences,
    private val cvRepository: DeviceCvRepository,
    private val apiClient: JobApiClient,
    private val onFormAvailability: (Boolean) -> Unit,
    private val onFillStarted: () -> Unit,
    private val onFillFinished: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val scanExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "FormAccessibility").apply { isDaemon = true }
    }
    private val scanDispatcher = scanExecutor.asCoroutineDispatcher()
    private var scanScheduled = false
    private var scanning = false
    private var rescanAfterCurrent = false
    private var scanJob: Job? = null
    private var scanGeneration = 0
    private var lastScanAt = 0L
    private var filling = false
    private var fillJob: Job? = null
    private var sessionToken = 0
    private var previewLoading = false
    private var startPending = false
    private var startGeneration = 0
    private var destroyed = false
    private val scanRunnable = Runnable {
        scanScheduled = false
        scanNow()
    }

    val isFilling: Boolean
        get() = filling

    fun scheduleDetection(immediate: Boolean = false) {
        if (filling || previewLoading || startPending || destroyed) return
        if (scanning) {
            if (immediate) rescanAfterCurrent = true
            return
        }
        if (scanScheduled) {
            if (!immediate) return
            handler.removeCallbacks(scanRunnable)
            scanScheduled = false
        }
        scanScheduled = true
        val elapsed = SystemClock.uptimeMillis() - lastScanAt
        val wait = if (immediate) {
            0L
        } else {
            (MIN_SCAN_INTERVAL_MS - elapsed).coerceIn(0L, MIN_SCAN_INTERVAL_MS)
        }
        handler.postDelayed(scanRunnable, wait)
    }

    fun requestDetection() {
        scheduleDetection(immediate = true)
    }

    fun openPreview() {
        if (filling || previewLoading || startPending || destroyed) return
        previewLoading = true
        val token = sessionToken
        scope.launch {
            try {
                val form = withContext(scanDispatcher) { scanForegroundForm() }
                if (token != sessionToken || destroyed) return@launch
                if (form == null) {
                    setFormAvailable(false)
                    toast(R.string.form_fill_error)
                    return@launch
                }
                if (!store.canStartToday()) {
                    showDailyLimit()
                    return@launch
                }
                val cvText = loadCvText()
                if (cvText == null) {
                    toast(R.string.form_fill_no_cv)
                    return@launch
                }
                if (cvText.isBlank()) {
                    toast(R.string.form_fill_cv_empty)
                    return@launch
                }
                val rootAvailable = withContext(scanDispatcher) {
                    service.findRootForPackage(form.packageName) != null
                }
                if (
                    token != sessionToken ||
                    destroyed ||
                    filling ||
                    !preferences.captureEnabled ||
                    !rootAvailable
                ) {
                    return@launch
                }
                overlay.showPreview(
                    form = form,
                    onConfirm = { startFill(form, cvText) },
                    onCancel = {},
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                toast(R.string.form_fill_error)
            } finally {
                if (token == sessionToken) previewLoading = false
            }
        }
    }

    fun reset() {
        sessionToken += 1
        startGeneration += 1
        scanGeneration += 1
        handler.removeCallbacksAndMessages(null)
        scanScheduled = false
        scanning = false
        rescanAfterCurrent = false
        scanJob?.cancel()
        scanJob = null
        previewLoading = false
        startPending = false
        fillJob?.cancel()
        fillJob = null
        filling = false
        FormFillRuntime.finish()
        setFormAvailable(false)
        overlay.removeAll()
        notification.cancel()
    }

    fun destroy() {
        destroyed = true
        reset()
        scope.cancel()
        scanDispatcher.close()
        scanExecutor.shutdownNow()
    }

    private fun scanNow() {
        if (filling || previewLoading || startPending || destroyed || scanning) return
        scanning = true
        lastScanAt = SystemClock.uptimeMillis()
        val generation = scanGeneration
        val token = sessionToken
        scanJob = scope.launch {
            val available = try {
                withContext(scanDispatcher) {
                    scanForegroundForm() != null
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                false
            } finally {
                if (generation == scanGeneration) {
                    scanning = false
                    scanJob = null
                    if (rescanAfterCurrent && !destroyed && !filling) {
                        rescanAfterCurrent = false
                        scheduleDetection(immediate = true)
                    }
                }
            }
            if (
                generation == scanGeneration &&
                token == sessionToken &&
                !filling &&
                !destroyed &&
                !previewLoading
            ) {
                setFormAvailable(available)
            }
        }
    }

    private fun scanForegroundForm(): ScannedForm? {
        val root = service.findForegroundAppRoot(service.packageName)
        val packageName = root?.packageName?.toString().orEmpty()
        if (root == null || packageName.isBlank()) return null
        val form = FormTreeScanner.scan(root, packageName)
        return form.takeIf {
            it.type != FormType.NONE && it.fields.any { field -> field.isVisible }
        }
    }

    private suspend fun loadCvText(): String? {
        return try {
            val cvs = withContext(Dispatchers.IO) { cvRepository.list() }
            if (cvs.isEmpty()) return null
            val preferred = preferences.language
            val active = cvs.firstOrNull { it.language == preferred } ?: cvs.first()
            val file = withContext(Dispatchers.IO) {
                cvRepository.existingFile(active.cvId, active.role)
            } ?: return ""
            withContext(Dispatchers.IO) {
                CvExcerptExtractor.extractFormText(service, Uri.fromFile(file))
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            ""
        }
    }

    private fun startFill(form: ScannedForm, cvText: String) {
        if (filling || destroyed || startPending) return
        if (!store.canStartToday()) {
            showDailyLimit()
            return
        }
        startPending = true
        val generation = startGeneration
        val token = sessionToken
        scope.launch {
            try {
                var fresh: ScannedForm? = null
                for (attempt in 0..ROOT_LOOKUP_RETRIES) {
                    if (token != sessionToken || destroyed || filling) return@launch
                    fresh = withContext(scanDispatcher) {
                        val root = service.findRootForPackage(form.packageName)
                            ?: return@withContext null
                        val packageName = root.packageName?.toString().orEmpty()
                        FormTreeScanner.scan(root, packageName)
                    }
                    if (fresh != null) break
                    if (attempt < ROOT_LOOKUP_RETRIES) {
                        delay(ROOT_LOOKUP_RETRY_MS.milliseconds)
                    }
                }
                if (token != sessionToken || destroyed || filling) return@launch
                val scanned = fresh
                if (scanned == null) {
                    toast(R.string.form_fill_aborted_app_changed)
                    return@launch
                }
                if (scanned.type == FormType.NONE || scanned.fields.none { it.isVisible }) {
                    toast(R.string.form_fill_aborted_app_changed)
                    return@launch
                }
                beginFill(scanned, cvText)
            } finally {
                if (generation == startGeneration) startPending = false
            }
        }
    }

    private fun beginFill(fresh: ScannedForm, cvText: String) {
        if (filling || destroyed) return
        store.recordFormUsed()
        filling = true
        setFormAvailable(false)
        onFillStarted()
        overlay.removeModal()
        overlay.showProgress()
        val total = FormFieldPolicy.countActionable(fresh)
        overlay.updateProgress(1, total)
        notification.showProgress(1, total)
        FormFillRuntime.start()
        sessionToken += 1
        val token = sessionToken
        val session = FormFillSession(
            service = service,
            overlay = overlay,
            notification = notification,
            apiClient = apiClient,
            initialForm = fresh,
            cvText = cvText,
            jobTitle = extractField(fresh.screenText, JOB_LABELS),
            company = extractField(fresh.screenText, COMPANY_LABELS),
        )
        val job = scope.launch {
            val outcome = try {
                withContext(scanDispatcher) { session.run() }
            } catch (_: CancellationException) {
                FormFillOutcome(emptyList(), emptyList(), cancelled = true)
            } catch (_: Exception) {
                FormFillOutcome(
                    filled = emptyList(),
                    pending = listOf(service.getString(R.string.form_fill_error)),
                    cancelled = false,
                )
            }
            finishFill(fresh, outcome, token)
        }
        fillJob = job
        FormFillRuntime.onCancel = { job.cancel() }
    }

    private fun finishFill(form: ScannedForm, outcome: FormFillOutcome, token: Int) {
        store.appendLog(
            FormFillLogEntry(
                timestamp = formFillLogTimestamp(),
                packageName = form.packageName,
                formType = form.type,
                filled = outcome.filled,
                pending = outcome.pending,
                cancelled = outcome.cancelled || destroyed,
            ),
        )
        if (token != sessionToken || destroyed) return
        FormFillRuntime.finish()
        fillJob = null
        filling = false
        overlay.removeProgress()
        notification.cancel()
        onFillFinished()
        overlay.showSummary(
            filled = outcome.filled,
            pending = outcome.pending,
            cancelled = outcome.cancelled,
            onClose = { scheduleDetection() },
        )
        scheduleDetection()
    }

    private fun setFormAvailable(available: Boolean) {
        onFormAvailability(available)
    }

    private fun showDailyLimit() {
        val message = service.resources.getQuantityString(
            R.plurals.form_fill_daily_limit,
            FormFillStore.MAX_FORMS_PER_DAY,
            FormFillStore.MAX_FORMS_PER_DAY,
        )
        Toast.makeText(service, message, Toast.LENGTH_SHORT).show()
    }

    private fun toast(resId: Int) {
        Toast.makeText(service, resId, Toast.LENGTH_SHORT).show()
    }

    private fun extractField(text: String, labels: List<String>): String {
        text.lines().forEach { rawLine ->
            val line = rawLine.trim()
            val lower = line.lowercase(Locale.ROOT)
            labels.forEach { label ->
                if (lower.startsWith(label)) {
                    val remaining = line.substring(label.length).trimStart(' ', ':', '-', '·')
                    if (remaining.isNotBlank() && remaining.length <= 200) return remaining
                }
            }
        }
        return ""
    }

    companion object {
        private const val MIN_SCAN_INTERVAL_MS = 900L
        private const val ROOT_LOOKUP_RETRY_MS = 120L
        private const val ROOT_LOOKUP_RETRIES = 3
        private val JOB_LABELS = listOf(
            "cargo",
            "puesto",
            "posición",
            "posicion",
            "job title",
            "position",
            "role",
            "title",
        )
        private val COMPANY_LABELS = listOf(
            "empresa",
            "compañía",
            "compania",
            "company",
            "organización",
            "organizacion",
            "employer",
        )
    }
}
