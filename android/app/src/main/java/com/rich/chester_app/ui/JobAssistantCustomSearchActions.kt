package com.rich.chester_app.ui

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.rich.chester_app.R
import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchDraft
import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.api.CustomSearchDto
import com.rich.chester_app.data.isValid
import com.rich.chester_app.data.local.LocalDataStore
import com.rich.chester_app.data.local.clearLocalChangesIfNoPending
import com.rich.chester_app.data.local.markLocalChanges
import com.rich.chester_app.data.toDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

private const val TAG = "CustomSearchActions"

fun JobAssistantViewModel.loadCustomSearches() {
    viewModelScope.launch {
        updateState {
            it.copy(
                loadingCustomSearches = true,
                customSearchesError = false,
            )
        }
        val cached = runCatching { localStore.listCustomSearches() }.getOrElse { emptyList() }
        if (cached.isNotEmpty()) {
            updateState { it.copy(customSearches = cached) }
        }
        if (isSyncActive()) {
            updateState { it.copy(loadingCustomSearches = false) }
            return@launch
        }
        if (!ensureBackendReachable()) {
            updateState {
                it.copy(
                    loadingCustomSearches = false,
                    customSearchesError = cached.isEmpty() && it.customSearches.isEmpty(),
                )
            }
            return@launch
        }
        try {
            val items = apiClient.listCustomSearches()
            localStore.cacheCustomSearches(items)
            markBackendReachable()
            updateState {
                it.copy(
                    customSearches = items,
                    customSearchesError = false,
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to load custom searches.", exception)
            markBackendUnreachable(exception)
            updateState {
                it.copy(
                    customSearchesError = cached.isEmpty() && it.customSearches.isEmpty(),
                )
            }
        } finally {
            updateState { it.copy(loadingCustomSearches = false) }
        }
    }
}

fun JobAssistantViewModel.loadCustomSearchRuns(searchId: String) {
    viewModelScope.launch {
        val cached = runCatching { localStore.listCustomSearchRuns(searchId) }
            .getOrElse { emptyList() }
        if (cached.isNotEmpty()) {
            updateState { state ->
                state.copy(customSearchRuns = state.customSearchRuns + (searchId to cached))
            }
        }
        if (isSyncActive()) return@launch
        if (!ensureBackendReachable()) {
            updateState { state ->
                state.copy(
                    loadingCustomSearchRunsId = state.loadingCustomSearchRunsId
                        .takeUnless { it == searchId },
                    customSearchRunsErrorId = if (cached.isEmpty()) searchId else null,
                )
            }
            return@launch
        }
        updateState { it.copy(loadingCustomSearchRunsId = searchId) }
        try {
            val runs = apiClient.listCustomSearchRuns(searchId)
            localStore.cacheCustomSearchRuns(searchId, runs)
            markBackendReachable()
            updateState { state ->
                state.copy(
                    customSearchRuns = state.customSearchRuns + (searchId to runs),
                    customSearchRunsErrorId = state.customSearchRunsErrorId
                        .takeUnless { it == searchId },
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to load custom search run history.", exception)
            markBackendUnreachable(exception)
            updateState { state ->
                state.copy(
                    customSearchRunsErrorId = if (cached.isEmpty()) searchId else null,
                )
            }
        } finally {
            updateState { state ->
                state.copy(
                    loadingCustomSearchRunsId = state.loadingCustomSearchRunsId
                        .takeUnless { it == searchId },
                )
            }
        }
    }
}

fun JobAssistantViewModel.saveCustomSearch(draft: CustomSearchDraft) {
    if (!draft.isValid()) {
        emitMessage(R.string.custom_search_validation_error)
        return
    }
    val isCreate = draft.id.isBlank()
    viewModelScope.launch {
        val existing = if (isCreate) {
            null
        } else {
            uiState.value.customSearches.firstOrNull { it.id == draft.id }
                ?: runCatching {
                    localStore.listCustomSearches().firstOrNull { it.id == draft.id }
                }.getOrNull()
        }
        val now = Instant.now().toString()
        val base = existing ?: CustomSearch(
            id = draft.id.ifBlank { UUID.randomUUID().toString() },
            name = draft.name,
            role = draft.role,
            query = "",
            workplace = "all",
            location = "",
            employmentType = "",
            excludeEnglish = false,
            maxResults = 40,
            intervalHours = 6,
            enabled = true,
        )
        val search = base.copy(
            name = draft.name.trim(),
            role = draft.role.trim(),
            query = draft.query.trim(),
            workplace = draft.workplace.takeIf { it in setOf("all", "remote", "onsite") } ?: "all",
            location = draft.location.trim(),
            employmentType = draft.employmentType.trim(),
            excludeEnglish = draft.excludeEnglish,
            maxResults = draft.maxResults,
            intervalHours = draft.intervalHours,
            enabled = draft.enabled,
            createdAt = base.createdAt.ifBlank { now },
            updatedAt = now,
        )
        localStore.upsertCustomSearch(search)
        localStore.markLocalChanges()
        updateState { state ->
            state.copy(
                customSearches = upsertSearch(state.customSearches, search),
                syncRequired = true,
            )
        }
        try {
            val saved = if (isCreate) {
                apiClient.createCustomSearch(search)
            } else {
                apiClient.updateCustomSearch(search)
            }
            localStore.upsertCustomSearch(saved)
            localStore.clearLocalChangesIfNoPending()
            refreshSyncRequirement()
            updateState { state ->
                state.copy(
                    customSearches = upsertSearch(state.customSearches, saved),
                    offlineMode = false,
                )
            }
            emitMessage(R.string.custom_search_saved)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to save custom search.", exception)
            if (exception.isPermanentClientError()) {
                if (isCreate) {
                    localStore.deleteCustomSearch(search.id)
                    localStore.clearLocalChangesIfNoPending()
                    refreshSyncRequirement()
                    updateState { state ->
                        state.copy(
                            customSearches = state.customSearches.filterNot {
                                it.id == search.id
                            },
                        )
                    }
                } else if (existing != null) {
                    localStore.upsertCustomSearch(existing)
                    updateState { state ->
                        state.copy(
                            customSearches = upsertSearch(state.customSearches, existing),
                        )
                    }
                }
                localStore.clearLocalChangesIfNoPending()
                refreshSyncRequirement()
                emitMessage(R.string.custom_search_save_error)
            } else {
                enqueuePendingOperation(
                    operation = if (isCreate) {
                        LocalDataStore.OP_CUSTOM_SEARCH_CREATE
                    } else {
                        LocalDataStore.OP_CUSTOM_SEARCH_UPDATE
                    },
                    entityId = search.id,
                    payload = JobApiClient.json.encodeToString(
                        CustomSearchDto.fromDomain(search),
                    ),
                )
                emitMessage(R.string.custom_search_saved_offline)
            }
        }
    }
}

fun JobAssistantViewModel.setCustomSearchEnabled(search: CustomSearch, enabled: Boolean) {
    saveCustomSearch(search.toDraft().copy(enabled = enabled))
}

fun JobAssistantViewModel.deleteCustomSearch(searchId: String) {
    viewModelScope.launch {
        val previous = uiState.value.customSearches.firstOrNull { it.id == searchId }
            ?: runCatching {
                localStore.listCustomSearches().firstOrNull { it.id == searchId }
            }.getOrNull()
        val previousRuns = uiState.value.customSearchRuns[searchId]
            ?: runCatching { localStore.listCustomSearchRuns(searchId) }.getOrNull()
        localStore.deleteCustomSearch(searchId)
        localStore.markLocalChanges()
        updateState { it.copy(syncRequired = true) }
        removeSearchFromState(searchId)
        try {
            apiClient.deleteCustomSearch(searchId)
            localStore.clearLocalChangesIfNoPending()
            refreshSyncRequirement()
            updateState { it.copy(offlineMode = false) }
            emitMessage(R.string.custom_search_deleted)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to delete custom search.", exception)
            if (exception.isPermanentClientError()) {
                if (previous != null) {
                    localStore.upsertCustomSearch(previous)
                    previousRuns?.let {
                        localStore.cacheCustomSearchRuns(searchId, it)
                    }
                    updateState { state ->
                        state.copy(
                            customSearches = upsertSearch(state.customSearches, previous),
                            customSearchRuns = if (previousRuns == null) {
                                state.customSearchRuns
                            } else {
                                state.customSearchRuns + (searchId to previousRuns)
                            },
                        )
                    }
                }
                localStore.clearLocalChangesIfNoPending()
                refreshSyncRequirement()
                emitMessage(R.string.custom_search_delete_error)
            } else {
                enqueuePendingOperation(
                    LocalDataStore.OP_CUSTOM_SEARCH_DELETE,
                    searchId,
                )
                emitMessage(R.string.custom_search_deleted_offline)
            }
        }
    }
}

fun JobAssistantViewModel.runCustomSearch(searchId: String) {
    if (uiState.value.runningCustomSearchId != null) return
    viewModelScope.launch {
        updateState { it.copy(runningCustomSearchId = searchId) }
        try {
            val run = apiClient.runCustomSearch(searchId)
            val runs = runCatching { apiClient.listCustomSearchRuns(searchId) }
                .getOrElse { listOf(run) }
            localStore.cacheCustomSearchRuns(searchId, runs)
            val serverSearch = runCatching {
                apiClient.listCustomSearches().firstOrNull { it.id == searchId }
            }.getOrNull()
            if (serverSearch != null) {
                localStore.upsertCustomSearch(serverSearch)
            }
            updateState { state ->
                val fallbackSearch = state.customSearches.firstOrNull { it.id == searchId }?.copy(
                    lastRunAt = run.finishedAt,
                    lastStatus = run.status,
                    lastError = run.error,
                    lastResultCount = run.resultCount,
                    lastNewCount = run.newCount,
                )
                val updated = serverSearch ?: fallbackSearch
                state.copy(
                    customSearches = if (updated == null) {
                        state.customSearches
                    } else {
                        state.customSearches.map { if (it.id == searchId) updated else it }
                    },
                    customSearchRuns = state.customSearchRuns + (searchId to runs),
                    offlineMode = false,
                )
            }
            emitMessage(
                if (run.status == "error") R.string.custom_search_run_failed
                else R.string.custom_search_run_completed,
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to run custom search.", exception)
            val offline = !exception.isPermanentClientError()
            if (offline) {
                updateState { it.copy(offlineMode = true) }
            }
            emitMessage(
                if (offline) R.string.custom_search_run_offline
                else R.string.custom_search_run_error,
            )
        } finally {
            updateState { it.copy(runningCustomSearchId = null) }
        }
    }
}

private fun upsertSearch(
    current: List<CustomSearch>,
    search: CustomSearch,
): List<CustomSearch> {
    val exists = current.any { it.id == search.id }
    return if (exists) {
        current.map { if (it.id == search.id) search else it }
    } else {
        listOf(search) + current
    }
}

private fun JobAssistantViewModel.removeSearchFromState(searchId: String) {
    updateState { state ->
        state.copy(
            customSearches = state.customSearches.filterNot { it.id == searchId },
            customSearchRuns = state.customSearchRuns - searchId,
        )
    }
}
