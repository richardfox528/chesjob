package com.rich.chester_app.ui

import android.os.SystemClock
import android.util.Log
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.local.LocalDataStore
import com.rich.chester_app.data.local.hasLocalChanges
import com.rich.chester_app.ui.screens.BackendConnectionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock

private const val TAG = "JobAssistantConnectivity"
private const val REACHABLE_TTL_MS = 15_000L
private const val UNREACHABLE_COOLDOWN_MS = 20_000L

internal fun JobAssistantViewModel.isSyncActive(): Boolean =
    syncInFlight.get() || uiState.value.syncing

internal suspend fun JobAssistantViewModel.ensureBackendReachable(force: Boolean = false): Boolean {
    if (!force) {
        val known = backendReachable
        if (known != null) {
            val age = SystemClock.elapsedRealtime() - backendReachabilityCheckedAt
            if (known && age < REACHABLE_TTL_MS) return true
            if (!known && age < UNREACHABLE_COOLDOWN_MS) return false
        }
    }
    return probeBackend(fullCheck = false, ignoreCache = force)
}

internal suspend fun JobAssistantViewModel.checkBackendConnectionFresh(): Boolean =
    probeBackend(fullCheck = true, ignoreCache = true)

private suspend fun JobAssistantViewModel.probeBackend(
    fullCheck: Boolean,
    ignoreCache: Boolean,
): Boolean = reachabilityMutex.withLock {
    if (!ignoreCache) {
        val known = backendReachable
        if (known != null) {
            val age = SystemClock.elapsedRealtime() - backendReachabilityCheckedAt
            if (known && age < REACHABLE_TTL_MS) return@withLock true
            if (!known && age < UNREACHABLE_COOLDOWN_MS) return@withLock false
        }
    }
    updateState { state ->
        if (state.backendConnectionStatus == BackendConnectionStatus.CHECKING) {
            state
        } else {
            state.copy(
                backendConnectionStatus = BackendConnectionStatus.CHECKING,
                backendConnectionError = null,
            )
        }
    }
    try {
        if (fullCheck) apiClient.checkConnection() else apiClient.probeConnection()
        backendReachable = true
        backendReachabilityCheckedAt = SystemClock.elapsedRealtime()
        updateState {
            it.copy(
                backendConnectionStatus = BackendConnectionStatus.ACTIVE,
                backendConnectionError = null,
                offlineMode = false,
            )
        }
        true
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        Log.w(TAG, "Backend reachability check failed.", exception)
        backendReachable = false
        backendReachabilityCheckedAt = SystemClock.elapsedRealtime()
        updateState {
            it.copy(
                backendConnectionStatus = BackendConnectionStatus.INACTIVE,
                backendConnectionError = exception.connectionErrorMessage(),
                offlineMode = true,
            )
        }
        false
    }
}

internal fun JobAssistantViewModel.markBackendReachable() {
    backendReachable = true
    backendReachabilityCheckedAt = SystemClock.elapsedRealtime()
    updateState {
        it.copy(
            backendConnectionStatus = BackendConnectionStatus.ACTIVE,
            backendConnectionError = null,
            offlineMode = false,
        )
    }
}

internal fun JobAssistantViewModel.markBackendUnreachable(exception: Exception) {
    if (exception.isPermanentClientError()) {
        markBackendReachable()
        return
    }
    backendReachable = false
    backendReachabilityCheckedAt = SystemClock.elapsedRealtime()
    updateState {
        it.copy(
            backendConnectionStatus = BackendConnectionStatus.INACTIVE,
            backendConnectionError = exception.connectionErrorMessage(),
            offlineMode = true,
        )
    }
}

internal suspend fun JobAssistantViewModel.primeLocalState() {
    try {
        val vacancies = runCatching { localStore.listVacancies() }.getOrDefault(emptyList())
        val emailVacancies = runCatching { localStore.listEmailVacancies() }
            .getOrDefault(emptyList())
        val queue = runCatching { localStore.listApplicationQueue() }.getOrDefault(emptyList())
        val cachedRoles = runCatching { localStore.listRoles() }.getOrDefault(emptyList())
        val cachedCvs = runCatching { localStore.listCvs() }.getOrDefault(emptyList())
        val localCvs = runCatching { cvRepository.list() }.getOrDefault(emptyList())
        val searches = runCatching { localStore.listCustomSearches() }.getOrDefault(emptyList())
        val runsBySearch = searches.associate { search ->
            search.id to runCatching { localStore.listCustomSearchRuns(search.id) }
                .getOrDefault(emptyList())
        }
        val pending = runCatching { localStore.pendingCount() }.getOrDefault(0)
        val hasLocalChanges = runCatching { localStore.hasLocalChanges() }
            .getOrDefault(pending > 0)
        val lastSync = runCatching { localStore.getMeta(LocalDataStore.META_LAST_SYNC_AT) }
            .getOrNull().orEmpty()
        val filteredQueue = if (currentQueueFilter.isBlank()) {
            queue
        } else {
            queue.filter { it.status == currentQueueFilter }
        }
        updateState { state ->
            state.copy(
                vacancies = vacancies.ifEmpty { state.vacancies },
                emailVacancies = emailVacancies.ifEmpty { state.emailVacancies },
                applicationQueue = if (queue.isEmpty()) state.applicationQueue else filteredQueue,
                queuedJobIds = state.queuedJobIds + queue.map { it.jobId },
                roles = cachedRoles.ifEmpty { state.roles }
                    .ifEmpty { RoleDefinition.fallbackRoles() },
                cvs = if (localCvs.isEmpty() && cachedCvs.isEmpty()) {
                    state.cvs
                } else {
                    mergeCvMetadata(localCvs, cachedCvs)
                },
                customSearches = searches.ifEmpty { state.customSearches },
                customSearchRuns = runsBySearch.ifEmpty {
                    state.customSearchRuns
                },
                pendingSyncCount = pending,
                syncRequired = pending > 0 || hasLocalChanges,
                lastSyncAt = lastSync,
            )
        }
        refreshStorageUsage()
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        Log.w(TAG, "Failed to prime local data cache.", exception)
    }
}
