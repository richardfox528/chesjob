package com.rich.chester_app.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rich.chester_app.R
import com.rich.chester_app.data.AppPreferences
import com.rich.chester_app.data.CaptureTextExtractor
import com.rich.chester_app.data.CustomRoleDraft
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.DeviceCvRepository
import com.rich.chester_app.data.ImageTextRecognizer
import com.rich.chester_app.backend.BackendEnvironment
import com.rich.chester_app.backend.SecureBackendConfigStore
import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.Vacancy
import com.rich.chester_app.data.VacancyEdit
import com.rich.chester_app.data.api.StatusUpdateRequestDto
import com.rich.chester_app.data.api.VacancyEditRequestDto
import com.rich.chester_app.data.applyEdit
import com.rich.chester_app.data.local.LocalDataStore
import com.rich.chester_app.data.sync.SyncManager
import com.rich.chester_app.ui.screens.BackendConnectionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class JobAssistantViewModel(application: Application) : AndroidViewModel(application) {
    internal val apiClient = JobApiClient(application)
    internal val cvRepository = DeviceCvRepository(application)
    internal val localStore = LocalDataStore(application)
    internal val syncManager = SyncManager(apiClient, localStore)
    internal var currentQueueFilter: String = "pending_review"
    private val imageTextRecognizer = ImageTextRecognizer(application)
    val backendConfigStore = SecureBackendConfigStore(application)
    val preferences = AppPreferences(application)

    private val configuredAtStartup = backendConfigStore.isConfigured()

    private val _uiState = MutableStateFlow(
        JobAssistantUiState(
            connectionSaved = configuredAtStartup,
            backendConfigured = configuredAtStartup,
        ),
    )
    val uiState: StateFlow<JobAssistantUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    private val _navEvents = MutableSharedFlow<JobAssistantNavEvent>(extraBufferCapacity = 8)
    val navEvents: SharedFlow<JobAssistantNavEvent> = _navEvents.asSharedFlow()

    private var imageRecognitionJob: Job? = null
    private var imageRecognitionRequest = 0

    internal val reachabilityMutex = Mutex()
    @Volatile internal var backendReachable: Boolean? = null
    @Volatile internal var backendReachabilityCheckedAt: Long = 0L
    internal val syncInFlight = AtomicBoolean(false)

    init {
        viewModelScope.launch {
            if (!configuredAtStartup) return@launch
            primeLocalState()
            if (!isSyncActive() && ensureBackendReachable()) {
                syncAll(showFeedback = false)
            }
        }
    }

    fun selectVacancy(vacancy: Vacancy?) {
        _uiState.update { it.copy(selectedVacancy = vacancy) }
    }

    fun closeEmailDraft() {
        _uiState.update {
            it.copy(
                emailDraft = null,
                emailSendError = false,
                focusedEmailJobId = null,
            )
        }
    }

    fun localCvFile(cv: CvMetadata): File? =
        cvRepository.existingFile(cv.cvId, cv.role)

    fun saveBackendConfig(environment: BackendEnvironment) {
        viewModelScope.launch {
            updateState {
                it.copy(savingBackendConfig = true, backendConfigError = false)
            }
            try {
                withContext(Dispatchers.IO) {
                    apiClient.saveBackendConfig(environment)
                }
                updateState {
                    it.copy(
                        savingBackendConfig = false,
                        backendConfigured = true,
                        connectionSaved = true,
                        backendConfigError = false,
                        backendConnectionStatus = BackendConnectionStatus.ACTIVE,
                        backendConnectionError = null,
                        offlineMode = false,
                    )
                }
                emitMessage(R.string.settings_backend_config_saved)
                primeLocalState()
                syncAll(showFeedback = false)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Failed to save local backend configuration.", exception)
                updateState {
                    it.copy(savingBackendConfig = false, backendConfigError = true)
                }
                emitMessage(R.string.settings_backend_config_error)
            }
        }
    }

    fun createCustomRole(draft: CustomRoleDraft) {
        viewModelScope.launch {
            try {
                apiClient.createCustomRole(draft)
                loadRoles()
                emitMessage(R.string.search_custom_role_created)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Failed to create custom role.", exception)
                emitMessage(R.string.search_custom_role_error)
            }
        }
    }

    fun updateCapturedVacancy(vacancyId: String, edit: VacancyEdit) {
        viewModelScope.launch {
            _uiState.update { it.copy(savingVacancy = true) }
            try {
                val updated = apiClient.updateCapturedVacancy(vacancyId, edit)
                localStore.upsertVacancy(updated)
                _uiState.update { state ->
                    state.copy(
                        selectedVacancy = updated,
                        vacancies = state.vacancies.map { if (it.id == updated.id) updated else it },
                        offlineMode = false,
                    )
                }
                emitMessage(R.string.detail_edit_saved)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Failed to update captured vacancy.", exception)
                if (!exception.isPermanentClientError()) {
                    val base = _uiState.value.selectedVacancy?.takeIf { it.id == vacancyId }
                        ?: localStore.listVacancies().firstOrNull { it.id == vacancyId }
                    if (base != null) {
                        val updated = base.applyEdit(edit)
                        localStore.upsertVacancy(updated)
                        enqueuePendingOperation(
                            LocalDataStore.OP_VACANCY_UPDATE,
                            vacancyId,
                            JobApiClient.json.encodeToString(
                                VacancyEditRequestDto.fromDomain(edit),
                            ),
                        )
                        _uiState.update { state ->
                            state.copy(
                                selectedVacancy = updated,
                                vacancies = state.vacancies.map {
                                    if (it.id == updated.id) updated else it
                                },
                            )
                        }
                        emitMessage(R.string.detail_edit_saved_offline)
                        return@launch
                    }
                }
                emitMessage(R.string.detail_edit_error)
            } finally {
                _uiState.update { it.copy(savingVacancy = false) }
            }
        }
    }

    fun updateVacancyStatus(vacancy: Vacancy, status: String) {
        viewModelScope.launch {
            try {
                val updated = apiClient.updateStatus(vacancy, status)
                localStore.upsertVacancy(updated)
                _uiState.update { state ->
                    state.copy(
                        selectedVacancy = updated,
                        vacancies = state.vacancies.map { if (it.id == updated.id) updated else it },
                        offlineMode = false,
                    )
                }
                emitMessage(R.string.detail_status_saved)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Failed to update vacancy status.", exception)
                if (!exception.isPermanentClientError()) {
                    val updated = vacancy.copy(status = status)
                    localStore.upsertVacancy(updated)
                    enqueuePendingOperation(
                        LocalDataStore.OP_VACANCY_STATUS,
                        vacancy.id,
                        JobApiClient.json.encodeToString(StatusUpdateRequestDto(status)),
                    )
                    _uiState.update { state ->
                        state.copy(
                            selectedVacancy = updated,
                            vacancies = state.vacancies.map {
                                if (it.id == updated.id) updated else it
                            },
                        )
                    }
                    emitMessage(R.string.detail_status_saved_offline)
                    return@launch
                }
                emitMessage(R.string.detail_update_error)
            }
        }
    }

    fun deleteVacancy(vacancy: Vacancy) {
        viewModelScope.launch {
            try {
                apiClient.deleteCapturedVacancy(vacancy.id)
                localStore.deleteVacancy(vacancy.id)
                _uiState.update { state ->
                    state.copy(
                        vacancies = state.vacancies.filterNot { it.id == vacancy.id },
                        selectedVacancy = null,
                        offlineMode = false,
                    )
                }
                _navEvents.tryEmit(JobAssistantNavEvent.OpenHomeClearingStack)
                emitMessage(R.string.detail_delete_saved)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Failed to delete vacancy.", exception)
                if (!exception.isPermanentClientError()) {
                    localStore.deleteVacancy(vacancy.id)
                    enqueuePendingOperation(LocalDataStore.OP_VACANCY_DELETE, vacancy.id)
                    _uiState.update { state ->
                        state.copy(
                            vacancies = state.vacancies.filterNot { it.id == vacancy.id },
                            selectedVacancy = null,
                        )
                    }
                    _navEvents.tryEmit(JobAssistantNavEvent.OpenHomeClearingStack)
                    emitMessage(R.string.detail_delete_saved_offline)
                    return@launch
                }
                emitMessage(R.string.detail_delete_error)
            }
        }
    }

    fun submitCapture(text: String, sourceApp: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(savingCapture = true) }
            try {
                val saved = apiClient.capturePost(
                    capturedText = text,
                    sourceApp = sourceApp,
                    language = preferences.language,
                )
                _uiState.update { it.copy(selectedVacancy = saved) }
                _navEvents.tryEmit(JobAssistantNavEvent.CapturedTextReady(""))
                _navEvents.tryEmit(JobAssistantNavEvent.OpenDetail)
                emitMessage(R.string.capture_saved)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Failed to save captured vacancy.", exception)
                val isEmailError = exception.message.orEmpty().lowercase().contains("email")
                emitMessage(
                    if (isEmailError) R.string.capture_email_error
                    else R.string.capture_error,
                )
            } finally {
                _uiState.update { it.copy(savingCapture = false) }
            }
        }
    }

    fun recognizeImage(uri: Uri) {
        imageRecognitionRequest += 1
        val requestId = imageRecognitionRequest
        imageRecognitionJob?.cancel()
        _uiState.update { it.copy(recognizingImage = true) }
        imageRecognitionJob = viewModelScope.launch {
            try {
                val recognition = imageTextRecognizer.recognize(uri)
                if (requestId != imageRecognitionRequest) return@launch
                val extractedText = CaptureTextExtractor.extractPostText(recognition.text)
                if (extractedText.isBlank()) {
                    emitMessage(
                        if (recognition.enhancementWarning) {
                            R.string.capture_ocr_enhancement_failed
                        } else {
                            R.string.capture_ocr_empty
                        },
                    )
                } else {
                    _navEvents.tryEmit(JobAssistantNavEvent.CapturedTextReady(extractedText))
                    emitMessage(
                        if (recognition.enhancementWarning) {
                            R.string.capture_ocr_enhancement_warning
                        } else {
                            R.string.capture_ocr_success
                        },
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Image text recognition failed.", exception)
                if (requestId == imageRecognitionRequest) {
                    emitMessage(R.string.capture_ocr_error)
                }
            } finally {
                if (requestId == imageRecognitionRequest) {
                    _uiState.update { it.copy(recognizingImage = false) }
                    imageRecognitionJob = null
                }
            }
        }
    }

    internal fun updateState(transform: (JobAssistantUiState) -> JobAssistantUiState) {
        _uiState.update(transform)
    }

    internal fun emitMessage(@StringRes resId: Int, vararg args: String) {
        _messages.tryEmit(UiMessage(resId = resId, args = args.toList()))
    }

    internal fun emitNav(event: JobAssistantNavEvent) {
        _navEvents.tryEmit(event)
    }

    companion object {
        private const val TAG = "JobAssistantViewModel"
    }
}

data class UiMessage(
    @StringRes val resId: Int,
    val args: List<String> = emptyList(),
)
