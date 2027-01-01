package com.rich.chester_app.ui

import android.net.Uri
import android.webkit.WebView
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier
import com.rich.chester_app.data.AppPreferences
import com.rich.chester_app.ui.components.SwipeNavigationBox
import com.rich.chester_app.ui.screens.BackendConfigScreen
import com.rich.chester_app.ui.screens.CaptureScreen
import com.rich.chester_app.ui.screens.CvLibraryScreen
import com.rich.chester_app.ui.screens.HomeScreen
import com.rich.chester_app.ui.screens.InternalBrowserScreen
import com.rich.chester_app.ui.screens.ManageScreen
import com.rich.chester_app.ui.screens.PoliciesScreen
import com.rich.chester_app.ui.screens.SearchJobsScreen
import com.rich.chester_app.ui.screens.SearchSection
import com.rich.chester_app.ui.screens.SettingsScreen
import com.rich.chester_app.ui.screens.VacancyDetailScreen

@Composable
internal fun AppScreenContent(
    screen: AppScreen,
    innerPadding: PaddingValues,
    uiState: JobAssistantUiState,
    viewModel: JobAssistantViewModel,
    preferences: AppPreferences,
    saveableStateHolder: SaveableStateHolder,
    captureEnabled: Boolean,
    accessibilityEnabled: Boolean,
    vacancyFilter: String,
    searchSection: String,
    managementSection: String,
    applicationStatusFilter: String,
    browserUrl: String,
    captureText: String,
    captureSource: String,
    onVacancyFilterChange: (String) -> Unit,
    onCaptureToggle: (Boolean) -> Unit,
    onRequestAccessibilitySettings: () -> Unit,
    onRefreshVacancies: () -> Unit,
    onRefreshCvs: () -> Unit,
    onNavigateTo: (AppScreen) -> Unit,
    onSelectTopLevelTab: (AppScreen) -> Unit,
    onOpenInternalBrowser: (String, String) -> Unit,
    onSearchSectionChange: (String) -> Unit,
    onManagementSectionChange: (String) -> Unit,
    onApplicationStatusFilterChange: (String) -> Unit,
    onRefreshApplicationQueue: () -> Unit,
    onRefreshEmailVacancies: () -> Unit,
    onBrowserTitleChanged: (String) -> Unit,
    onBrowserWebViewChanged: (WebView?) -> Unit,
    onCaptureTextChange: (String) -> Unit,
    onRecognizeImage: (Uri, String) -> Unit,
    onNavigateBack: () -> Unit,
) {
    LaunchedEffect(
        screen,
        uiState.clearingLocalCache,
        uiState.clearingLocalData,
        uiState.lastSyncAt,
        uiState.cvs.size,
    ) {
        if (screen == AppScreen.SETTINGS) viewModel.refreshStorageUsage()
    }
                when (screen) {
                    AppScreen.HOME -> SwipeNavigationBox(
                        onSwipeLeft = {
                            onSearchSectionChange(SearchSection.SEARCH.name)
                            onSelectTopLevelTab(AppScreen.SEARCH)
                        },
                        onSwipeRight = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        HomeScreen(
                            vacancies = uiState.vacancies,
                            captureEnabled = captureEnabled,
                            accessibilityEnabled = accessibilityEnabled,
                            loading = uiState.loadingVacancies,
                            error = uiState.vacanciesError,
                            filter = vacancyFilter,
                            onFilterChange = onVacancyFilterChange,
                            onCaptureToggle = {
                                onCaptureToggle(it)
                            },
                            onEnableAccessibility = onRequestAccessibilitySettings,
                            onRefresh = onRefreshVacancies,
                            onCapture = {
                                onNavigateTo(AppScreen.CAPTURE)
                            },
                            onVacancyClick = {
                                viewModel.selectVacancy(it)
                                onNavigateTo(AppScreen.DETAIL)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    AppScreen.SEARCH -> saveableStateHolder.SaveableStateProvider(
                        key = "public-job-search",
                    ) {
                        SearchJobsScreen(
                            response = uiState.publicSearchResponse,
                            loading = uiState.searchingPublicJobs,
                            error = uiState.publicSearchError,
                            hasSearched = uiState.hasSearchedPublicJobs,
                            roles = uiState.roles,
                            language = preferences.language,
                            rolesLoadFailed = uiState.rolesLoadFailed,
                            searches = uiState.customSearches,
                            loadingSearches = uiState.loadingCustomSearches,
                            searchesError = uiState.customSearchesError,
                            runningSearchId = uiState.runningCustomSearchId,
                            runsBySearch = uiState.customSearchRuns,
                            loadingRunsId = uiState.loadingCustomSearchRunsId,
                            runsErrorId = uiState.customSearchRunsErrorId,
                            onCreateCustomRole = viewModel::createCustomRole,
                            onSearch = viewModel::searchPublicJobs,
                            onSaveCustomSearch = viewModel::saveCustomSearch,
                            onRefreshSearches = viewModel::loadCustomSearches,
                            onDeleteCustomSearch = viewModel::deleteCustomSearch,
                            onToggleCustomSearch = viewModel::setCustomSearchEnabled,
                            onRunCustomSearch = viewModel::runCustomSearch,
                            onLoadCustomSearchRuns = viewModel::loadCustomSearchRuns,
                            queuedJobIds = uiState.queuedJobIds,
                            queueingJobId = uiState.queueingJobId,
                            onQueueJob = { job, role, query, workplace, location, type, excludeEn ->
                                viewModel.queueSearchJob(
                                    job = job,
                                    role = role,
                                    query = query,
                                    workplace = workplace,
                                    location = location,
                                    employmentType = type,
                                    excludeEnglish = excludeEn,
                                )
                            },
                            onQueueSavedSearchJob = { job, search ->
                                viewModel.queueSearchJob(
                                    job = job,
                                    role = job.role.ifBlank { search.role },
                                    query = search.query,
                                    workplace = search.workplace,
                                    location = search.location,
                                    employmentType = search.employmentType,
                                    excludeEnglish = search.excludeEnglish,
                                )
                            },
                            onOpenJob = onOpenInternalBrowser,
                            selectedSectionName = searchSection,
                            onSectionChange = onSearchSectionChange,
                            onNavigateToPreviousTopLevel = {
                                onSelectTopLevelTab(AppScreen.HOME)
                            },
                            onNavigateToNextTopLevel = {
                                onManagementSectionChange("queue")
                                onSelectTopLevelTab(AppScreen.MANAGE)
                            },
                            modifier = Modifier.padding(innerPadding),
                        )
                    }

                    AppScreen.MANAGE -> ManageScreen(
                        queueItems = uiState.applicationQueue,
                        queueLoading = uiState.loadingApplicationQueue,
                        queueError = uiState.applicationQueueError,
                        statusFilter = applicationStatusFilter,
                        onStatusFilterChange = onApplicationStatusFilterChange,
                        onRefreshQueue = onRefreshApplicationQueue,
                        onUpdateApplicationStatus = { item, status ->
                            viewModel.updateApplicationStatus(
                                item = item,
                                status = status,
                                statusFilter = applicationStatusFilter,
                            )
                        },
                        onOpenQueueItem = { item ->
                            onOpenInternalBrowser(
                                item.applicationUrl.ifBlank { item.url },
                                item.title,
                            )
                        },
                        emailVacancies = uiState.emailVacancies,
                        cvs = uiState.cvs,
                        roles = uiState.roles,
                        language = preferences.language,
                        emailLoading = uiState.loadingEmailVacancies,
                        emailError = uiState.emailVacanciesError,
                        emailDraft = uiState.emailDraft,
                        emailDraftLoadingId = uiState.emailDraftLoadingId,
                        focusedEmailJobId = uiState.focusedEmailJobId,
                        selectingCvJobId = uiState.selectingCvJobId,
                        sendingEmail = uiState.sendingEmail,
                        emailSendError = uiState.emailSendError,
                        onRefreshEmailVacancies = onRefreshEmailVacancies,
                        onCreateEmailDraft = viewModel::createEmailDraft,
                        onSelectCv = viewModel::selectCvForDraft,
                        onSendEmail = viewModel::sendEmail,
                        onCloseEmailDraft = viewModel::closeEmailDraft,
                        onOpenCvLibrary = { onNavigateTo(AppScreen.CV_LIBRARY) },
                        selectedSection = managementSection,
                        onSectionSelected = onManagementSectionChange,
                        onSwipeToPreviousTopLevel = {
                            onSearchSectionChange(SearchSection.SAVED.name)
                            onSelectTopLevelTab(AppScreen.SEARCH)
                        },
                        onSwipeToNextTopLevel = {
                            onSelectTopLevelTab(AppScreen.CAPTURE)
                        },
                        modifier = Modifier.padding(innerPadding),
                    )

                    AppScreen.BROWSER -> InternalBrowserScreen(
                        url = browserUrl,
                        onPageTitleChanged = onBrowserTitleChanged,
                        onWebViewChanged = onBrowserWebViewChanged,
                        modifier = Modifier.padding(innerPadding),
                    )

                    AppScreen.CAPTURE -> SwipeNavigationBox(
                        onSwipeLeft = {
                            onSelectTopLevelTab(AppScreen.SETTINGS)
                        },
                        onSwipeRight = {
                            onManagementSectionChange("email")
                            onSelectTopLevelTab(AppScreen.MANAGE)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        CaptureScreen(
                            initialText = captureText,
                            sourceApp = captureSource,
                            loading = uiState.savingCapture,
                            recognizingImage = uiState.recognizingImage,
                            onCaptureTextChange = onCaptureTextChange,
                            onImageSelected = { uri -> onRecognizeImage(uri, "image-picker") },
                            onSubmit = { text ->
                                viewModel.submitCapture(
                                    text = text,
                                    sourceApp = captureSource,
                                )
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    AppScreen.CV_LIBRARY -> CvLibraryScreen(
                        cvs = uiState.cvs,
                        roles = uiState.roles,
                        language = preferences.language,
                        loading = uiState.loadingCvs,
                        error = uiState.cvsError,
                        saving = uiState.savingCv,
                        syncingCvId = uiState.syncingCvId,
                        onImport = viewModel::importCvs,
                        onSync = viewModel::syncCv,
                        onDelete = viewModel::deleteCv,
                        onRefresh = onRefreshCvs,
                        modifier = Modifier.padding(innerPadding),
                        localCvFile = viewModel::localCvFile,
                    )

                    AppScreen.SETTINGS -> SwipeNavigationBox(
                        onSwipeLeft = null,
                        onSwipeRight = {
                            onSelectTopLevelTab(AppScreen.CAPTURE)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        SettingsScreen(
                            preferences = preferences,
                            accessibilityEnabled = accessibilityEnabled,
                            connectionStatus = uiState.backendConnectionStatus,
                            connectionError = uiState.backendConnectionError,
                            offlineMode = uiState.offlineMode,
                            pendingSyncCount = uiState.pendingSyncCount,
                            syncRequired = uiState.syncRequired,
                            lastSyncAt = uiState.lastSyncAt,
                            cacheSizeBytes = uiState.cacheSizeBytes,
                            appDataSizeBytes = uiState.appDataSizeBytes,
                            syncing = uiState.syncing,
                            clearingLocalCache = uiState.clearingLocalCache,
                            clearingLocalData = uiState.clearingLocalData,
                            cvCount = uiState.cvs.size,
                            onOpenCvLibrary = { onNavigateTo(AppScreen.CV_LIBRARY) },
                            onOpenBackendConfig = { onNavigateTo(AppScreen.BACKEND_CONFIG) },
                            onCheckConnection = viewModel::checkBackendConnection,
                            onSyncNow = { viewModel.syncAll() },
                            onClearCache = viewModel::clearLocalCache,
                            onClearLocalData = viewModel::clearLocalData,
                            onAccessibilitySettings = onRequestAccessibilitySettings,
                            onOpenPolicies = { onNavigateTo(AppScreen.POLICIES) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    AppScreen.BACKEND_CONFIG -> BackendConfigScreen(
                        initialConfig = androidx.compose.runtime.remember {
                            viewModel.apiClient.currentConfig()
                        },
                        saving = uiState.savingBackendConfig,
                        saveFailed = uiState.backendConfigError,
                        isOnboarding = false,
                        onSave = viewModel::saveBackendConfig,
                        onCancel = onNavigateBack,
                        modifier = Modifier.padding(innerPadding),
                    )

                    AppScreen.POLICIES -> PoliciesScreen(
                        modifier = Modifier.padding(innerPadding),
                    )

                    AppScreen.DETAIL -> uiState.selectedVacancy?.let { vacancy ->
                        VacancyDetailScreen(
                            vacancy = vacancy,
                            roles = uiState.roles,
                            cvs = uiState.cvs,
                            language = preferences.language,
                            saving = uiState.savingVacancy,
                            preparingEmail = uiState.preparingCapturedEmailId == vacancy.id,
                            onOpenLink = { url ->
                                onOpenInternalBrowser(url, vacancy.position.ifBlank { vacancy.role })
                            },
                            onPrepareEmail = { viewModel.prepareCapturedEmail(vacancy) },
                            onSave = { edit -> viewModel.updateCapturedVacancy(vacancy.id, edit) },
                            onStatusChange = { status ->
                                viewModel.updateVacancyStatus(vacancy, status)
                            },
                            onDelete = { viewModel.deleteVacancy(vacancy) },
                            modifier = Modifier.padding(innerPadding),
                        )
                    }
                }
}
