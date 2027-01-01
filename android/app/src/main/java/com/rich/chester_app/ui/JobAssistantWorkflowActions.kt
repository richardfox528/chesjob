package com.rich.chester_app.ui

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.rich.chester_app.R
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.JobApiClient.ApplicationQueueEntry
import com.rich.chester_app.data.JobApiClient.EmailDraft
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.data.PdfSecurityValidator
import com.rich.chester_app.data.SearchJob
import com.rich.chester_app.data.Vacancy
import com.rich.chester_app.data.api.StatusUpdateRequestDto
import com.rich.chester_app.data.hasUsableCvForVacancy
import com.rich.chester_app.data.local.LocalDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

fun JobAssistantViewModel.selectCvForDraft(draft: EmailDraft, cv: CvMetadata) {
    viewModelScope.launch {
        updateState { it.copy(selectingCvJobId = draft.jobId) }
        try {
            val result = apiClient.updateCvSelection(draft.jobId, cv.cvId)
            updateState { state ->
                state.copy(
                    emailVacancies = state.emailVacancies.map { vacancy ->
                        if (vacancy.id == result.jobId) {
                            vacancy.copy(
                                selectedCvFilename = result.cvFilename,
                                selectedCvReason = result.reason,
                            )
                        } else {
                            vacancy
                        }
                    },
                    emailDraft = state.emailDraft
                        ?.takeIf { it.jobId == result.jobId }
                        ?.copy(
                            cvId = result.cvId,
                            cvFilename = result.cvFilename,
                            selectedCvReason = result.reason,
                            selectedCvConfidence = result.confidence,
                        ),
                )
            }
            emitMessage(R.string.email_cv_selection_saved)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w("JobAssistantActions", "Failed to update CV selection.", exception)
            emitMessage(R.string.email_cv_selection_error)
        } finally {
            updateState { it.copy(selectingCvJobId = null) }
        }
    }
}

