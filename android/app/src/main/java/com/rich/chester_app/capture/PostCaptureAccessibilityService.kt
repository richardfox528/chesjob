package com.rich.chester_app.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.rich.chester_app.MainActivity
import com.rich.chester_app.R
import com.rich.chester_app.capture.ScreenCapturePermission.hasPermission
import com.rich.chester_app.data.AppPreferences
import com.rich.chester_app.data.CaptureTextExtractor
import com.rich.chester_app.data.DeviceCvRepository
import com.rich.chester_app.data.ImageTextRecognizer
import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.containsPublishedEmail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

// Reads visible text only after the user taps the floating capture control.
@SuppressLint("AccessibilityPolicy")
class PostCaptureAccessibilityService : AccessibilityService(),
    android.content.SharedPreferences.OnSharedPreferenceChangeListener {
    private var overlayController: CaptureOverlayController? = null
    private var serviceActive = false
    private var overlayUpdateScheduled = false
    private var screenStateReceiverRegistered = false
    private var captureInProgress = false
    private var analyzingImage = false
    private var projectionForegroundActive = false
    private var captureJob: Job? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var imageTextRecognizer: ImageTextRecognizer
    private lateinit var screenCaptureAnalyzer: ScreenCaptureAnalyzer
    private lateinit var captureNotification: CaptureNotification
    private lateinit var appPreferences: AppPreferences
    private lateinit var preferences: android.content.SharedPreferences
    private lateinit var themedContext: Context
    private lateinit var formOverlay: FormOverlayController
    private lateinit var formFillController: FormFillController

    override fun onCreate() {
        super.onCreate()
        themedContext = ContextThemeWrapper(this, R.style.Theme_JobAssistant)
        imageTextRecognizer = ImageTextRecognizer(this)
        screenCaptureAnalyzer = ScreenCaptureAnalyzer(imageTextRecognizer)
        captureNotification = CaptureNotification(themedContext)
        appPreferences = AppPreferences(this)
        preferences = getSharedPreferences(AppPreferences.PREFERENCES_NAME, MODE_PRIVATE)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo.apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = flags or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        AccessibilityServiceRecovery.onServiceConnected(this, appPreferences)
        val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        formOverlay = FormOverlayController(themedContext, windowManager)
        formFillController = FormFillController(
            service = this,
            overlay = formOverlay,
            notification = FormFillNotification(themedContext),
            store = FormFillStore(this),
            preferences = appPreferences,
            cvRepository = DeviceCvRepository(this),
            apiClient = JobApiClient(this),
            onFormAvailability = { available ->
                overlayController?.updateFormAvailability(available)
            },
            onFillStarted = { overlayController?.remove() },
            onFillFinished = ::scheduleCaptureButtonUpdate,
        )
        overlayController = CaptureOverlayController(
            context = themedContext,
            windowManager = windowManager,
            mainHandler = mainHandler,
            appPreferences = appPreferences,
            preferences = preferences,
            onCaptureClick = ::captureCurrentScreen,
            onFillFormClick = { formFillController.openPreview() },
            onOverlayDetached = ::scheduleCaptureButtonUpdate,
            onOverlayExpanded = { formFillController.requestDetection() },
        )
        serviceActive = true
        preferences.registerOnSharedPreferenceChangeListener(this)
        registerScreenStateReceiver()
        updateServiceNotification()
        scheduleCaptureButtonUpdate()
        formFillController.scheduleDetection()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Window changes are inspected only to detect job application forms
        // and enable the floating fill button. Text is read for capture only
        // when the user taps the floating capture control.
        val type = event?.eventType ?: return
        if (!FormDetectionPolicy.shouldScanForEvent(type, event.contentChangeTypes)) return
        if (!serviceActive || captureInProgress || formFillController.isFilling) return
        if (!preferences.getBoolean(AppPreferences.KEY_CAPTURE_ENABLED, false)) return
        val eventPackage = event.packageName?.toString().orEmpty()
        if (eventPackage == packageName) return
        formFillController.scheduleDetection()
    }

    override fun onInterrupt() {
        scheduleCaptureButtonUpdate()
    }

    override fun onSharedPreferenceChanged(
        sharedPreferences: android.content.SharedPreferences?,
        key: String?,
    ) {
        if (key == AppPreferences.KEY_CAPTURE_ENABLED) {
            val enabled = preferences.getBoolean(AppPreferences.KEY_CAPTURE_ENABLED, false)
            if (!enabled) {
                captureJob?.cancel()
                captureJob = null
                captureInProgress = false
                analyzingImage = false
                stopProjectionForeground()
                ScreenCapturePermission.clear()
                overlayController?.hideVortex()
                if (::formFillController.isInitialized) formFillController.reset()
            }
            scheduleCaptureButtonUpdate()
            updateServiceNotification()
        }
    }

    override fun onDestroy() {
        serviceActive = false
        captureJob?.cancel()
        stopProjectionForeground()
        ScreenCapturePermission.clear()
        if (::formFillController.isInitialized) formFillController.destroy()
        serviceScope.cancel()
        preferences.unregisterOnSharedPreferenceChangeListener(this)
        if (screenStateReceiverRegistered) {
            unregisterReceiver(screenStateReceiver)
            screenStateReceiverRegistered = false
        }
        mainHandler.removeCallbacksAndMessages(null)
        overlayController?.remove()
        captureNotification.cancel()
        super.onDestroy()
    }

    private fun updateServiceNotification() {
        if (!serviceActive) return
        if (!preferences.getBoolean(AppPreferences.KEY_CAPTURE_ENABLED, false)) {
            captureNotification.cancel()
            return
        }
        captureNotification.show(analyzingImage)
    }

    private fun startProjectionForeground() {
        captureNotification.ensureChannel()
        val notification = captureNotification.build(analyzingImage)
        startForeground(
            CaptureControlReceiver.NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )
        projectionForegroundActive = true
    }

    private fun stopProjectionForeground() {
        if (projectionForegroundActive) {
            stopForeground(STOP_FOREGROUND_DETACH)
            projectionForegroundActive = false
        }
    }

    private fun updateCaptureButton() {
        if (captureInProgress ||
            (::formFillController.isInitialized && formFillController.isFilling)
        ) {
            return
        }
        val enabled = preferences.getBoolean(AppPreferences.KEY_CAPTURE_ENABLED, false)
        if (!enabled || !canShowCaptureButton()) {
            overlayController?.remove()
        } else if (overlayController?.isAttached != true) {
            overlayController?.clearStaleReference()
            overlayController?.show()
        }
    }

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> overlayController?.remove()
                Intent.ACTION_CONFIGURATION_CHANGED -> {
                    overlayController?.remove()
                    scheduleCaptureButtonUpdate()
                }
                else -> scheduleCaptureButtonUpdate()
            }
        }
    }

    private fun registerScreenStateReceiver() {
        if (screenStateReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenStateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenStateReceiver, filter)
        }
        screenStateReceiverRegistered = true
    }

    private fun canShowCaptureButton(): Boolean {
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        val keyguardManager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        return powerManager.isInteractive && !keyguardManager.isKeyguardLocked
    }

    private fun scheduleCaptureButtonUpdate() {
        if (!serviceActive || overlayUpdateScheduled) return
        overlayUpdateScheduled = true
        mainHandler.post {
            overlayUpdateScheduled = false
            if (serviceActive) updateCaptureButton()
        }
    }

    private fun captureCurrentScreen() {
        if (!preferences.getBoolean(AppPreferences.KEY_CAPTURE_ENABLED, false)) return
        if (captureInProgress) return
        val root = rootInActiveWindow
        val rawText = StringBuilder()
        val imageBounds = mutableListOf<Rect>()
        if (root != null) {
            collectVisibleText(root, rawText, mutableSetOf(), 0, imageBounds)
        }
        val activePackage = root?.packageName?.toString().orEmpty()
        val treeText = CaptureTextExtractor
            .extractPostText(rawText.toString())
            .take(MAX_TEXT_LENGTH)
        val needsImageAnalysis = !containsPublishedEmail(treeText) ||
            treeText.length < MIN_OCR_TEXT_LENGTH ||
            imageBounds.isNotEmpty()
        val canCaptureScreen = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ||
                hasPermission()
        if (needsImageAnalysis && !canCaptureScreen) {
            requestScreenCapturePermission()
            return
        }

        captureInProgress = true
        analyzingImage = needsImageAnalysis
        overlayController?.remove()
        updateServiceNotification()
        captureJob = serviceScope.launch {
            var usedImageAnalysis = false
            var usedProjection = false
            try {
                var extractedText = treeText
                if (needsImageAnalysis) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                        if (hasPermission()) {
                            startProjectionForeground()
                            usedProjection = true
                        }
                    }
                    // Android 11+ uses takeScreenshot; Android 8.1-10 uses MediaProjection.
                    val screenshot = captureScreenBitmap()
                    overlayController?.showVortex(imagePost = true)
                    if (screenshot != null) {
                        val startedAt = SystemClock.elapsedRealtime()
                        val ocrText = try {
                            screenCaptureAnalyzer.analyze(
                                screenshot = screenshot,
                                imageBounds = imageBounds,
                                metrics = resources.displayMetrics,
                            )
                        } finally {
                            screenshot.recycle()
                        }
                        if (ocrText.isNotBlank()) {
                            extractedText = ScreenCaptureAnalyzer.chooseBestText(
                                treeText,
                                ocrText,
                            )
                            usedImageAnalysis = true
                        }
                        val elapsed = SystemClock.elapsedRealtime() - startedAt
                        if (elapsed < MIN_VORTEX_DURATION_MS) {
                            delay((MIN_VORTEX_DURATION_MS - elapsed).milliseconds)
                        }
                    } else {
                        delay(MIN_VORTEX_DURATION_MS.milliseconds)
                    }
                } else {
                    overlayController?.showVortex(imagePost = false)
                    delay(MIN_VORTEX_DURATION_MS.milliseconds)
                }
                if (extractedText.isBlank()) {
                    showCaptureMessage(R.string.capture_ocr_empty)
                } else {
                    deliverCapture(extractedText, activePackage, usedImageAnalysis)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Screen OCR capture failed.", exception)
                if (treeText.isNotBlank()) {
                    deliverCapture(treeText, activePackage, usedImageAnalysis = false)
                } else {
                    showCaptureMessage(R.string.capture_ocr_error)
                }
            } finally {
                if (usedProjection) stopProjectionForeground()
                overlayController?.hideVortex()
                captureInProgress = false
                analyzingImage = false
                captureJob = null
                updateServiceNotification()
                scheduleCaptureButtonUpdate()
            }
        }
    }

    private fun requestScreenCapturePermission() {
        showCaptureMessage(R.string.capture_screen_permission_required)
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_REQUEST_SCREEN_CAPTURE, true)
        }
        try {
            startActivity(intent)
        } catch (exception: Exception) {
            Log.w(TAG, "Could not open the app to request screen capture.", exception)
        }
    }

    private fun deliverCapture(
        text: String,
        sourcePackage: String,
        usedImageAnalysis: Boolean,
    ) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_CAPTURED_TEXT, text.take(MAX_TEXT_LENGTH))
            putExtra(
                MainActivity.EXTRA_SOURCE_APP,
                if (usedImageAnalysis) SCREEN_IMAGE_SOURCE else sourcePackage,
            )
        }
        startActivity(intent)
    }

    private fun showCaptureMessage(messageRes: Int) {
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show()
    }

    private fun collectVisibleText(
        node: AccessibilityNodeInfo,
        target: StringBuilder,
        seen: MutableSet<String>,
        depth: Int,
        imageBounds: MutableList<Rect>,
    ) {
        if (depth > MAX_NODE_DEPTH || target.length >= MAX_TEXT_LENGTH || node.isPassword) return
        val visibleText = node.text?.toString()?.trim().orEmpty()
        if (visibleText.isNotEmpty() && seen.add(visibleText)) {
            target.append(visibleText).append('\n')
        }
        val contentDescription = node.contentDescription?.toString()?.trim().orEmpty()
        if (contentDescription.isNotEmpty() && seen.add(contentDescription)) {
            target.append(contentDescription).append('\n')
        }
        val nodeBounds = Rect()
        node.getBoundsInScreen(nodeBounds)
        if (isPostImage(node, nodeBounds)) imageBounds.add(nodeBounds)
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectVisibleText(child, target, seen, depth + 1, imageBounds)
            if (target.length >= MAX_TEXT_LENGTH) return
        }
    }

    private fun isPostImage(node: AccessibilityNodeInfo, bounds: Rect): Boolean {
        if (!node.isVisibleToUser || bounds.width() <= 0 || bounds.height() <= 0) return false
        val metrics = resources.displayMetrics
        if (
            bounds.width() < metrics.widthPixels * 0.30f ||
            bounds.height() < MIN_POST_IMAGE_HEIGHT_DP * metrics.density
        ) {
            return false
        }
        val className = node.className?.toString().orEmpty()
        val description = node.contentDescription?.toString().orEmpty().lowercase()
        val looksLikeImage = className.contains("Image", ignoreCase = true) ||
            className.contains("Photo", ignoreCase = true) ||
            className.contains("Thumbnail", ignoreCase = true) ||
            description.contains("image") ||
            description.contains("photo") ||
            description.contains("imagen") ||
            description.contains("foto")
        if (looksLikeImage) return true
        val hasNoText = node.text.isNullOrBlank() && description.isBlank()
        return hasNoText &&
            bounds.width() >= metrics.widthPixels * 0.60f &&
            bounds.height() >= metrics.heightPixels * 0.12f &&
            bounds.height() <= metrics.heightPixels * 0.85f
    }

    companion object {
        private const val TAG = "PostCaptureService"
        private const val MAX_NODE_DEPTH = 30
        private const val MAX_TEXT_LENGTH = 20_000
        private const val MIN_OCR_TEXT_LENGTH = 60
        private const val MIN_VORTEX_DURATION_MS = 650L
        private const val SCREEN_IMAGE_SOURCE = "screen-image"
        private const val MIN_POST_IMAGE_HEIGHT_DP = 88f
    }
}
