package com.rich.chester_app.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.rich.chester_app.R
import com.rich.chester_app.data.CvExcerptExtractor
import com.rich.chester_app.data.CvImportRequest
import com.rich.chester_app.data.CvLanguageDetector
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.DuplicateCvException
import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.api.CvMetadataDto
import com.rich.chester_app.data.local.LocalDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "JobAssistantCvActions"
private const val ACTIONS_TAG = "JobAssistantActions"

private suspend fun JobAssistantViewModel.syncCvToBackend(cv: CvMetadata): Boolean = try {
    val saved = apiClient.upsertCv(cv)
    localStore.upsertCv(saved.copy(metadataSynced = true))
    updateState { it.copy(offlineMode = false) }
    true
} catch (exception: CancellationException) {
    throw exception
} catch (exception: Exception) {
    Log.w(ACTIONS_TAG, "Failed to sync CV metadata.", exception)
    if (!exception.isPermanentClientError()) {
        localStore.upsertCv(cv)
        enqueuePendingOperation(
            LocalDataStore.OP_CV_UPSERT,
            cv.cvId,
            JobApiClient.json.encodeToString(CvMetadataDto.fromDomain(cv)),
        )
    }
    false
}

private fun fallbackCvLanguage(): String =
    if (Locale.getDefault().language.equals("en", ignoreCase = true)) "en" else "es"

fun JobAssistantViewModel.importCvs(requests: List<CvImportRequest>) {
    if (requests.isEmpty()) return
    viewModelScope.launch {
        updateState { it.copy(savingCv = true) }
        var savedCount = 0
        var syncedCount = 0
        var rejectedCount = 0
        var duplicateCount = 0
        var lastSavedLanguage = ""
        val app = getApplication<Application>()
        try {
            requests.forEach { request ->
                try {
                    val prepared = cvRepository.prepare(request.uri)
                    if (
                        cvRepository.findDuplicate(sha256 = prepared.checksum) != null
                    ) {
                        duplicateCount += 1
                        return@forEach
                    }
                    val excerpt = CvExcerptExtractor.extractExcerpt(app, request.uri)
                    val fallbackLanguage = fallbackCvLanguage()
                    val analysis = try {
                        apiClient.analyzeCv(
                            excerpt = excerpt,
                            filename = request.fileName,
                            role = request.role,
                            preferredLanguage = fallbackLanguage,
                            sha256 = prepared.checksum,
                        )
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        Log.w(TAG, "Backend CV analysis failed; using local fallback.", exception)
                        null
                    }
                    if (analysis?.duplicate == true) {
                        duplicateCount += 1
                        return@forEach
                    }
                    val detectedLanguage = analysis?.language
                        ?.takeIf { it in setOf("es", "en") }
                        ?: CvLanguageDetector.detectFromText(excerpt)
                        ?: CvLanguageDetector.detectFromFilename(request.fileName)
                        ?: fallbackLanguage
                    if (
                        cvRepository.findDuplicate(
                            language = detectedLanguage,
                            role = request.role,
                        ) != null
                    ) {
                        duplicateCount += 1
                        return@forEach
                    }
                    val record = cvRepository.importPrepared(
                        prepared = prepared,
                        uri = request.uri,
                        role = request.role,
                        language = detectedLanguage,
                        tags = analysis?.tags.orEmpty(),
                        summary = analysis?.summary.orEmpty(),
                    )
                    savedCount += 1
                    lastSavedLanguage = detectedLanguage
                    if (syncCvToBackend(record)) syncedCount += 1
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: DuplicateCvException) {
                    duplicateCount += 1
                } catch (exception: IllegalArgumentException) {
                    rejectedCount += 1
                    Log.w(TAG, "Rejected CV import.", exception)
                } catch (exception: Exception) {
                    Log.w(TAG, "Failed to import CV.", exception)
                }
            }
            if (savedCount > 0) loadCvsInternal()
            val languageLabel = app.getString(
                if (lastSavedLanguage == "en") R.string.capture_english
                else R.string.capture_spanish,
            )
            val message = when {
                savedCount == 0 && duplicateCount > 0 -> R.string.cv_import_duplicate
                savedCount == 0 && rejectedCount > 0 -> R.string.cv_import_rejected
                savedCount == 0 -> R.string.cv_import_error
                savedCount == requests.size && requests.size == 1 -> {
                    if (syncedCount == 1) R.string.cv_saved_synced_language
                    else R.string.cv_saved_local_language
                }
                savedCount < requests.size && duplicateCount > 0 ->
                    R.string.cv_saved_batch_duplicate
                savedCount < requests.size -> R.string.cv_saved_batch_partial
                syncedCount == savedCount -> R.string.cv_saved_batch_synced
                else -> R.string.cv_saved_batch_local
            }
            if (
                message == R.string.cv_saved_synced_language ||
                message == R.string.cv_saved_local_language
            ) {
                emitMessage(message, languageLabel)
            } else {
                emitMessage(message)
            }
        } finally {
            updateState { it.copy(savingCv = false) }
        }
    }
}

fun JobAssistantViewModel.syncCv(cv: CvMetadata) {
    viewModelScope.launch {
        updateState { it.copy(syncingCvId = cv.cvId) }
        try {
            val synced = syncCvToBackend(cv)
            loadCvsInternal()
            emitMessage(if (synced) R.string.cv_sync_ok else R.string.cv_sync_error)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to sync CV.", exception)
            emitMessage(R.string.cv_sync_error)
        } finally {
            updateState { it.copy(syncingCvId = null) }
        }
    }
}

fun JobAssistantViewModel.deleteCv(cv: CvMetadata) {
    viewModelScope.launch {
        try {
            val deleted = cvRepository.delete(cv.cvId)
            localStore.deleteCv(cv.cvId)
            var backendDeleted = false
            try {
                apiClient.deleteCv(cv.cvId)
                backendDeleted = true
                updateState { it.copy(offlineMode = false) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "Backend CV deletion failed.", exception)
                if (!exception.isPermanentClientError()) {
                    enqueuePendingOperation(LocalDataStore.OP_CV_DELETE, cv.cvId)
                    backendDeleted = true
                }
            }
            loadCvsInternal()
            if (deleted || backendDeleted) {
                emitMessage(R.string.cv_delete_saved)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to delete CV.", exception)
            emitMessage(R.string.cv_delete_error)
        }
    }
}
