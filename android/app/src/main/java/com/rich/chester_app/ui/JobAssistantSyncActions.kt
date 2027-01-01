package com.rich.chester_app.ui

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.rich.chester_app.R
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.local.hasLocalChanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val TAG = "JobAssistantSync"

fun JobAssistantViewModel.syncAll(showFeedback: Boolean = true) {
    if (!backendConfigStore.isConfigured()) {
        if (showFeedback) emitMessage(R.string.settings_sync_no_connection)
        return
    }
    if (!syncInFlight.compareAndSet(false, true)) return
    viewModelScope.launch {
        updateState { it.copy(syncing = true) }
        try {
            if (!ensureBackendReachable(force = showFeedback)) {
                updateState { it.copy(syncing = false) }
                if (showFeedback) emitMessage(R.string.settings_sync_failed)
                return@launch
            }
            val result = syncManager.sync()
            val snapshot = result.snapshot
            val runsBySearch = snapshot.customSearches.associate { search ->
                search.id to runCatching { localStore.listCustomSearchRuns(search.id) }
                    .getOrDefault(emptyList())
            }
            val localCvs = runCatching { cvRepository.list() }.getOrDefault(emptyList())
            val hasLocalChanges = runCatching { localStore.hasLocalChanges() }
                .getOrDefault(result.pendingCount > 0)
            val filter = currentQueueFilter
            markBackendReachable()
            updateState { state ->
                state.copy(
                    syncing = false,
                    pendingSyncCount = result.pendingCount,
                    syncRequired = result.pendingCount > 0 || hasLocalChanges,
                    lastSyncAt = snapshot.syncedAt,
                    vacancies = snapshot.vacancies,
                    emailVacancies = snapshot.emailVacancies,
                    applicationQueue = if (filter.isBlank()) {
                        snapshot.applicationQueue
                    } else {
                        snapshot.applicationQueue.filter { it.status == filter }
                    },
                    queuedJobIds = snapshot.applicationQueue.map { it.jobId }.toSet(),
                    roles = snapshot.roles.ifEmpty {
                        state.roles.ifEmpty { RoleDefinition.fallbackRoles() }
                    },
                    rolesLoadFailed = snapshot.roles.isEmpty(),
                    cvs = mergeCvMetadata(localCvs, snapshot.cvs),
                    customSearches = snapshot.customSearches,
                    customSearchRuns = runsBySearch,
                )
            }
            refreshStorageUsage()
            if (showFeedback) emitMessage(R.string.settings_sync_completed)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Offline sync failed.", exception)
            markBackendUnreachable(exception)
            val pending = runCatching { localStore.pendingCount() }
                .getOrDefault(uiState.value.pendingSyncCount)
            val hasLocalChanges = runCatching { localStore.hasLocalChanges() }
                .getOrDefault(pending > 0)
            updateState {
                it.copy(
                    syncing = false,
                    pendingSyncCount = pending,
                    syncRequired = pending > 0 || hasLocalChanges || it.syncRequired,
                )
            }
            if (showFeedback) emitMessage(R.string.settings_sync_failed)
        } finally {
            updateState { it.copy(syncing = false) }
            syncInFlight.set(false)
        }
    }
}
