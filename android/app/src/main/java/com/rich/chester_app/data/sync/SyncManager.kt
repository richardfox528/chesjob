package com.rich.chester_app.data.sync

import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.JobApiClient
import com.rich.chester_app.data.JobApiClient.ApplicationQueueEntry
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.Vacancy
import com.rich.chester_app.data.VacancyEdit
import com.rich.chester_app.data.api.ApplicationDraftRequestDto
import com.rich.chester_app.data.api.CustomSearchDto
import com.rich.chester_app.data.api.CvMetadataDto
import com.rich.chester_app.data.api.StatusUpdateRequestDto
import com.rich.chester_app.data.api.VacancyEditRequestDto
import com.rich.chester_app.data.local.LocalDataStore
import com.rich.chester_app.data.local.PendingOperation
import com.rich.chester_app.data.local.clearLocalChanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant

data class SyncSnapshot(
    val vacancies: List<Vacancy>,
    val emailVacancies: List<EmailVacancy>,
    val applicationQueue: List<ApplicationQueueEntry>,
    val roles: List<RoleDefinition>,
    val cvs: List<CvMetadata>,
    val customSearches: List<CustomSearch>,
    val syncedAt: String,
)

data class SyncResult(
    val snapshot: SyncSnapshot,
    val pendingCount: Int,
)

class SyncManager(
    private val apiClient: JobApiClient,
    private val localStore: LocalDataStore,
) {
    private val syncMutex = Mutex()

    suspend fun sync(): SyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            pushPendingInternal()
            val snapshot = pullAllInternal()
            val syncedAt = Instant.now().toString()
            localStore.setMeta(LocalDataStore.META_LAST_SYNC_AT, syncedAt)
            localStore.setMeta(LocalDataStore.META_LAST_SYNC_STATUS, "ok")
            val pendingCount = localStore.pendingCount()
            if (pendingCount == 0) localStore.clearLocalChanges()
            SyncResult(snapshot = snapshot, pendingCount = pendingCount)
        }
    }

    private suspend fun pushPendingInternal() {
        val pending = localStore.listPendingOperations()
        for (operation in pending) {
            try {
                perform(operation)
                localStore.deletePendingOperation(operation.id)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: IOException) {
                if (isPermanentClientError(exception)) {
                    localStore.deletePendingOperation(operation.id)
                } else {
                    localStore.incrementPendingAttempts(operation.id)
                    throw exception
                }
            }
        }
    }

    private suspend fun perform(operation: PendingOperation) {
        when (operation.operation) {
            LocalDataStore.OP_VACANCY_UPDATE -> {
                val dto = JobApiClient.json.decodeFromString<VacancyEditRequestDto>(operation.payload)
                apiClient.updateCapturedVacancy(
                    operation.entityId,
                    VacancyEdit(
                        role = dto.role,
                        company = dto.company,
                        position = dto.position,
                        description = dto.jobDescription,
                        language = dto.language,
                        email = dto.email,
                        subject = dto.subject,
                        jobUrl = dto.jobUrl,
                        applicationUrl = dto.applicationUrl,
                        publishedAt = dto.publishedAt,
                    ),
                )
            }
            LocalDataStore.OP_VACANCY_STATUS -> {
                val dto = JobApiClient.json.decodeFromString<StatusUpdateRequestDto>(operation.payload)
                apiClient.updateVacancyStatus(operation.entityId, dto.status)
            }
            LocalDataStore.OP_VACANCY_DELETE -> {
                apiClient.deleteCapturedVacancy(operation.entityId)
            }
            LocalDataStore.OP_QUEUE_STATUS -> {
                val dto = JobApiClient.json.decodeFromString<StatusUpdateRequestDto>(operation.payload)
                apiClient.updateApplicationStatus(operation.entityId, dto.status)
            }
            LocalDataStore.OP_QUEUE_DRAFT -> {
                val dto = JobApiClient.json.decodeFromString<ApplicationDraftRequestDto>(operation.payload)
                apiClient.saveApplicationDraft(operation.entityId, dto.subject, dto.body)
            }
            LocalDataStore.OP_CUSTOM_SEARCH_CREATE -> {
                val dto = JobApiClient.json.decodeFromString<CustomSearchDto>(operation.payload)
                apiClient.pushCustomSearchCreate(dto.toDomain())
            }
            LocalDataStore.OP_CUSTOM_SEARCH_UPDATE -> {
                val dto = JobApiClient.json.decodeFromString<CustomSearchDto>(operation.payload)
                apiClient.pushCustomSearchUpdate(dto.toDomain())
            }
            LocalDataStore.OP_CUSTOM_SEARCH_DELETE -> {
                apiClient.pushCustomSearchDelete(operation.entityId)
            }
            LocalDataStore.OP_CV_UPSERT -> {
                val dto = JobApiClient.json.decodeFromString<CvMetadataDto>(operation.payload)
                apiClient.upsertCv(dto.toDomain())
            }
            LocalDataStore.OP_CV_DELETE -> {
                apiClient.deleteCv(operation.entityId)
            }
            else -> Unit
        }
    }

    private suspend fun pullAllInternal(): SyncSnapshot {
        val vacancies = apiClient.listVacancies()
        val emailVacancies = apiClient.listEmailVacancies()
        val applicationQueue = apiClient.listApplicationQueue(null).items
        val roles = apiClient.listRoles()
        val cvs = apiClient.listCvs()
        val customSearches = apiClient.listCustomSearches()
        localStore.cacheVacancies(vacancies)
        localStore.cacheEmailVacancies(emailVacancies)
        localStore.cacheApplicationQueue(applicationQueue)
        localStore.cacheRoles(roles)
        localStore.cacheCvs(cvs)
        localStore.cacheCustomSearches(customSearches)
        customSearches.forEach { search ->
            val runs = apiClient.listCustomSearchRuns(search.id)
            localStore.cacheCustomSearchRuns(search.id, runs)
        }
        return SyncSnapshot(
            vacancies = vacancies,
            emailVacancies = emailVacancies,
            applicationQueue = applicationQueue,
            roles = roles,
            cvs = cvs,
            customSearches = customSearches,
            syncedAt = Instant.now().toString(),
        )
    }

    private fun isPermanentClientError(exception: IOException): Boolean {
        val message = exception.message.orEmpty()
        return message.contains("HTTP 4")
    }
}
