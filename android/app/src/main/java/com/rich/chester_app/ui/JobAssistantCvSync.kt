package com.rich.chester_app.ui

import android.util.Log
import com.rich.chester_app.data.CvMetadata
import kotlinx.coroutines.CancellationException

private const val CV_SYNC_TAG = "JobAssistantCvSync"

/**
 * Mirrors local device CV metadata into the embedded backend store. The device
 * index is the source of truth for PDFs, so records created before the embedded
 * backend migration (or imported while offline) must be restored there before
 * they can be attached to queued applications.
 */
internal suspend fun JobAssistantViewModel.syncLocalCvMetadata(
    local: List<CvMetadata>,
): List<CvMetadata> {
    if (local.isEmpty()) return emptyList()
    val synced = mutableListOf<CvMetadata>()
    for (record in local) {
        try {
            val saved = apiClient.upsertCv(record)
            val updated = saved.copy(
                metadataSynced = true,
                availableOnDevice = record.availableOnDevice,
            )
            localStore.upsertCv(updated)
            synced.add(updated)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(CV_SYNC_TAG, "Failed to sync local CV metadata.", exception)
        }
    }
    return synced
}