fun JobAssistantViewModel.queueSearchJob(
    job: SearchJob,
    role: String,
    query: String,
    workplace: String,
    location: String,
    employmentType: String,
    excludeEnglish: Boolean,
) {
    viewModelScope.launch {
        updateState { it.copy(queueingJobId = job.id) }
        try {
            val localCvs = runCatching { cvRepository.list() }.getOrDefault(emptyList())
            if (localCvs.isNotEmpty()) {
                syncLocalCvMetadata(localCvs)
            }
            val response = apiClient.addToApplicationQueue(
                jobId = job.id,
                role = job.role.ifBlank { role },
                query = query,
                language = preferences.language,
                workplace = workplace,
                location = location,
                employmentType = employmentType,
                excludeEnglish = excludeEnglish,
                matchScore = job.matchScore,
            )
            val added = response.items.firstOrNull { it.jobId == job.id }
            if (added == null) {
                emitMessage(R.string.queue_not_added)
            } else {
                try {
                    localStore.upsertApplicationQueueEntry(added)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    Log.w("JobAssistantActions", "Failed to cache queued listing.", exception)
                }
                updateState {
                    it.copy(queuedJobIds = it.queuedJobIds + job.id)
                }
                loadApplicationQueue("pending_review")
                emitNav(JobAssistantNavEvent.OpenManageQueue)
                emitMessage(R.string.queue_added)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w("JobAssistantActions", "Failed to queue search job.", exception)
            emitMessage(queueAddErrorMessage(exception))
        } finally {
            updateState { it.copy(queueingJobId = null) }
        }
    }
}

private fun queueAddErrorMessage(exception: Exception): Int {
    val message = exception.message.orEmpty()
    return when {
        message.contains("Select a job category", ignoreCase = true) ->
            R.string.queue_role_required_error
        message.contains("No CV metadata", ignoreCase = true) ||
            message.contains("CV metadata for this role", ignoreCase = true) ->
            R.string.queue_cv_error
        message.contains("Search result", ignoreCase = true) ->
            R.string.queue_not_added
        else -> R.string.queue_add_error
    }
}

fun JobAssistantViewModel.updateApplicationStatus(
    item: ApplicationQueueEntry,
    status: String,
    statusFilter: String,
) {
    viewModelScope.launch {
        try {
            val updated = apiClient.updateApplicationStatus(item.jobId, status)
            localStore.upsertApplicationQueueEntry(updated)
            updateState { it.copy(offlineMode = false) }
            loadApplicationQueue(statusFilter)
            emitMessage(
                if (status == "applied") R.string.queue_status_applied
                else R.string.queue_status_dismissed,
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w("JobAssistantActions", "Failed to update application status.", exception)
            if (!exception.isPermanentClientError()) {
                val existing = runCatching {
                    localStore.getApplicationQueueEntry(item.jobId)
                }.getOrNull() ?: item
                val updated = existing.copy(status = status)
                localStore.upsertApplicationQueueEntry(updated)
                enqueuePendingOperation(
                    LocalDataStore.OP_QUEUE_STATUS,
                    item.jobId,
                    JobApiClient.json.encodeToString(StatusUpdateRequestDto(status)),
                )
                renderLocalQueue(statusFilter)
                emitMessage(R.string.queue_status_saved_offline)
                return@launch
            }
            emitMessage(R.string.queue_status_error)
        }
    }
}

fun JobAssistantViewModel.createEmailDraft(vacancy: EmailVacancy) {
    if (uiState.value.emailDraft?.jobId == vacancy.id) return
    viewModelScope.launch {
        updateState {
            it.copy(
                emailDraftLoadingId = vacancy.id,
                emailSendError = false,
            )
        }
        try {
            val draft = apiClient.createEmailDraft(vacancy.id)
            updateState {
                it.copy(
                    emailDraft = draft,
                    focusedEmailJobId = vacancy.id,
                )
            }
            loadCvsInternal()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w("JobAssistantActions", "Failed to create email draft.", exception)
            emitMessage(R.string.email_draft_error)
        } finally {
            updateState { it.copy(emailDraftLoadingId = null) }
        }
    }
}

fun JobAssistantViewModel.prepareCapturedEmail(vacancy: Vacancy) {
    if (uiState.value.preparingCapturedEmailId != null) return
    val availableCvs = uiState.value.cvs.hasUsableCvForVacancy(
        role = vacancy.role,
        language = vacancy.language,
    )
    if (!availableCvs) {
        emitMessage(R.string.detail_no_cv_for_email_short)
        return
    }
    viewModelScope.launch {
        updateState {
            it.copy(
                preparingCapturedEmailId = vacancy.id,
                emailSendError = false,
            )
        }
        try {
            val draft = try {
                apiClient.createEmailDraft(vacancy.id)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                apiClient.upsertEmailVacancy(vacancy)
                apiClient.createEmailDraft(vacancy.id)
            }
            updateState {
                it.copy(
                    emailDraft = draft,
                    focusedEmailJobId = vacancy.id,
                )
            }
            emitNav(JobAssistantNavEvent.OpenManageEmail)
            loadEmailVacancies()
            loadCvsInternal()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w("JobAssistantActions", "Failed to prepare captured email.", exception)
            emitMessage(R.string.email_draft_error)
        } finally {
            updateState { it.copy(preparingCapturedEmailId = null) }
        }
    }
}

fun JobAssistantViewModel.sendEmail(
    draft: EmailDraft,
    subject: String,
    body: String,
) {
    viewModelScope.launch {
        updateState { it.copy(sendingEmail = true, emailSendError = false) }
        try {
            val currentCvs = uiState.value.cvs
            val localRecord = if (draft.cvId.isNotBlank()) {
                currentCvs.firstOrNull { it.cvId == draft.cvId }
                    ?: cvRepository.get(draft.cvId)
            } else {
                currentCvs.firstOrNull { it.filename == draft.cvFilename }
            }
            val content = localRecord?.let { record ->
                cvRepository.bytesFor(record.cvId, record.role)
            }
            if (localRecord == null || content == null) {
                updateState { it.copy(emailSendError = true) }
                emitMessage(R.string.email_cv_missing_device)
                return@launch
            }
            PdfSecurityValidator.validate(content)
            apiClient.upsertCv(localRecord)
            apiClient.sendEmail(
                jobId = draft.jobId,
                subject = subject,
                body = body,
                cvId = localRecord.cvId,
                cvFilename = localRecord.filename,
                cvPdf = content,
            )
            updateState { it.copy(emailDraft = null) }
            loadEmailVacancies()
            emitMessage(R.string.email_sent)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w("JobAssistantActions", "Failed to send email.", exception)
            updateState { it.copy(emailSendError = true) }
            emitMessage(R.string.email_send_error)
        } finally {
            updateState { it.copy(sendingEmail = false) }
        }
    }
}

fun JobAssistantViewModel.searchPublicJobs(
    role: String,
    query: String,
    workplace: String,
    location: String,
    employmentType: String,
    excludeEnglish: Boolean,
) {
    viewModelScope.launch {
        updateState {
            it.copy(
                searchingPublicJobs = true,
                publicSearchError = false,
                publicSearchResponse = null,
                hasSearchedPublicJobs = true,
            )
        }
        try {
            val response = apiClient.searchJobs(
                role = role,
                query = query,
                workplace = workplace,
                location = location,
                employmentType = employmentType,
                excludeEnglish = excludeEnglish,
            )
            localStore.saveLastSearchResponse(response)
            localStore.cacheSearchJobs(response.results)
            updateState {
                it.copy(
                    publicSearchResponse = response,
                    publicSearchError = false,
                    offlineMode = false,
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w("JobAssistantActions", "Job search failed.", exception)
            val cached = runCatching { localStore.getLastSearchResponse() }.getOrNull()
            updateState { state ->
                state.copy(
                    publicSearchResponse = state.publicSearchResponse ?: cached,
                    publicSearchError = true,
                    offlineMode = true,
                )
            }
        } finally {
            updateState { it.copy(searchingPublicJobs = false) }
        }
    }
}
