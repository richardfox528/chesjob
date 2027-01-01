package com.rich.chester_app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rich.chester_app.R
import com.rich.chester_app.capture.AccessibilityServiceRecovery
import com.rich.chester_app.capture.ScreenCapturePermission
import com.rich.chester_app.data.AppPreferences
import com.rich.chester_app.data.CaptureTextExtractor
import com.rich.chester_app.data.CapturedPost
import com.rich.chester_app.data.normalizeWebUrl
import com.rich.chester_app.ui.screens.BackendConfigScreen
import com.rich.chester_app.ui.screens.LaunchSplashScreen
import com.rich.chester_app.ui.screens.SearchSection
import kotlinx.coroutines.launch

@Composable
fun JobAssistantApp(
    incomingCapture: CapturedPost?,
    onCaptureConsumed: () -> Unit,
    screenCaptureRequest: Int = 0,
    viewModel: JobAssistantViewModel = viewModel(),
) {
    val context = LocalContext.current
    val resources by rememberUpdatedState(LocalResources.current)
    val uiState by viewModel.uiState.collectAsState()
    val preferences = viewModel.preferences
    val snackbarHost = remember { SnackbarHostState() }
    val saveableStateHolder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()

    var screen by rememberSaveable { mutableStateOf(AppScreen.HOME) }
    val screenHistory = remember { mutableStateListOf<AppScreen>() }
    var applicationStatusFilter by rememberSaveable { mutableStateOf("pending_review") }
    var searchSection by rememberSaveable { mutableStateOf(SearchSection.SEARCH.name) }
    var managementSection by rememberSaveable { mutableStateOf("queue") }
    var browserUrl by rememberSaveable { mutableStateOf("") }
    var browserTitle by rememberSaveable { mutableStateOf("") }
    var browserWebView by remember { mutableStateOf<WebView?>(null) }
    var captureText by rememberSaveable { mutableStateOf("") }
    var captureSource by rememberSaveable { mutableStateOf("shared-text") }
    var captureEnabled by remember { mutableStateOf(preferences.captureEnabled) }
    var accessibilityEnabled by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }
    var accessibilityRecoveryHandled by rememberSaveable { mutableStateOf(false) }
    var vacancyFilter by rememberSaveable { mutableStateOf("all") }
    var vacancyRefreshRequest by remember { mutableIntStateOf(0) }
    var applicationQueueRefreshRequest by remember { mutableIntStateOf(0) }
    var emailRefreshRequest by remember { mutableIntStateOf(0) }
    var showCompatSplash by rememberSaveable {
        mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
    }

    fun navigateTo(destination: AppScreen) {
        if (screen == destination) return
        screenHistory.add(screen)
        screen = destination
    }

    fun selectTab(destination: AppScreen) {
        if (screen == destination) {
            if (destination == AppScreen.HOME) screenHistory.clear()
            return
        }
        if (destination == AppScreen.HOME) {
            screenHistory.clear()
            viewModel.selectVacancy(null)
        } else if (screen != AppScreen.DETAIL) {
            screenHistory.add(screen)
        }
        screen = destination
    }

    fun navigateBack() {
        if (screenHistory.isNotEmpty()) {
            screen = screenHistory.removeAt(screenHistory.lastIndex)
        } else if (screen != AppScreen.HOME) {
            screen = AppScreen.HOME
        }
        if (screen != AppScreen.DETAIL) viewModel.selectVacancy(null)
    }

    fun openInternalBrowser(url: String, title: String) {
        val normalized = normalizeWebUrl(url)
        if (normalized == null) {
            scope.launch {
                snackbarHost.showSnackbar(resources.getString(R.string.search_open_error))
            }
            return
        }
        val target = normalized.toUri()
        try {
            val colorSchemeParams = CustomTabColorSchemeParams.Builder()
                .setToolbarColor("#1C1B1F".toColorInt())
                .build()
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(true)
                .setShareState(CustomTabsIntent.SHARE_STATE_ON)
                .setDefaultColorSchemeParams(colorSchemeParams)
                .build()
            customTabsIntent.launchUrl(context, target)
        } catch (_: Exception) {
            browserUrl = normalized
            browserTitle = title.ifBlank { target.host.orEmpty() }
            navigateTo(AppScreen.BROWSER)
        }
    }

    fun openAccessibilitySettings() {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            openAccessibilitySettings()
        } else {
            scope.launch {
                snackbarHost.showSnackbar(
                    resources.getString(R.string.capture_notification_permission_required),
                )
            }
        }
    }
    val screenCaptureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        ScreenCapturePermission.update(
            resultCode = result.resultCode,
            data = if (result.resultCode == Activity.RESULT_OK) result.data else null,
        )
    }

    fun requestScreenCapturePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return
        if (ScreenCapturePermission.hasPermission()) return
        val manager = context.getSystemService(MediaProjectionManager::class.java) ?: return
        try {
            screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
        } catch (_: Exception) {
            scope.launch {
                snackbarHost.showSnackbar(
                    resources.getString(R.string.capture_screen_permission_required),
                )
            }
        }
    }

    LaunchedEffect(captureEnabled, accessibilityEnabled, screenCaptureRequest) {
        if (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            captureEnabled &&
            accessibilityEnabled &&
            !ScreenCapturePermission.hasPermission()
        ) {
            requestScreenCapturePermission()
        }
    }

    fun requestAccessibilitySettings() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openAccessibilitySettings()
        }
    }

    fun refreshAccessibilityState() {
        val enabled = isAccessibilityServiceEnabled(context)
        accessibilityEnabled = enabled
        if (enabled) {
            preferences.accessibilityServiceAuthorized = true
            preferences.lastAccessibilityRecoveryBuild =
                AccessibilityServiceRecovery.packageUpdateStamp(context)
            accessibilityRecoveryHandled = false
        }
    }

    fun recoverAccessibilityIfNeeded() {
        if (accessibilityEnabled || accessibilityRecoveryHandled) return
        if (!viewModel.backendConfigStore.isConfigured()) return
        if (!AccessibilityServiceRecovery.shouldAutoRecover(context, preferences)) return
        accessibilityRecoveryHandled = true
        AccessibilityServiceRecovery.markRecoveryAttempted(context, preferences)
        if (AccessibilityServiceRecovery.restoreProgrammatically(context)) {
            refreshAccessibilityState()
            return
        }
        scope.launch { snackbarHost.showSnackbar(resources.getString(R.string.capture_accessibility_recovery)) }
        requestAccessibilitySettings()
    }

    LaunchedEffect(uiState.backendConfigured, accessibilityEnabled) {
        if (uiState.backendConfigured) recoverAccessibilityIfNeeded()
    }

    fun recognizeImage(uri: Uri, sourceApp: String) {
        captureText = ""
        captureSource = sourceApp
        navigateTo(AppScreen.CAPTURE)
        viewModel.recognizeImage(uri)
    }

    BackHandler(enabled = screen != AppScreen.HOME || screenHistory.isNotEmpty()) {
        if (screen == AppScreen.BROWSER && browserWebView?.canGoBack() == true) {
            browserWebView?.goBack()
        } else {
            navigateBack()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHost.showSnackbar(
                resources.getString(
                    message.resId,
                    *message.args.toTypedArray(),
                ),
            )
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.loadCachedPublicSearch()
    }

    LaunchedEffect(viewModel) {
        viewModel.navEvents.collect { event ->
            when (event) {
                JobAssistantNavEvent.OpenDetail -> navigateTo(AppScreen.DETAIL)
                JobAssistantNavEvent.OpenHomeClearingStack -> {
                    screenHistory.clear()
                    screen = AppScreen.HOME
                }
                JobAssistantNavEvent.OpenManageQueue -> {
                    managementSection = "queue"
                    applicationStatusFilter = "pending_review"
                    selectTab(AppScreen.MANAGE)
                }
                JobAssistantNavEvent.OpenManageEmail -> {
                    managementSection = "email"
                    selectTab(AppScreen.MANAGE)
                }
                is JobAssistantNavEvent.CapturedTextReady -> {
                    captureText = event.text
                }
            }
        }
    }

    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) {
            onDispose {}
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    refreshAccessibilityState()
                    recoverAccessibilityIfNeeded()
                    if (viewModel.backendConfigStore.isConfigured()) {
                        viewModel.syncAll(showFeedback = false)
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    DisposableEffect(context, preferences) {
        val sharedPreferences = context.getSharedPreferences(
            AppPreferences.PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        )
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == AppPreferences.KEY_CAPTURE_ENABLED) {
                captureEnabled = preferences.captureEnabled
            }
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    LaunchedEffect(screen, vacancyRefreshRequest) {
        if (screen == AppScreen.HOME) {
            viewModel.loadVacancies()
        }
    }

    LaunchedEffect(
        screen,
        managementSection,
        applicationQueueRefreshRequest,
        applicationStatusFilter,
    ) {
        if (screen == AppScreen.MANAGE && managementSection == "queue") {
            viewModel.loadApplicationQueue(applicationStatusFilter)
        }
    }

    LaunchedEffect(screen, emailRefreshRequest, managementSection) {
        if (screen == AppScreen.MANAGE && managementSection == "email") {
            viewModel.loadEmailVacancies()
        }
    }

    LaunchedEffect(screen) {
        if (screen == AppScreen.SEARCH) {
            if (uiState.rolesLoadFailed) {
                viewModel.loadRoles()
            }
            viewModel.loadCustomSearches()
        }
        if (screen == AppScreen.CV_LIBRARY) {
            viewModel.loadCvs()
        }
    }

    LaunchedEffect(incomingCapture) {
        incomingCapture?.let { captured ->
            if (captured.imageUri != null) {
                recognizeImage(
                    uri = captured.imageUri,
                    sourceApp = captured.sourceApp,
                )
            } else {
                captureText = CaptureTextExtractor
                    .extractPostText(captured.text)
                    .ifBlank { captured.text }
                captureSource = captured.sourceApp
                navigateTo(AppScreen.CAPTURE)
            }
            onCaptureConsumed()
        }
    }

    val screenTitle = when (screen) {
        AppScreen.HOME -> stringResource(R.string.home_title)
        AppScreen.SEARCH -> stringResource(R.string.search_title)
        AppScreen.MANAGE -> stringResource(R.string.manage_title)
        AppScreen.BROWSER -> browserTitle.ifBlank { stringResource(R.string.browser_title) }
        AppScreen.CAPTURE -> stringResource(R.string.capture_title)
        AppScreen.SETTINGS -> stringResource(R.string.settings_title)
        AppScreen.DETAIL -> {
            val position = uiState.selectedVacancy?.position.orEmpty()
            position.ifBlank { stringResource(R.string.detail_title) }
        }
        AppScreen.CV_LIBRARY -> stringResource(R.string.cv_title)
        AppScreen.POLICIES -> stringResource(R.string.policies_title)
        AppScreen.BACKEND_CONFIG -> stringResource(R.string.backend_config_title)
    }

    AssistantTheme {
        if (!uiState.backendConfigured) {
            Box(Modifier.fillMaxSize()) {
                BackendConfigScreen(
                    initialConfig = remember { viewModel.apiClient.currentConfig() },
                    saving = uiState.savingBackendConfig,
                    saveFailed = uiState.backendConfigError,
                    isOnboarding = true,
                    onSave = viewModel::saveBackendConfig,
                    onCancel = null,
                )
                if (showCompatSplash) {
                    LaunchSplashScreen(
                        onAnimationFinished = { showCompatSplash = false },
                    )
                }
            }
        } else Box(Modifier.fillMaxSize()) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHost) },
                topBar = {
                    AppTopBar(
                        screen = screen,
                        screenTitle = screenTitle,
                        syncing = uiState.syncing,
                        pendingSyncCount = uiState.pendingSyncCount,
                        syncRequired = uiState.syncRequired,
                        onNavigateBack = ::navigateBack,
                        onSyncNow = { viewModel.syncAll() },
                    )
                },
                bottomBar = {
                    AppBottomNavigationBar(
                        screen = screen,
                        onSelectTab = { destination ->
                            if (destination == AppScreen.SEARCH) {
                                searchSection = SearchSection.SEARCH.name
                            }
                            selectTab(destination)
                        },
                        onRefreshAccessibility = {
                            refreshAccessibilityState()
                        },
                    )
                },
            ) { innerPadding ->
                AppScreenContent(
                    screen = screen,
                    innerPadding = innerPadding,
                    uiState = uiState,
                    viewModel = viewModel,
                    preferences = preferences,
                    saveableStateHolder = saveableStateHolder,
                    captureEnabled = captureEnabled,
                    accessibilityEnabled = accessibilityEnabled,
                    vacancyFilter = vacancyFilter,
                    searchSection = searchSection,
                    managementSection = managementSection,
                    applicationStatusFilter = applicationStatusFilter,
                    browserUrl = browserUrl,
                    captureText = captureText,
                    captureSource = captureSource,
                    onVacancyFilterChange = { vacancyFilter = it },
                    onCaptureToggle = {
                        captureEnabled = it
                        preferences.captureEnabled = it
                        if (!it) ScreenCapturePermission.clear()
                    },
                    onRequestAccessibilitySettings = ::requestAccessibilitySettings,
                    onRefreshVacancies = { vacancyRefreshRequest += 1 },
                    onRefreshCvs = { viewModel.loadCvs() },
                    onNavigateTo = ::navigateTo,
                    onSelectTopLevelTab = ::selectTab,
                    onOpenInternalBrowser = ::openInternalBrowser,
                    onSearchSectionChange = { searchSection = it },
                    onManagementSectionChange = { managementSection = it },
                    onApplicationStatusFilterChange = { applicationStatusFilter = it },
                    onRefreshApplicationQueue = { applicationQueueRefreshRequest += 1 },
                    onRefreshEmailVacancies = { emailRefreshRequest += 1 },
                    onBrowserTitleChanged = { browserTitle = it },
                    onBrowserWebViewChanged = { browserWebView = it },
                    onCaptureTextChange = { captureText = it },
                    onRecognizeImage = ::recognizeImage,
                    onNavigateBack = ::navigateBack,
                )
            }
            if (showCompatSplash) {
                LaunchSplashScreen(
                    onAnimationFinished = { showCompatSplash = false },
                )
            }
        }
    }
}
