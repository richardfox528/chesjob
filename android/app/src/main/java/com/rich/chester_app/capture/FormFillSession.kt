package com.rich.chester_app.capture

import android.accessibilityservice.AccessibilityService
import com.rich.chester_app.R
import com.rich.chester_app.data.JobApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

internal class FormFillSession(
    private val service: AccessibilityService,
    private val overlay: FormOverlayController,
    private val notification: FormFillNotification,
    apiClient: JobApiClient,
    private val initialForm: ScannedForm,
    cvText: String,
    jobTitle: String,
    company: String,
    private val random: Random = Random.Default,
) {
    private val profile = FormCvProfile.fromCvText(cvText)
    private val resolver = FormAnswerResolver(
        profile = profile,
        cvText = cvText,
        jobTitle = jobTitle,
        company = company,
        apiClient = apiClient,
    )
    private val filled = mutableListOf<Pair<String, String>>()
    private val pending = mutableListOf<String>()
    private val initialPackage = initialForm.packageName
    private val optionSelector = FormOptionSelector(
        service = service,
        waitBetweenMs = { delay(randomIn(OPTION_PAUSE_MIN_MS, OPTION_PAUSE_MAX_MS).milliseconds) },
    )
    private val navigator = FormNodeNavigator(
        service = service,
        initialPackage = initialPackage,
        delayRangeMs = { min, max -> delay(randomIn(min, max).milliseconds) },
    )
    private val filler = FormFieldFiller(
        navigator = navigator,
        optionSelector = optionSelector,
        resolver = resolver,
        initialPackage = initialPackage,
        cvText = cvText,
        random = random,
    )

    suspend fun run(): FormFillOutcome {
        var cancelled = false
        var aborted = false
        var totalSteps = FormFieldPolicy.countActionable(initialForm)
        var processed = 0
        val seenSignatures = mutableMapOf<String, Int>()
        val processedKeys = mutableSetOf<String>()
        var previousSignature = ""
        var blockedByManualStep = false
        try {
            for (step in 0 until MAX_STEPS) {
                if (FormFillRuntime.isCancelled()) {
                    cancelled = true
                    break
                }
                val root = service.findRootForPackage(initialPackage) ?: break
                if (root.packageName?.toString().orEmpty() != initialPackage) {
                    aborted = true
                    break
                }
                val form = FormTreeScanner.scan(root, initialPackage)
                if ((form.type == FormType.NONE) && (step == 0)) break
                if (form.captchaDetected) {
                    addPending(service.getString(R.string.form_fill_pending_captcha))
                    blockedByManualStep = true
                }
                if (form.fileUploadField != null ||
                    form.fields.any { it.kind == FormFieldKind.FILE }
                ) {
                    addPending(service.getString(R.string.form_fill_pending_upload))
                    blockedByManualStep = true
                }
                val signature = form.fields.joinToString("|") { "${it.key}:${it.label}" }
                val repeats = (seenSignatures[signature] ?: 0) + 1
                seenSignatures[signature] = repeats
                if (repeats > 2) break
                if (signature != previousSignature) {
                    processedKeys.clear()
                    previousSignature = signature
                    totalSteps = maxOf(
                        totalSteps,
                        processed + FormFieldPolicy.countActionable(form),
                    )
                }

                var manualThisStep = false
                for (field in form.fields) {
                    if (!FormFieldPolicy.shouldProcess(field)) continue
                    if (!processedKeys.add(field.key)) continue
                    if (FormFillRuntime.isCancelled()) {
                        cancelled = true
                        break
                    }
                    processed += 1
                    updateProgress(processed.coerceAtMost(totalSteps), totalSteps)
                    delay(randomIn(FIELD_BEFORE_MIN_MS, FIELD_BEFORE_MAX_MS).milliseconds)
                    val result = filler.fill(field)
                    result.filled?.let { filled += it }
                    val label = field.label.ifBlank { field.kind.name }
                    when (result.status) {
                        FieldFillStatus.FILLED -> Unit
                        FieldFillStatus.PENDING -> addPending(label)
                        FieldFillStatus.MANUAL -> {
                            addPending(label)
                            manualThisStep = true
                        }
                        FieldFillStatus.SKIPPED -> Unit
                        FieldFillStatus.CANCELLED -> {
                            cancelled = true
                            break
                        }
                    }
                    delay(randomIn(FIELD_BETWEEN_MIN_MS, FIELD_BETWEEN_MAX_MS).milliseconds)
                }
                if (cancelled) break
                val isStepForm = form.type == FormType.STEP_BY_STEP ||
                    form.type == FormType.MIXED
                val nextButton = form.nextButton
                if (!isStepForm || nextButton == null || manualThisStep || blockedByManualStep) {
                    break
                }
                if (FormFillRuntime.isCancelled()) {
                    cancelled = true
                    break
                }
                delay(randomIn(BUTTON_BEFORE_MIN_MS, BUTTON_BEFORE_MAX_MS).milliseconds)
                val clicked = FormNodeActions.click(nextButton.node)
                if (!clicked) break
                delay(randomIn(STEP_NEXT_MIN_MS, STEP_NEXT_MAX_MS).milliseconds)
                val nextRoot = service.findRootForPackage(initialPackage) ?: break
                if (nextRoot.packageName?.toString().orEmpty() != initialPackage) {
                    aborted = true
                    break
                }
            }
        } catch (_: CancellationException) {
            cancelled = true
        } catch (_: Exception) {
            addPending(service.getString(R.string.form_fill_error))
        }
        if (aborted) addPending(service.getString(R.string.form_fill_aborted_app_changed))
        return FormFillOutcome(
            filled = filled.toList(),
            pending = pending.toList(),
            cancelled = cancelled || FormFillRuntime.isCancelled(),
            abortedAppChanged = aborted,
        )
    }

    private fun addPending(label: String) {
        val clean = label.trim().take(120)
        if (clean.isNotEmpty() && clean !in pending) pending += clean
    }

    private suspend fun updateProgress(step: Int, total: Int) {
        withContext(Dispatchers.Main.immediate) {
            overlay.updateProgress(step, total)
            notification.showProgress(step, total)
        }
    }

    private fun randomIn(min: Int, max: Int): Long =
        if (max <= min) min.toLong() else random.nextLong(min.toLong(), (max + 1).toLong())

    companion object {
        private const val MAX_STEPS = 10
        private const val FIELD_BEFORE_MIN_MS = 90
        private const val FIELD_BEFORE_MAX_MS = 240
        private const val FIELD_BETWEEN_MIN_MS = 50
        private const val FIELD_BETWEEN_MAX_MS = 130
        private const val OPTION_PAUSE_MIN_MS = 70
        private const val OPTION_PAUSE_MAX_MS = 170
        private const val BUTTON_BEFORE_MIN_MS = 120
        private const val BUTTON_BEFORE_MAX_MS = 320
        private const val STEP_NEXT_MIN_MS = 350
        private const val STEP_NEXT_MAX_MS = 850
    }
}
