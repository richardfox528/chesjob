package com.rich.chester_app.ui

import com.rich.chester_app.data.local.hasLocalChanges
import kotlinx.coroutines.CancellationException
import java.io.IOException

internal fun Throwable.isPermanentClientError(): Boolean =
    this is IOException && message.orEmpty().contains("HTTP 4")

internal suspend fun JobAssistantViewModel.refreshSyncRequirement() {
    val pending = runCatching { localStore.pendingCount() }
        .getOrDefault(uiState.value.pendingSyncCount)
    val hasLocalChanges = runCatching { localStore.hasLocalChanges() }
        .getOrDefault(pending > 0)
    updateState {
        it.copy(
            pendingSyncCount = pending,
            syncRequired = pending > 0 || hasLocalChanges,
        )
    }
}

internal suspend fun JobAssistantViewModel.enqueuePendingOperation(
    operation: String,
    entityId: String,
    payload: String = "{}",
) {
    val count = try {
        localStore.enqueueOperation(operation, entityId, payload)
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        runCatching { localStore.pendingCount() }
            .getOrDefault(uiState.value.pendingSyncCount)
    }
    updateState {
        it.copy(
            pendingSyncCount = count,
            syncRequired = true,
            offlineMode = true,
        )
    }
}
