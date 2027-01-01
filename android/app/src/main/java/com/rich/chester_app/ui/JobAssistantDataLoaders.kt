package com.rich.chester_app.ui

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.RoleDefinition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val TAG = "JobAssistantLoaders"

fun JobAssistantViewModel.loadVacancies() {
    viewModelScope.launch {
        updateState { it.copy(loadingVacancies = true, vacanciesError = false) }
        val cached = try {
            localStore.listVacancies()
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to read cached vacancies.", exception)
            emptyList()
        }
        updateState { state ->
            state.copy(
                vacancies = cached.ifEmpty { state.vacancies },
                vacanciesError = false,
            )
        }
        if (isSyncActive()) {
            updateState { it.copy(loadingVacancies = false) }
            return@launch
        }
        if (!ensureBackendReachable()) {
            updateState {
                it.copy(
                    loadingVacancies = false,
                    vacanciesError = cached.isEmpty() && it.vacancies.isEmpty(),
                )
            }
            return@launch
        }
        try {
            val items = apiClient.listVacancies()
            localStore.cacheVacancies(items)
            markBackendReachable()
            updateState {
                it.copy(
                    vacancies = items,
                    vacanciesError = false,
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to load vacancies.", exception)
            markBackendUnreachable(exception)
            updateState {
                it.copy(
                    vacanciesError = cached.isEmpty() && it.vacancies.isEmpty(),
                )
            }
        } finally {
            updateState { it.copy(loadingVacancies = false) }
        }
    }
}

fun JobAssistantViewModel.checkBackendConnection() {
    viewModelScope.launch {
        checkBackendConnectionFresh()
    }
}

fun JobAssistantViewModel.loadCachedPublicSearch() {
    if (uiState.value.publicSearchResponse != null || uiState.value.hasSearchedPublicJobs) return
    viewModelScope.launch {
        val cached = runCatching { localStore.getLastSearchResponse() }.getOrNull()
            ?: return@launch
        updateState { state ->
            if (state.publicSearchResponse != null || state.hasSearchedPublicJobs) {
                state
            } else {
                state.copy(
                    publicSearchResponse = cached,
                    hasSearchedPublicJobs = true,
                )
            }
        }
    }
}

internal fun Exception.connectionErrorMessage(): String =
    message
        ?.lineSequence()
        ?.map { it.trim() }
        ?.firstOrNull { it.isNotEmpty() }
        ?.take(300)
        ?: "Local storage check failed."

internal suspend fun JobAssistantViewModel.renderLocalQueue(statusFilter: String) {
    val cached = runCatching { localStore.listApplicationQueue() }.getOrElse { emptyList() }
    val filtered = if (statusFilter.isBlank()) cached else cached.filter { it.status == statusFilter }
    updateState { state ->
        state.copy(
            applicationQueue = filtered,
            queuedJobIds = state.queuedJobIds + cached.map { it.jobId },
        )
    }
}

fun JobAssistantViewModel.loadApplicationQueue(statusFilter: String) {
    currentQueueFilter = statusFilter
    viewModelScope.launch {
        updateState {
            it.copy(
                loadingApplicationQueue = true,
                applicationQueueError = false,
            )
        }
        renderLocalQueue(statusFilter)
        val cached = runCatching { localStore.listApplicationQueue() }.getOrElse { emptyList() }
        if (isSyncActive()) {
            updateState { it.copy(loadingApplicationQueue = false) }
            return@launch
        }
        if (!ensureBackendReachable()) {
            updateState {
                it.copy(
                    loadingApplicationQueue = false,
                    applicationQueueError = cached.isEmpty(),
                )
            }
            return@launch
        }
        try {
            val items = apiClient.listApplicationQueue(null).items
            localStore.cacheApplicationQueue(items)
            markBackendReachable()
            renderLocalQueue(statusFilter)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to load application queue.", exception)
            markBackendUnreachable(exception)
            updateState {
                it.copy(
                    applicationQueueError = cached.isEmpty(),
                )
            }
        } finally {
            updateState { it.copy(loadingApplicationQueue = false) }
        }
    }
}

fun JobAssistantViewModel.loadEmailVacancies() {
    viewModelScope.launch {
        updateState {
            it.copy(
                loadingEmailVacancies = true,
                emailVacanciesError = false,
            )
        }
        val cached = runCatching { localStore.listEmailVacancies() }.getOrElse { emptyList() }
        updateState { state ->
            state.copy(
                emailVacancies = cached.ifEmpty { state.emailVacancies },
                emailVacanciesError = false,
            )
        }
        if (isSyncActive()) {
            updateState { it.copy(loadingEmailVacancies = false) }
            return@launch
        }
        if (!ensureBackendReachable()) {
            updateState {
                it.copy(
                    loadingEmailVacancies = false,
                    emailVacanciesError = cached.isEmpty() && it.emailVacancies.isEmpty(),
                )
            }
            return@launch
        }
        try {
            val items = apiClient.listEmailVacancies()
            localStore.cacheEmailVacancies(items)
            markBackendReachable()
            updateState {
                it.copy(
                    emailVacancies = items,
                    emailVacanciesError = false,
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to load email vacancies.", exception)
            markBackendUnreachable(exception)
            updateState {
                it.copy(
                    emailVacanciesError = cached.isEmpty() && it.emailVacancies.isEmpty(),
                )
            }
        } finally {
            updateState { it.copy(loadingEmailVacancies = false) }
        }
    }
}

fun JobAssistantViewModel.loadRoles() {
    viewModelScope.launch {
        val cached = runCatching { localStore.listRoles() }.getOrElse { emptyList() }
        if (cached.isNotEmpty()) {
            updateState { state ->
                state.copy(
                    roles = cached,
                    rolesLoadFailed = false,
                )
            }
        }
        if (isSyncActive()) return@launch
        if (!ensureBackendReachable()) {
            updateState { state ->
                state.copy(
                    roles = state.roles.ifEmpty {
                        cached.ifEmpty { RoleDefinition.fallbackRoles() }
                    },
                    rolesLoadFailed = cached.isEmpty(),
                )
            }
            return@launch
        }
        try {
            val loaded = apiClient.listRoles()
            localStore.cacheRoles(loaded)
            markBackendReachable()
            updateState { state ->
                state.copy(
                    roles = loaded.ifEmpty { cached.ifEmpty { RoleDefinition.fallbackRoles() } },
                    rolesLoadFailed = loaded.isEmpty(),
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to load roles.", exception)
            markBackendUnreachable(exception)
            updateState { state ->
                state.copy(
                    roles = state.roles.ifEmpty {
                        cached.ifEmpty { RoleDefinition.fallbackRoles() }
                    },
                    rolesLoadFailed = cached.isEmpty(),
                )
            }
        }
    }
}

fun JobAssistantViewModel.loadCvs() {
    viewModelScope.launch {
        loadCvsInternal()
    }
}

internal suspend fun JobAssistantViewModel.loadCvsInternal() {
    updateState { it.copy(loadingCvs = true, cvsError = false) }
    try {
        val local = cvRepository.list()
        val cachedBackend = runCatching { localStore.listCvs() }.getOrElse { emptyList() }
        updateState { state ->
            state.copy(
                cvs = mergeCvMetadata(local, cachedBackend),
            )
        }
        if (isSyncActive()) return
        if (!ensureBackendReachable()) {
            updateState {
                it.copy(cvsError = cachedBackend.isEmpty() && local.isEmpty())
            }
            return
        }
        var backend: List<CvMetadata> = try {
            apiClient.listCvs()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to fetch backend CV metadata.", exception)
            markBackendUnreachable(exception)
            updateState {
                it.copy(cvsError = cachedBackend.isEmpty() && local.isEmpty())
            }
            cachedBackend
        }
        if (backend !== cachedBackend) {
            markBackendReachable()
            val backendIds = backend.mapTo(mutableSetOf()) { it.cvId }
            val missingLocal = local.filter { it.cvId !in backendIds }
            if (missingLocal.isNotEmpty()) {
                val synced = syncLocalCvMetadata(missingLocal)
                if (synced.isNotEmpty()) {
                    val syncedIds = synced.mapTo(mutableSetOf()) { it.cvId }
                    backend = backend.filterNot { it.cvId in syncedIds } + synced
                }
            }
            localStore.cacheCvs(backend)
        }
        updateState { it.copy(cvs = mergeCvMetadata(local, backend)) }
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        Log.w(TAG, "Failed to load local CVs.", exception)
        updateState { it.copy(cvsError = true) }
    } finally {
        updateState { it.copy(loadingCvs = false) }
    }
}

internal fun mergeCvMetadata(
    local: List<CvMetadata>,
    backend: List<CvMetadata>,
): List<CvMetadata> {
    val backendIds = backend.map { it.cvId }.toSet()
    val localIds = local.map { it.cvId }.toSet()
    return local.map { record ->
        record.copy(
            metadataSynced = record.cvId in backendIds,
            availableOnDevice = record.availableOnDevice,
        )
    } + backend
        .filterNot { it.cvId in localIds }
        .map { it.copy(metadataSynced = true) }
}
