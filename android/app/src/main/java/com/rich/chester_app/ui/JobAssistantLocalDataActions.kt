package com.rich.chester_app.ui

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.rich.chester_app.R
import com.rich.chester_app.capture.FormFillStore
import com.rich.chester_app.data.AppStorageBreakdown
import com.rich.chester_app.data.AppStorageUsage
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.local.clearAllData
import com.rich.chester_app.data.local.clearCache
import com.rich.chester_app.data.local.hasLocalChanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val TAG = "JobAssistantLocalData"

internal suspend fun JobAssistantViewModel.refreshStorageUsage() {
    val usage = runCatching {
        AppStorageUsage.measure(getApplication())
    }.getOrElse { AppStorageBreakdown(cacheBytes = 0L, dataBytes = 0L) }
    updateState {
        it.copy(
            cacheSizeBytes = usage.cacheBytes,
            appDataSizeBytes = usage.dataBytes,
        )
    }
}

fun JobAssistantViewModel.clearLocalCache() {
    val state = uiState.value
    if (state.syncing || state.clearingLocalCache || state.clearingLocalData) return
    viewModelScope.launch {
        updateState { it.copy(clearingLocalCache = true) }
        try {
            localStore.clearCache()
            AppStorageUsage.clearAppCache(getApplication())
            val pending = runCatching { localStore.pendingCount() }
                .getOrDefault(uiState.value.pendingSyncCount)
            val hasLocalChanges = runCatching { localStore.hasLocalChanges() }
                .getOrDefault(pending > 0)
            updateState { state ->
                state.copy(
                    vacancies = emptyList(),
                    selectedVacancy = null,
                    vacanciesError = false,
                    publicSearchResponse = null,
                    hasSearchedPublicJobs = false,
                    publicSearchError = false,
                    applicationQueue = emptyList(),
                    queuedJobIds = emptySet(),
                    applicationQueueError = false,
                    emailVacancies = emptyList(),
                    emailVacanciesError = false,
                    emailDraft = null,
                    focusedEmailJobId = null,
                    customSearches = emptyList(),
                    customSearchesError = false,
                    customSearchRuns = emptyMap(),
                    customSearchRunsErrorId = null,
                    roles = RoleDefinition.fallbackRoles(),
                    rolesLoadFailed = false,
                    pendingSyncCount = pending,
                    syncRequired = pending > 0 || hasLocalChanges,
                )
            }
            refreshStorageUsage()
            emitMessage(R.string.settings_cache_cleared)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to clear local cache.", exception)
            emitMessage(R.string.settings_local_data_error)
        } finally {
            updateState { it.copy(clearingLocalCache = false) }
        }
    }
}

fun JobAssistantViewModel.clearLocalData() {
    val state = uiState.value
    if (state.syncing || state.clearingLocalCache || state.clearingLocalData) return
    viewModelScope.launch {
        updateState { it.copy(clearingLocalData = true) }
        try {
            apiClient.clearLocalBackendData()
            localStore.clearAllData()
            cvRepository.clearAll()
            FormFillStore(getApplication()).clearAll()
            AppStorageUsage.clearAppCache(getApplication())
            updateState { state ->
                state.copy(
                    vacancies = emptyList(),
                    selectedVacancy = null,
                    vacanciesError = false,
                    publicSearchResponse = null,
                    hasSearchedPublicJobs = false,
                    publicSearchError = false,
                    applicationQueue = emptyList(),
                    queuedJobIds = emptySet(),
                    applicationQueueError = false,
                    emailVacancies = emptyList(),
                    emailVacanciesError = false,
                    emailDraft = null,
                    focusedEmailJobId = null,
                    customSearches = emptyList(),
                    customSearchesError = false,
                    customSearchRuns = emptyMap(),
                    customSearchRunsErrorId = null,
                    roles = RoleDefinition.fallbackRoles(),
                    rolesLoadFailed = false,
                    cvs = emptyList(),
                    cvsError = false,
                    pendingSyncCount = 0,
                    syncRequired = false,
                    lastSyncAt = "",
                )
            }
            refreshStorageUsage()
            emitMessage(R.string.settings_local_data_cleared)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to delete local data.", exception)
            emitMessage(R.string.settings_local_data_error)
        } finally {
            updateState { it.copy(clearingLocalData = false) }
        }
    }
}
